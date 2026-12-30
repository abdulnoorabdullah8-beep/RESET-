package com.example.focus

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Optional, opt-in AccessibilityService used ONLY to detect foreground package switches
 * when the user explicitly accepts the prominent in-app disclosure and enables it in
 * Android Accessibility Settings.
 *
 * Strictly privacy-minimized:
 * - Configured with android:canRetrieveWindowContent="false"
 * - Receives ONLY TYPE_WINDOW_STATE_CHANGED events
 * - Reads ONLY event.packageName — never reads text, passwords, notifications, or UI trees
 * - Inactive outside an active Deep Focus session
 * - Never blocks Settings, Phone/Dialer, Emergency services, SystemUI, Home, or RESET
 */
class FocusAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf { it.isNotBlank() } ?: return

        val store = DeepFocusStore(this)
        if (!store.hasAcceptedAccessibilityDisclosure()) return

        if (DeepFocusController.shouldBlockPackage(this, pkg)) {
            DeepFocusController.onBlockedAppDetected(this, pkg)
        }
    }

    override fun onInterrupt() {
        // No continuous audio or UI feedback held.
    }
}
