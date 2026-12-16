package com.studio.antiinsta

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

class AppBlockerAccessibilityService : AccessibilityService() {

    private var lastBlockedTimestamp = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkgName = event.packageName?.toString() ?: return

        // Ignore our own app and system UI
        if (pkgName == packageName || pkgName == "com.android.systemui") return

        if (!ScheduleManager.isAppCurrentlyAllowed(this, pkgName)) {
            val now = System.currentTimeMillis()
            if (now - lastBlockedTimestamp > 400L) {
                lastBlockedTimestamp = now
                val intent = Intent(this, BlockedActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra(BlockedActivity.EXTRA_BLOCKED_PACKAGE, pkgName)
                }
                startActivity(intent)
            }
        }
    }

    override fun onInterrupt() {
        // Required override
    }
}
