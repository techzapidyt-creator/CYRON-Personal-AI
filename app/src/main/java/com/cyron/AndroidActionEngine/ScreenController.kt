package com.cyron.AndroidActionEngine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import com.cyron.CyronCore.CyronAccessibilityService

enum class ScreenAction(val label: String) {
    BACK("Back"),
    HOME("Home"),
    RECENTS("Recents"),
    NOTIFICATIONS("Notification panel"),
    QUICK_SETTINGS("Quick settings"),
}

enum class ScrollDirection { UP, DOWN, LEFT, RIGHT }

data class ActionResult(val success: Boolean, val message: String)

data class VisibleNode(
    val label: String,
    val description: String,
    val type: String,
    val clickable: Boolean,
    val editable: Boolean,
)

/**
 * Owner-driven screen automation built on [CyronAccessibilityService].
 *
 * All actions require the accessibility permission the owner granted; when the
 * service is not connected every call fails with a clear explanation instead of
 * silently doing nothing.
 */
object ScreenController {

    private val service: CyronAccessibilityService?
        get() = CyronAccessibilityService.instance

    fun isConnected(): Boolean = service != null

    fun foregroundPackage(): String = service?.foregroundPackage?.value.orEmpty()

    fun perform(action: ScreenAction): ActionResult {
        val accessibility = service
            ?: return ActionResult(false, NOT_ENABLED)

        val globalAction = when (action) {
            ScreenAction.BACK -> AccessibilityService.GLOBAL_ACTION_BACK
            ScreenAction.HOME -> AccessibilityService.GLOBAL_ACTION_HOME
            ScreenAction.RECENTS -> AccessibilityService.GLOBAL_ACTION_RECENTS
            ScreenAction.NOTIFICATIONS -> AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS
            ScreenAction.QUICK_SETTINGS -> AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS
        }
        val performed = runCatching { accessibility.performGlobalAction(globalAction) }
            .getOrDefault(false)
        return ActionResult(
            performed,
            if (performed) "${action.label} sent" else "${action.label} was blocked by the system",
        )
    }

    fun scroll(direction: ScrollDirection): ActionResult {
        val accessibility = service
            ?: return ActionResult(false, NOT_ENABLED)
        val root = accessibility.activeRoot()
            ?: return ActionResult(false, "No active window to scroll")

        val action = when (direction) {
            ScrollDirection.UP -> AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            ScrollDirection.DOWN -> AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            ScrollDirection.LEFT -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_LEFT.id
            ScrollDirection.RIGHT -> AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_RIGHT.id
        }
        val performed = runCatching { root.performAction(action) }.getOrDefault(false)
        if (performed) {
            return ActionResult(true, "Scrolled ${direction.name.lowercase()}")
        }
        return swipe(accessibility, direction)
    }

    fun findVisibleNodes(query: String = "", limit: Int = 25): List<VisibleNode> {
        val accessibility = service ?: return emptyList()
        val root = accessibility.activeRoot() ?: return emptyList()
        val needle = query.trim().lowercase()

        return runCatching {
            val results = mutableListOf<VisibleNode>()
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var visited = 0
            while (queue.isNotEmpty() && results.size < limit && visited < MAX_NODES) {
                val node = queue.removeFirst()
                visited++
                for (index in 0 until node.childCount) {
                    node.getChild(index)?.let { child -> queue.add(child) }
                }
                val text = node.text?.toString().orEmpty().trim()
                val description = node.contentDescription?.toString().orEmpty().trim()
                if (text.isEmpty() && description.isEmpty()) continue
                val haystack = "$text $description".lowercase()
                if (needle.isNotEmpty() && !haystack.contains(needle)) continue
                results += VisibleNode(
                    label = text.ifBlank { description },
                    description = description,
                    type = node.className?.toString()?.substringAfterLast('.') ?: "View",
                    clickable = node.isClickable,
                    editable = node.isEditable,
                )
            }
            results
        }.getOrDefault(emptyList())
    }

