package io.github.zerchicken.lightlock.accessibility

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import io.github.zerchicken.lightlock.recorder.CollectionDims
import io.github.zerchicken.lightlock.recorder.SnapshotFormat
import io.github.zerchicken.lightlock.recorder.SnapshotNode

/**
 * Walks the node tree of the active window once, on request. This runs inside Instagram's
 * process for every node (IPC), so it is only ever triggered by an explicit key press, and it
 * stops at [MAX_NODES] nodes or [MAX_MS] milliseconds, whichever comes first.
 */
object SnapshotCapture {
    const val MAX_NODES = 2000
    const val MAX_MS = 2500L

    class Result(val line: String, val costMs: Long)

    /** [root] stays owned by the caller. [startUptime] is the session start, used for `t`. */
    fun capture(root: AccessibilityNodeInfo, startUptime: Long): Result {
        val began = SystemClock.uptimeMillis()
        val nodes = ArrayList<SnapshotNode>()
        var truncated = false

        // Iterative pre-order walk; the root is not recycled here (the caller owns it).
        val stack = ArrayList<Pair<AccessibilityNodeInfo, Int>>()
        stack.add(root to 0)
        while (stack.isNotEmpty()) {
            val (node, depth) = stack.removeAt(stack.size - 1)
            nodes.add(describe(node, depth))
            val count = node.childCount
            for (i in count - 1 downTo 0) {
                val child = node.getChild(i) ?: continue
                stack.add(child to depth + 1)
            }
            if (node !== root) NodeSupport.recycle(node)

            if (stack.isNotEmpty() &&
                (nodes.size >= MAX_NODES || SystemClock.uptimeMillis() - began > MAX_MS)
            ) {
                truncated = true
                break
            }
        }
        for ((rest, _) in stack) if (rest !== root) NodeSupport.recycle(rest)

        val cost = SystemClock.uptimeMillis() - began
        return Result(SnapshotFormat.line(began - startUptime, cost, truncated, nodes), cost)
    }

    private fun describe(node: AccessibilityNodeInfo, depth: Int): SnapshotNode {
        val b = NodeSupport.bounds(node)
        val collection = node.collectionInfo?.let {
            CollectionDims(it.rowCount, it.columnCount, it.isHierarchical)
        }
        return SnapshotNode(
            depth = depth,
            cls = node.className?.toString(),
            id = node.viewIdResourceName,
            flags = NodeSupport.flags(node),
            left = b.left,
            top = b.top,
            right = b.right,
            bottom = b.bottom,
            children = node.childCount,
            collection = collection,
        )
    }
}
