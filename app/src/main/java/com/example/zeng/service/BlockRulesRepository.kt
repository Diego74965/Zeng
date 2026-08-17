package com.example.zeng.service

import android.content.Context
import com.example.zeng.data.BlockSchedule
import com.example.zeng.data.ZengDatabase
import kotlinx.coroutines.runBlocking
import java.time.DayOfWeek
import java.time.LocalTime

object BlockRulesRepository {

    private lateinit var db: ZengDatabase
    private lateinit var prefs: android.content.SharedPreferences

    // Simple in-memory cache so the accessibility service (which fires
    // constantly) doesn't hit the database on every single app switch.
    @Volatile private var cachedBlockedPackages: Set<String> = emptySet()
    @Volatile private var cachedSchedules: List<BlockSchedule> = emptyList()
    
    @Volatile var onDemandBlockActive: Boolean = false
        private set

    @Volatile private var cachedBlockedDomains: Set<String> = emptySet()

    fun init(context: Context) {
        db = ZengDatabase.getInstance(context)
        prefs = context.getSharedPreferences("zeng_prefs", Context.MODE_PRIVATE)
        onDemandBlockActive = prefs.getBoolean("on_demand_active", false)
        refreshCache()
    }

    /** Call this after any change to apps/schedules so the cache stays in sync. */
    fun refreshCache() {
        // runBlocking is fine here: these are quick local reads, and this
        // only runs after explicit user edits, not on the hot path.
        cachedBlockedPackages = runBlocking { db.blockDao().getActiveBlockedPackageNames() }.toSet()
        cachedSchedules = runBlocking { db.blockDao().getActiveSchedules() }
        cachedBlockedDomains = runBlocking { db.blockDao().getActiveBlockedDomains() }.toSet()
    }

    fun shouldBlock(packageName: String): Boolean {
        if (packageName !in cachedBlockedPackages) return false
        if (onDemandBlockActive) return true
        return isWithinActiveSchedule()
    }

    fun shouldBlockDomain(domain: String): Boolean {
        val normalized = domain.removePrefix("www.").lowercase()
        val isListed = cachedBlockedDomains.any { normalized == it || normalized.endsWith(".$it") }
        if (!isListed) return false
        if (onDemandBlockActive) return true
        return isWithinActiveScheduleForWeb()
    }

    fun setOnDemandBlock(active: Boolean) {
        onDemandBlockActive = active
        prefs.edit().putBoolean("on_demand_active", active).apply()
    }

    private fun isWithinActiveSchedule(): Boolean {
        val now = LocalTime.now()
        val today = DayOfWeek.from(java.time.LocalDate.now()).value // 1=Mon..7=Sun

        return cachedSchedules.any { schedule ->
            if (today !in schedule.daysOfWeek) return@any false

            val start = LocalTime.parse(schedule.startTime)
            val end = LocalTime.parse(schedule.endTime)

            if (start.isBefore(end)) {
                now in start..end
            } else {
                // crosses midnight, e.g. 22:00-06:00
                now >= start || now <= end
            }
        }
    }

    private fun isWithinActiveScheduleForWeb(): Boolean = isWithinActiveSchedule()
}