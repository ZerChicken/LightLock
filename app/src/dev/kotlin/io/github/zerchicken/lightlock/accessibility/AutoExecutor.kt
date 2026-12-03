package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Bundle
import android.view.accessibility.AccessibilityNodeInfo
import io.github.zerchicken.lightlock.auto.AutoAction
import io.github.zerchicken.lightlock.auto.Direction
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Plays scripted actions inside Instagram for the automatic test run (see AutoRun). Only an
 * explicit run uses it. Targets are found by view id with a targeted lookup, never by walking
 * the whole tree, and nothing Instagram displays is read.
 */
class AutoExecutor internal constructor(private val service: AccessibilityService) {
    /** [via] says how it was done, [why] why it failed (both end up in the session's `a` line). */
    data class Outcome(val ok: Boolean, val via: String? = null, val why: String? = null)

    /** False until the service is re-enabled after an update that added the gesture capability. */
    fun canPerformGestures(): Boolean =
        (service.serviceInfo?.capabilities ?: 0) and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES != 0

    fun instagramInForeground(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val inFront = root.packageName?.toString() == PACKAGE
        NodeSupport.recycle(root)
        return inFront
    }

    /** Plays one action. Waits and snapshots are handled by the caller. */
    suspend fun execute(action: AutoAction): Outcome = when (action) {
        AutoAction.ToMain -> toMain()
        is AutoAction.Click -> click(action.id)
        is AutoAction.Tap -> tapPx(action.x * width(), action.y * height(), "tap")
        is AutoAction.Swipe -> swipe(action.direction)
        AutoAction.Back -> back()
        is AutoAction.SetText -> setText(action.id, action.value)
        is AutoAction.Wait, AutoAction.Snapshot -> Outcome(false, why = "notAnExecutorAction")
    }

