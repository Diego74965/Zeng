package com.example.zeng

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.AppOpsManager
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.zeng.service.BlockRulesRepository
import com.example.zeng.service.WebBlockerVpnService
import com.example.zeng.ui.AppListScreen
import com.example.zeng.ui.ScheduleScreen
import com.example.zeng.ui.WebsiteListScreen
import com.example.zeng.ui.ZengViewModel

class MainActivity : ComponentActivity() {

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startService(Intent(this, WebBlockerVpnService::class.java))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                ZengApp(onRequestVpn = { requestVpnPermission() })
            }
        }
    }

    private fun requestVpnPermission() {
        val intent = VpnService.prepare(this)
        if (intent != null) {
            vpnPermissionLauncher.launch(intent)
        } else {
            startService(Intent(this, WebBlockerVpnService::class.java))
        }
    }
}

private sealed class Screen(val route: String, val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    object Setup : Screen("setup", "Setup", Icons.Default.Settings)
    object Apps : Screen("apps", "Apps", Icons.Default.Apps)
    object Websites : Screen("websites", "Websites", Icons.Default.Language)
    object Schedules : Screen("schedules", "Schedule", Icons.Default.Schedule)
}

private val bottomNavItems = listOf(Screen.Setup, Screen.Apps, Screen.Websites, Screen.Schedules)

@Composable
fun ZengApp(onRequestVpn: () -> Unit) {
    val navController = rememberNavController()
    val viewModel: ZengViewModel = viewModel()

    Scaffold(
        bottomBar = {
            NavigationBar {
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route

                bottomNavItems.forEach { screen ->
                    NavigationBarItem(
                        selected = currentRoute == screen.route,
                        onClick = {
                            navController.navigate(screen.route) {
                                popUpTo(navController.graph.startDestinationId) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(screen.icon, contentDescription = screen.label) },
                        label = { Text(screen.label) }
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Setup.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Screen.Setup.route) {
                SetupScreen(onRequestVpn = onRequestVpn, viewModel = viewModel)
            }
            composable(Screen.Apps.route) { AppListScreen(viewModel) }
            composable(Screen.Websites.route) { WebsiteListScreen(viewModel) }
            composable(Screen.Schedules.route) { ScheduleScreen(viewModel) }
        }
    }
}

// ---- Permission check helpers ----

fun isAccessibilityServiceEnabled(context: android.content.Context): Boolean {
    val am = context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
    return enabledServices.any {
        it.resolveInfo.serviceInfo.packageName == context.packageName &&
                it.resolveInfo.serviceInfo.name == com.example.zeng.service.AppBlockerAccessibilityService::class.java.name
    }
}

fun canDrawOverlays(context: android.content.Context): Boolean {
    return Settings.canDrawOverlays(context)
}

fun hasUsageAccess(context: android.content.Context): Boolean {
    val appOps = context.getSystemService(android.content.Context.APP_OPS_SERVICE) as AppOpsManager
    val mode = appOps.unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        context.packageName
    )
    return mode == AppOpsManager.MODE_ALLOWED
}

fun isVpnPermissionGranted(context: android.content.Context): Boolean {
    return VpnService.prepare(context) == null
}

// ---- Setup / permissions + on-demand toggle screen ----

@Composable
fun SetupScreen(onRequestVpn: () -> Unit, viewModel: ZengViewModel) {
    val context = LocalContext.current

    var accessibilityEnabled by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    var overlayEnabled by remember { mutableStateOf(canDrawOverlays(context)) }
    var vpnGranted by remember { mutableStateOf(isVpnPermissionGranted(context)) }
    var onDemandActive by remember { mutableStateOf(BlockRulesRepository.onDemandBlockActive) }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                accessibilityEnabled = isAccessibilityServiceEnabled(context)
                overlayEnabled = canDrawOverlays(context)
                vpnGranted = isVpnPermissionGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Zeng Setup", style = MaterialTheme.typography.headlineMedium)
        Text("Grant these permissions so blocking can work.")

        PermissionRow(
            title = "Accessibility Service",
            description = "Needed to detect when a blocked app is opened.",
            granted = accessibilityEnabled,
            onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        )

        PermissionRow(
            title = "Display Over Other Apps",
            description = "Needed to show the block screen.",
            granted = overlayEnabled,
            onClick = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:${context.packageName}")
                )
                context.startActivity(intent)
            }
        )

        PermissionRow(
            title = "VPN (Website Blocking)",
            description = "Needed to filter blocked websites.",
            granted = vpnGranted,
            onClick = onRequestVpn
        )

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Block Now", style = MaterialTheme.typography.titleMedium)
                Text("Manually block everything on your list, ignoring the schedule.", style = MaterialTheme.typography.bodySmall)
            }
            Switch(
                checked = onDemandActive,
                onCheckedChange = { checked ->
                    onDemandActive = checked
                    viewModel.setOnDemandBlock(checked)
                }
            )
        }

        if (accessibilityEnabled && overlayEnabled) {
            Text("Core blocking is ready to go.", style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
fun PermissionRow(title: String, description: String, granted: Boolean, onClick: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (granted) {
                Text("\u2713 Granted")
            } else {
                Button(onClick = onClick) { Text("Enable") }
            }
        }
    }
}