package com.cyron.CyronCore

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * No-op accessibility bridge declared so CYRON can be enabled by the owner and
 * pass the first-boot accessibility check. Window content is never read.
 */
class CyronAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
    }
}
