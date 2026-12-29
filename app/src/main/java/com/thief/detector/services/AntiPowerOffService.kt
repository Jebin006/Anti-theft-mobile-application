package com.thief.detector.services

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import android.util.Log

class AntiPowerOffService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val prefs = getSharedPreferences("protection_prefs", Context.MODE_PRIVATE)
        val isChargerActive = prefs.getBoolean("charger_active", false)
        val isMotionActive = prefs.getBoolean("motion_active", false)
        val isPocketActive = prefs.getBoolean("pocket_active", false)

        // Only run if protection is active
        if (!isChargerActive && !isMotionActive && !isPocketActive) return

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val className = event.className?.toString() ?: ""
            val packageName = event.packageName?.toString() ?: ""
            
            // Log to see what window is being blocked
            Log.d("ANTI_THEFT", "Window event: $packageName / $className")

            // REFINED LOGIC: Block power menus but EXCLUDE volume sliders
            val isVolumeWindow = className.contains("Volume", ignoreCase = true) || 
                                className.contains("Audio", ignoreCase = true)
            
            val isPowerWindow = className.contains("GlobalActions", ignoreCase = true) || 
                                className.contains("PowerOptions", ignoreCase = true) ||
                                className.contains("Shutdown", ignoreCase = true) ||
                                className.contains("Reboot", ignoreCase = true) ||
                                className.contains("PowerOff", ignoreCase = true)

            // Block if it's a power window OR a generic system dialog that ISN'T volume
            val shouldBlock = isPowerWindow || (
                (packageName.contains("android") || packageName.contains("systemui")) && 
                className.contains("Dialog", ignoreCase = true) && 
                !isVolumeWindow
            )

            if (shouldBlock) {
                Log.i("ANTI_THEFT", "BLOCKING POWER MENU: Closing $className")
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
        }
    }

    override fun onInterrupt() {}
}