    private fun back(): Outcome =
        if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)) {
            Outcome(true, via = "global")
        } else {
            Outcome(false, why = "rejected")
        }

    /** Presses Back until the bottom tab bar is visible (at most [MAX_BACKS] times). */
    private suspend fun toMain(): Outcome {
        for (attempt in 0..MAX_BACKS) {
            when (tabBar()) {
                Bar.NOT_INSTAGRAM -> return Outcome(false, why = "notInstagram")
                Bar.VISIBLE -> return Outcome(true, via = if (attempt == 0) "already" else "back$attempt")
                Bar.MISSING -> if (attempt == MAX_BACKS) return Outcome(false, why = "noTabBar")
            }
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            delay(BACK_SETTLE_MS)
        }
        return Outcome(false, why = "noTabBar")
    }

    private enum class Bar { VISIBLE, MISSING, NOT_INSTAGRAM }

    private fun tabBar(): Bar {
        val root = instagramRoot() ?: return Bar.NOT_INSTAGRAM
        try {
            for (id in TAB_IDS) {
                val node = find(root, id) ?: continue
                NodeSupport.recycle(node)
                return Bar.VISIBLE
            }
            return Bar.MISSING
        } finally {
            NodeSupport.recycle(root)
        }
    }

    private sealed interface Located {
        data object NotInstagram : Located
        data object NotFound : Located
        data object Clicked : Located
        data class NeedsTap(val x: Float, val y: Float) : Located
    }

    /** Clicks a clickable node with ACTION_CLICK; otherwise reports where to tap. */
    private fun clickNow(id: String): Located {
        val root = instagramRoot() ?: return Located.NotInstagram
        try {
            val node = find(root, id) ?: return Located.NotFound
            try {
                if (node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return Located.Clicked
                val b = NodeSupport.bounds(node)
                return if (b.isEmpty) Located.NotFound else Located.NeedsTap(b.exactCenterX(), b.exactCenterY())
            } finally {
                NodeSupport.recycle(node)
            }
        } finally {
            NodeSupport.recycle(root)
        }
    }

    private suspend fun click(id: String): Outcome = when (val located = clickNow(id)) {
        Located.NotInstagram -> Outcome(false, why = "notInstagram")
        Located.NotFound -> Outcome(false, why = "notFound")
        Located.Clicked -> Outcome(true, via = "action")
        is Located.NeedsTap -> tapPx(located.x, located.y, "tap")
    }

    private fun setText(id: String, value: String): Outcome {
        val root = instagramRoot() ?: return Outcome(false, why = "notInstagram")
        try {
            val node = find(root, id) ?: return Outcome(false, why = "notFound")
            try {
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
                }
                return if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
                    Outcome(true, via = "action")
                } else {
                    Outcome(false, why = "rejected")
                }
            } finally {
                NodeSupport.recycle(node)
            }
        } finally {
            NodeSupport.recycle(root)
        }
    }

    private suspend fun swipe(direction: Direction): Outcome {
        val w = width()
        val h = height()
        // The finger moves in the named direction; stay clear of the edges (system back gesture)
        // and of the bottom tab bar.
        val path = Path()
        when (direction) {
            Direction.UP -> { path.moveTo(0.5f * w, 0.72f * h); path.lineTo(0.5f * w, 0.38f * h) }
            Direction.DOWN -> { path.moveTo(0.5f * w, 0.38f * h); path.lineTo(0.5f * w, 0.72f * h) }
            Direction.LEFT -> { path.moveTo(0.85f * w, 0.5f * h); path.lineTo(0.15f * w, 0.5f * h) }
            Direction.RIGHT -> { path.moveTo(0.15f * w, 0.5f * h); path.lineTo(0.85f * w, 0.5f * h) }
        }
        return dispatch(path, SWIPE_MS, "swipe")
    }

    private suspend fun tapPx(x: Float, y: Float, via: String): Outcome {
        val path = Path().apply { moveTo(x, y) }
        return dispatch(path, TAP_MS, via)
    }

    private suspend fun dispatch(path: Path, durationMs: Long, via: String): Outcome {
        if (!canPerformGestures()) return Outcome(false, why = "noGestureCapability")
        return suspendCancellableCoroutine { cont ->
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, durationMs))
                .build()
            val callback = object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(Outcome(true, via = via))
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(Outcome(false, via = via, why = "cancelled"))
                }
            }
            if (!service.dispatchGesture(gesture, callback, null) && cont.isActive) {
                cont.resume(Outcome(false, via = via, why = "rejected"))
            }
        }
    }

    /** The root of the active window if it is Instagram's; the caller recycles it. */
    private fun instagramRoot(): AccessibilityNodeInfo? {
        val root = service.rootInActiveWindow ?: return null
        if (root.packageName?.toString() == PACKAGE) return root
        NodeSupport.recycle(root)
        return null
    }

    /**
     * First visible node with this view id. An id without ':' is tried as an Instagram resource
     * id first, then as is (Compose screens expose bare ids without a package prefix).
     */
    private fun find(root: AccessibilityNodeInfo, id: String): AccessibilityNodeInfo? {
        val candidates = if (id.contains(':')) listOf(id) else listOf("$PACKAGE:id/$id", id)
        for (candidate in candidates) {
            val nodes = root.findAccessibilityNodeInfosByViewId(candidate)
            if (nodes.isNullOrEmpty()) continue
            var best: AccessibilityNodeInfo? = null
            for (node in nodes) {
                if (best == null && node.isVisibleToUser) {
                    best = node
                } else {
                    NodeSupport.recycle(node)
                }
            }
            if (best != null) return best
        }
        return null
    }

    private fun width(): Int = service.resources.displayMetrics.widthPixels

    private fun height(): Int = service.resources.displayMetrics.heightPixels

    private companion object {
        const val PACKAGE = "com.instagram.android"
        const val MAX_BACKS = 6
        const val BACK_SETTLE_MS = 700L
        const val TAP_MS = 50L
        const val SWIPE_MS = 350L
        val TAB_IDS = listOf("direct_tab", "feed_tab", "search_tab", "clips_tab", "profile_tab")
    }
}
