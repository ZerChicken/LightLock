package io.github.zerchicken.lightlock.accessibility

import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import io.github.zerchicken.lightlock.recorder.JsonObj

/**
 * Turns an accessibility event into one JSON line made only of structural signals:
 * view ids, class names, flags, bounds, counters. It never reads displayed text.
 * The CI fails the build if text-bearing properties are touched in this package.
 */
object EventExtractor {
    class Extracted(val line: String, val typeName: String, val atMs: Long)

    private const val MAX_ANCESTORS = 8

    fun extract(event: AccessibilityEvent, startUptime: Long, now: Long): Extracted {
        val typeName = AccessibilityEvent.eventTypeToString(event.eventType)
        val atMs = now - startUptime
        val o = JsonObj()
            .str("k", "e")
            .long("t", atMs)
            .long("et", event.eventTime - startUptime)
            .long("lag", now - event.eventTime)
            .str("type", typeName)
            .str("cls", event.className?.toString())
            .str("pkg", event.packageName?.toString())
            .int("win", event.windowId)

        if (event.contentChangeTypes != 0) o.int("ctc", event.contentChangeTypes)
        if (event.action != 0) o.int("act", event.action)
        if (event.scrollX != 0) o.int("sx", event.scrollX)
        if (event.scrollY != 0) o.int("sy", event.scrollY)
        if (event.maxScrollX != 0) o.int("msx", event.maxScrollX)
        if (event.maxScrollY != 0) o.int("msy", event.maxScrollY)
        if (event.fromIndex != -1) o.int("fi", event.fromIndex)
        if (event.toIndex != -1) o.int("ti", event.toIndex)
        if (event.itemCount != -1) o.int("ic", event.itemCount)
        if (event.currentItemIndex != -1) o.int("cur", event.currentItemIndex)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (event.windowChanges != 0) o.int("wc", event.windowChanges)
            // -1 is the platform's "not set" value; a real delta of exactly -1 px is not worth keeping.
            if (event.scrollDeltaX != 0 && event.scrollDeltaX != -1) o.int("dx", event.scrollDeltaX)
            if (event.scrollDeltaY != 0 && event.scrollDeltaY != -1) o.int("dy", event.scrollDeltaY)
        }

        val source = try {
            event.source
        } catch (e: RuntimeException) {
            null
        }
        if (source != null) {
            o.raw("src", nodeJson(source, withAncestors = true))
            recycle(source)
        }
        return Extracted(o.toString(), typeName, atMs)
    }

    private fun nodeJson(node: AccessibilityNodeInfo, withAncestors: Boolean): String {
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val o = JsonObj()
            .str("id", node.viewIdResourceName)
            .str("cls", node.className?.toString())
            .str("fl", flags(node))
            .raw("b", "[${bounds.left},${bounds.top},${bounds.right},${bounds.bottom}]")
            .int("n", node.childCount)

        if (withAncestors) {
            val ancestors = ArrayList<JsonObj>()
            var current: AccessibilityNodeInfo? = node.parent
            while (current != null && ancestors.size < MAX_ANCESTORS) {
                ancestors.add(
                    JsonObj()
                        .str("id", current.viewIdResourceName)
                        .str("cls", current.className?.toString()),
                )
                val next = current.parent
                recycle(current)
                current = next
            }
            if (current != null) recycle(current)
            if (ancestors.isNotEmpty()) o.raw("anc", JsonObj.array(ancestors))
        }
        return o.toString()
    }

    /**
     * One letter per true flag: c clickable, l long-clickable, s selected, f focused,
     * F focusable, r scrollable, v visible-to-user, e enabled, k checked, i important.
     */
    private fun flags(node: AccessibilityNodeInfo): String {
        val sb = StringBuilder()
        if (node.isClickable) sb.append('c')
        if (node.isLongClickable) sb.append('l')
        if (node.isSelected) sb.append('s')
        if (node.isFocused) sb.append('f')
        if (node.isFocusable) sb.append('F')
        if (node.isScrollable) sb.append('r')
        if (node.isVisibleToUser) sb.append('v')
        if (node.isEnabled) sb.append('e')
        if (node.isChecked) sb.append('k')
        if (node.isImportantForAccessibility) sb.append('i')
        return sb.toString()
    }

    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle()
    }
}
