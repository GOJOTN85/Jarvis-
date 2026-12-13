package com.gojo.assistant.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.util.ArrayDeque

/**
 * User-authorized screen interaction. Off unless the user enables it in Android
 * settings, never listens on its own, never records audio, never captures pixels
 * (screenshots go through MediaProjection instead) and skips password fields.
 */
class GojoAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        running = true
    }

    override fun onDestroy() {
        running = false
        instance = null
        super.onDestroy()
    }

    override fun onInterrupt() = Unit

    /** Passive: we never persist or transmit event content. */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    // ---------------------------------------------------------------- reading
    fun screenText(): String {
        val root = rootInActiveWindow ?: return ""
        val out = StringBuilder()
        walk(root, MAX_NODES) { node ->
            if (node.isPassword) return@walk
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val line = text.ifBlank { desc }
            if (line.isNotEmpty() && out.length < MAX_CHARS) {
                out.append(line).append('\n')
            }
        }
        return out.toString().trim()
    }

    fun actionableItems(): List<Pair<String, Boolean>> {
        val root = rootInActiveWindow ?: return emptyList()
        val items = mutableListOf<Pair<String, Boolean>>()
        walk(root, MAX_NODES) { node ->
            if (node.isPassword) return@walk
            val label = (node.text?.toString() ?: node.contentDescription?.toString())?.trim().orEmpty()
            if (label.isNotEmpty() && items.size < 40) {
                items.add(label to node.isClickable)
            }
        }
        return items
    }

    // --------------------------------------------------------------- acting
    fun clickText(target: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val needle = target.lowercase().trim()
        var clicked = false
        walk(root, MAX_NODES) { node ->
            if (clicked || node.isPassword) return@walk
            val label = (node.text?.toString() ?: node.contentDescription?.toString())?.lowercase()?.trim().orEmpty()
            if (label.isNotEmpty() && label.contains(needle)) {
                var candidate: AccessibilityNodeInfo? = node
                var guard = 0
                while (candidate != null && guard++ < 6) {
                    if (candidate.isClickable && candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                        clicked = true
                        return@walk
                    }
                    candidate = candidate.parent
                }
            }
        }
        return clicked
    }

    fun typeText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        var target: AccessibilityNodeInfo? = null
        walk(root, MAX_NODES) { node ->
            if (target == null && node.isEditable && !node.isPassword) target = node
        }
        val node = target ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun scroll(forward: Boolean): Boolean {
        val root = rootInActiveWindow ?: return false
        var done = false
        walk(root, MAX_NODES) { node ->
            if (done) return@walk
            if (node.isScrollable) {
                val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                if (node.performAction(action)) done = true
            }
        }
        return done
    }

    fun back(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun recents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun notifications(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) else false

    fun quickSettings(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS) else false

    /** Text from every window the service can see, not just the focused one. */
    fun allWindowsText(): String {
        val out = StringBuilder()
        runCatching {
            windows.forEach { window ->
                window.root?.let { root ->
                    walk(root, MAX_NODES) { node ->
                        if (node.isPassword) return@walk
                        val line = (node.text ?: node.contentDescription)?.toString()?.trim().orEmpty()
                        if (line.isNotEmpty() && out.length < MAX_CHARS) out.append(line).append('\n')
                    }
                }
            }
        }
        return out.toString().trim()
    }

    fun home(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    // ----------------------------------------------------------------- utils
    private fun walk(root: AccessibilityNodeInfo, budget: Int, visit: (AccessibilityNodeInfo) -> Unit) {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < budget) {
            val node = queue.poll() ?: continue
            visited++
            runCatching { visit(node) }
            for (i in 0 until node.childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
                queue.add(child)
            }
        }
    }

    companion object {
        private const val MAX_NODES = 900
        private const val MAX_CHARS = 4000

        @Volatile
        var instance: GojoAccessibilityService? = null
            private set

        @Volatile
        var running: Boolean = false
            private set

        fun readScreen(): String = instance?.screenText().orEmpty()
        fun click(text: String): Boolean = instance?.clickText(text) ?: false
        fun type(text: String): Boolean = instance?.typeText(text) ?: false
        fun scroll(forward: Boolean): Boolean = instance?.scroll(forward) ?: false
        fun back(): Boolean = instance?.back() ?: false
        fun recents(): Boolean = instance?.recents() ?: false
        fun notifications(): Boolean = instance?.notifications() ?: false
        fun quickSettings(): Boolean = instance?.quickSettings() ?: false
        fun allWindows(): String = instance?.allWindowsText().orEmpty()
        fun home(): Boolean = instance?.home() ?: false
        fun items(): List<Pair<String, Boolean>> = instance?.actionableItems() ?: emptyList()
    }
}
