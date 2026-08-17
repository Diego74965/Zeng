package com.example.zeng.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import com.example.zeng.ui.BlockScreenActivity

class AppBlockerAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val type = event?.eventType
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && 
            type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return

        val packageName = event.packageName?.toString() ?: return

        // Ignore our own app and the system launcher
        if (packageName == this.packageName) return
        
        // Log package name for debugging
        android.util.Log.d("AppBlocker", "Checking package: $packageName")

        if (BlockRulesRepository.shouldBlock(packageName)) {
            android.util.Log.d("AppBlocker", "Blocking package: $packageName")
            try {
                val intent = Intent(this, BlockScreenActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra("blocked_package", packageName)
                }
                startActivity(intent)
            } catch (e: Exception) {
                android.util.Log.e("AppBlocker", "Failed to start BlockScreenActivity", e)
            }
        }
    }

    override fun onInterrupt() {}
}