package com.cyron.CyronCore

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Full accessibility bridge used by the CYRON Screen Control center.
 *
 * It exposes the active window to [com.cyron.AndroidActionEngine.ScreenController]
 * so the owner can navigate (Back/Home/Recents/Notifications/Quick Settings),
 * scroll, tap a visible label and type into the focused field. Content is read
 * on demand while an action runs; it is never uploaded.
 */
class CyronAccessibilityService : AccessibilityService() {

    private val _foregroundPackage = MutableStateFlow("")
    val foregroundPackage: StateFlow<String> = _foregroundPackage.asStateFlow()

    private val _windowTitle = MutableStateFlow("")
    val windowTitle: StateFlow<String> = _windowTitle.asStateFlow()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val current = event ?: return
        if (current.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            current.packageName?.let { pkg -> _foregroundPackage.value = pkg.toString() }
            current.className?.let { name -> _windowTitle.value = name.toString() }
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        _connected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        _connected.value = false
        super.onDestroy()
    }

    /** Root node of the active window, or null when nothing is inspectable. */
    fun activeRoot(): AccessibilityNodeInfo? = runCatching { rootInActiveWindow }.getOrNull()

    companion object {
        @Volatile
        var instance: CyronAccessibilityService? = null
            private set

        private val _connected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = _connected.asStateFlow()
    }
}
