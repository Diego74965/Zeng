package com.example.zeng.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.example.zeng.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer

class WebBlockerVpnService : VpnService() {

    private var vpnInterface: ParcelFileDescriptor? = null
    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    companion object {
        private const val CHANNEL_ID = "zeng_vpn_channel"
        private const val NOTIFICATION_ID = 1001
        
        // Use different IPs for the interface vs the virtual DNS server to avoid ambiguity
        private const val VPN_IPV4_ADDRESS = "10.0.0.1"
        private const val VPN_IPV4_DNS = "10.0.0.2"
        
        private const val VPN_IPV6_ADDRESS = "fd00:1:2:3::1"
        private const val VPN_IPV6_DNS = "fd00:1:2:3::2"

        private val UPSTREAM_DNS_SERVERS = listOf("8.8.8.8", "1.1.1.1")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundNotification()
        startVpn()
        return START_STICKY
    }

    override fun onDestroy() {
        android.util.Log.d("WebBlockerVPN", "onDestroy called")
        super.onDestroy()
        serviceJob.cancel()
        vpnInterface?.close()
        vpnInterface = null
    }

    private fun startForegroundNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Website Blocking", NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Zeng")
            .setContentText("Website blocking is active")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    private fun startVpn() {
        android.util.Log.d("WebBlockerVPN", "startVpn called")
        if (vpnInterface != null) {
            android.util.Log.d("WebBlockerVPN", "VPN already running")
            return
        }

        try {
            val builder = Builder()
                .addAddress(VPN_IPV4_ADDRESS, 32)
                .addDnsServer(VPN_IPV4_DNS)
                .addRoute(VPN_IPV4_DNS, 32)
                
                .addAddress(VPN_IPV6_ADDRESS, 128)
                .addDnsServer(VPN_IPV6_DNS)
                .addRoute(VPN_IPV6_DNS, 128)
                
                .setSession("Zeng Web Blocker")
                .setBlocking(true)

            android.util.Log.d("WebBlockerVPN", "Establishing VPN interface...")
            vpnInterface = builder.establish()
            if (vpnInterface == null) {
                android.util.Log.e("WebBlockerVPN", "Failed to establish VPN interface (null)")
                return
            }
            android.util.Log.d("WebBlockerVPN", "VPN interface established")

            val iface = vpnInterface ?: return
            serviceScope.launch {
                runDnsLoop(iface)
            }
        } catch (e: Exception) {
            android.util.Log.e("WebBlockerVPN", "Exception in startVpn", e)
        }
    }

    private fun runDnsLoop(iface: ParcelFileDescriptor) {
        val input = FileInputStream(iface.fileDescriptor)
        val output = FileOutputStream(iface.fileDescriptor)
        val buffer = ByteArray(32767)

        while (!serviceJob.isCancelled) {
            val length = try {
                input.read(buffer)
            } catch (e: java.io.InterruptedIOException) {
                continue
            } catch (e: Exception) {
                break
            }
            if (length <= 0) continue

            // Make a copy of the packet data for concurrent processing
            val packetCopy = buffer.copyOf(length)
            
            serviceScope.launch {
                try {
                    handlePacket(packetCopy, length, output)
                } catch (e: Exception) {
                    // Silently ignore malformed packets in concurrent tasks
                }
            }
        }
    }

    /**
     * Parses a raw IPv4/UDP/DNS packet, checks the queried domain against the
     * blocklist, and either writes back an NXDOMAIN response (blocked) or
     * forwards the query upstream and relays the real answer (allowed).
     */
    private fun handlePacket(packet: ByteArray, length: Int, output: FileOutputStream) {
        val ipVersion = (packet[0].toInt() shr 4) and 0xF
        if (ipVersion != 4) return // only handling IPv4 for simplicity

        val ipHeaderLength = (packet[0].toInt() and 0xF) * 4
        val protocol = packet[9].toInt() and 0xFF
        if (protocol != 17) return // not UDP, ignore

        val udpStart = ipHeaderLength
        val dstPort = ((packet[udpStart + 2].toInt() and 0xFF) shl 8) or (packet[udpStart + 3].toInt() and 0xFF)
        if (dstPort != 53) return // not a DNS query

        val srcPort = ((packet[udpStart].toInt() and 0xFF) shl 8) or (packet[udpStart + 1].toInt() and 0xFF)
        val dnsStart = udpStart + 8
        val dnsPayload = packet.copyOfRange(dnsStart, length)
        val domain = extractDomainFromDnsQuery(dnsPayload) ?: return

        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)

        if (BlockRulesRepository.shouldBlockDomain(domain)) {
            val response = buildDnsNxDomainResponse(dnsPayload)
            writeUdpResponse(output, dstIp, srcIp, 53, srcPort, response)
        } else {
            val response = forwardToUpstreamDns(dnsPayload) ?: return
            writeUdpResponse(output, dstIp, srcIp, 53, srcPort, response)
        }
    }

    /** Very small DNS question parser — reads the QNAME from a standard query. */
    private fun extractDomainFromDnsQuery(dns: ByteArray): String? {
        if (dns.size < 12) return null
        val labels = mutableListOf<String>()
        var pos = 12 // skip the 12-byte DNS header
        while (pos < dns.size) {
            val len = dns[pos].toInt() and 0xFF
            if (len == 0) break
            pos += 1
            if (pos + len > dns.size) return null
            labels.add(String(dns, pos, len, Charsets.US_ASCII))
            pos += len
        }
        return if (labels.isEmpty()) null else labels.joinToString(".")
    }

    /** Builds a DNS response with RCODE=3 (NXDOMAIN), same question, no answers. */
    private fun buildDnsNxDomainResponse(query: ByteArray): ByteArray {
        val response = query.copyOf()
        response[2] = (0x81).toByte()           // QR=1 (response), opcode=0
        response[3] = (0x83).toByte()            // RA=1, RCODE=3 (NXDOMAIN)
        response[6] = 0; response[7] = 0         // ANCOUNT = 0
        response[8] = 0; response[9] = 0         // NSCOUNT = 0
        response[10] = 0; response[11] = 0       // ARCOUNT = 0
        return response
    }

    /** Sends the DNS query to a real upstream resolver and returns its raw response. */
    private fun forwardToUpstreamDns(query: ByteArray): ByteArray? {
        for (dnsServer in UPSTREAM_DNS_SERVERS) {
            val response = tryForward(query, dnsServer)
            if (response != null) return response
        }
        return null
    }

    private fun tryForward(query: ByteArray, serverAddress: String): ByteArray? {
        val socket = DatagramSocket()
        protect(socket)
        socket.soTimeout = 2000
        return try {
            val upstream = InetAddress.getByName(serverAddress)
            val outPacket = java.net.DatagramPacket(query, query.size, upstream, 53)
            socket.send(outPacket)

            val inBuffer = ByteArray(4096)
            val inPacket = java.net.DatagramPacket(inBuffer, inBuffer.size)
            socket.receive(inPacket)
            inBuffer.copyOfRange(0, inPacket.length)
        } catch (e: Exception) {
            null
        } finally {
            socket.close()
        }
    }

    /** Wraps a DNS payload back into an IPv4 + UDP packet and writes it into the tun. */
    private fun writeUdpResponse(
        output: FileOutputStream,
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        dnsPayload: ByteArray
    ) {
        val udpLength = 8 + dnsPayload.size
        val totalLength = 20 + udpLength
        val packet = ByteBuffer.allocate(totalLength)

        // -- IPv4 header --
        packet.put(0x45.toByte())           // version=4, IHL=5 (20 bytes)
        packet.put(0)                        // DSCP/ECN
        packet.putShort(totalLength.toShort())
        packet.putShort(0)                   // identification
        packet.putShort(0)                   // flags/fragment offset
        packet.put(64.toByte())              // TTL
        packet.put(17.toByte())              // protocol = UDP
        packet.putShort(0)                   // header checksum placeholder
        packet.put(srcIp)
        packet.put(dstIp)

        // -- UDP header --
        packet.putShort(srcPort.toShort())
        packet.putShort(dstPort.toShort())
        packet.putShort(udpLength.toShort())
        packet.putShort(0)                   // UDP checksum optional for IPv4 -> 0

        // -- DNS payload --
        packet.put(dnsPayload)

        // Compute and patch the IPv4 header checksum (required, unlike UDP's)
        val array = packet.array()
        val checksum = computeIpChecksum(array, 0, 20)
        array[10] = (checksum shr 8).toByte()
        array[11] = (checksum and 0xFF).toByte()

        output.write(array)
    }

    private fun computeIpChecksum(data: ByteArray, offset: Int, length: Int): Int {
        var sum = 0
        var i = offset
        while (i < offset + length) {
            val word = ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        while (sum shr 16 != 0) {
            sum = (sum and 0xFFFF) + (sum shr 16)
        }
        return sum.inv() and 0xFFFF
    }
}