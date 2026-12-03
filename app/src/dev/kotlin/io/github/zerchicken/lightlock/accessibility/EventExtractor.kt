package io.github.zerchicken.lightlock.accessibility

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
    /**
     * [line] is null when compact mode folds a content-change event into a per-second count; then
     * [sourceId] is the view id to count it under.
     */
    class Extracted(val line: String?, val typeName: String, val atMs: Long, val sourceId: String? = null)

    private const val MAX_ANCESTORS = 8

    fun extract(event: AccessibilityEvent, startUptime: Long, now: Long, compact: Boolean = false): Extracted {
        val typeName = AccessibilityEvent.eventTypeToString(event.eventType)
        val atMs = now - startUptime
        if (compact && event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            // Only the source's view id is needed: skips the ancestor walk (one IPC call per ancestor).
            val source = try {
                event.source
            } catch (e: RuntimeException) {
                null
            }
            val id = source?.viewIdResourceName
            if (source != null) NodeSupport.recycle(source)
            return Extracted(null, typeName, atMs, id)
        }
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
            NodeSupport.recycle(source)
        }
        return Extracted(o.toString(), typeName, atMs)
    }

    private fun nodeJson(node: AccessibilityNodeInfo, withAncestors: Boolean): String {
        val bounds = NodeSupport.bounds(node)
        val o = JsonObj()
            .str("id", node.viewIdResourceName)
            .str("cls", node.className?.toString())
            .str("fl", NodeSupport.flags(node))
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
                NodeSupport.recycle(current)
                current = next
            }
            if (current != null) NodeSupport.recycle(current)
            if (ancestors.isNotEmpty()) o.raw("anc", JsonObj.array(ancestors))
        }
        return o.toString()
    }
}