    fun clickByLabel(query: String): ActionResult {
        val accessibility = service ?: return ActionResult(false, NOT_ENABLED)
        if (query.isBlank()) return ActionResult(false, "Enter the label to tap")
        val root = accessibility.activeRoot()
            ?: return ActionResult(false, "No active window to inspect")

        val target = runCatching { findNode(root, query) }.getOrNull()
            ?: return ActionResult(false, "No visible control labelled “$query”")

        var candidate: AccessibilityNodeInfo? = target
        var depth = 0
        while (candidate != null && depth < MAX_PARENT_DEPTH) {
            if (candidate.isClickable) {
                val clicked = runCatching {
                    candidate!!.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                }.getOrDefault(false)
                if (clicked) return ActionResult(true, "Tapped “${query}”")
            }
            candidate = runCatching { candidate!!.parent }.getOrNull()
            depth++
        }

        val bounds = Rect()
        target.getBoundsInScreen(bounds)
        if (!bounds.isEmpty) {
            val tapped = tap(accessibility, bounds.exactCenterX(), bounds.exactCenterY())
            if (tapped) return ActionResult(true, "Tapped “${query}” with a gesture")
        }
        return ActionResult(false, "“$query” is visible but not tappable")
    }

    /**
     * Types into the focused editable field. Consent must be granted by the
     * owner (a confirmation dialog in the UI) before this is ever called.
     */
    fun typeText(text: String, consentGranted: Boolean): ActionResult {
        if (!consentGranted) {
            return ActionResult(false, "Typing into other apps needs explicit owner consent")
        }
        val accessibility = service ?: return ActionResult(false, NOT_ENABLED)
        val root = accessibility.activeRoot()
            ?: return ActionResult(false, "No active window to type into")

        val focused = runCatching {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findEditable(root)
        }.getOrNull() ?: return ActionResult(false, "No focused text field")

        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val typed = runCatching {
            focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)
        }.getOrDefault(false)
        return ActionResult(
            typed,
            if (typed) "Typed into the focused field" else "This field does not accept text",
        )
    }

    fun pressEnter(): ActionResult {
        val accessibility = service ?: return ActionResult(false, NOT_ENABLED)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return ActionResult(false, "Submitting with Enter needs Android 11 or newer")
        }
        val root = accessibility.activeRoot()
            ?: return ActionResult(false, "No active window")
        val focused = runCatching {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: findEditable(root)
        }.getOrNull() ?: return ActionResult(false, "No focused text field")
        val submitted = runCatching {
            focused.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
        }.getOrDefault(false)
        return ActionResult(submitted, if (submitted) "Enter sent" else "The field ignored Enter")
    }

    // ---------------------------------------------------------------- internals

    private fun findNode(root: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        val needle = query.trim().lowercase()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { child -> queue.add(child) }
            }
            val text = node.text?.toString().orEmpty().lowercase()
            val description = node.contentDescription?.toString().orEmpty().lowercase()
            if (text.contains(needle) || description.contains(needle)) return node
        }
        return null
    }

    private fun findEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            if (node.isEditable) return node
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { child -> queue.add(child) }
            }
        }
        return null
    }

    private fun swipe(accessibility: AccessibilityService, direction: ScrollDirection): ActionResult {
        val metrics = accessibility.resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()
        val coordinates = when (direction) {
            ScrollDirection.UP -> floatArrayOf(width / 2, height * 0.7f, width / 2, height * 0.3f)
            ScrollDirection.DOWN -> floatArrayOf(width / 2, height * 0.3f, width / 2, height * 0.7f)
            ScrollDirection.LEFT -> floatArrayOf(width * 0.8f, height / 2, width * 0.2f, height / 2)
            ScrollDirection.RIGHT -> floatArrayOf(width * 0.2f, height / 2, width * 0.8f, height / 2)
        }
        val path = Path().apply {
            moveTo(coordinates[0], coordinates[1])
            lineTo(coordinates[2], coordinates[3])
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 260L))
            .build()
        val dispatched = runCatching {
            accessibility.dispatchGesture(gesture, null, null)
        }.getOrDefault(false)
        return ActionResult(
            dispatched,
            if (dispatched) "Swiped ${direction.name.lowercase()}" else "This window cannot be scrolled",
        )
    }

    private fun tap(accessibility: AccessibilityService, x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
            .build()
        return runCatching { accessibility.dispatchGesture(gesture, null, null) }
            .getOrDefault(false)
    }

    private const val MAX_NODES = 600
    private const val MAX_PARENT_DEPTH = 6
    private const val NOT_ENABLED =
        "Enable CYRON Screen Control in Accessibility settings to use this action."
}
