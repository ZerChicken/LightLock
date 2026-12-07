package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import io.github.zerchicken.lightlock.auto.AutoAction
import io.github.zerchicken.lightlock.auto.Check
import io.github.zerchicken.lightlock.auto.Direction
import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.engine.Tab
import kotlin.coroutines.resume
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Plays scripted actions inside an app (Instagram or YouTube, see [app]) for the automatic test run (see AutoRun).
 * Only an explicit run uses it. Targets are found by view id with a targeted lookup, never by walking
 * the whole tree, and nothing the app displays is read.
 */
class AutoExecutor internal constructor(private val service: AccessibilityService) {
    /** The app the run plays in; set by the run before it opens the app. */
    @Volatile
    var app: App = App.INSTAGRAM

    private val pkg: String get() = app.packageName

    /** [via] says how it was done, [why] why it failed (both end up in the session's `a` line). */
    data class Outcome(val ok: Boolean, val via: String? = null, val why: String? = null)

    /** False until the service is re-enabled after an update that added the gesture capability. */
    fun canPerformGestures(): Boolean =
        (service.serviceInfo?.capabilities ?: 0) and AccessibilityServiceInfo.CAPABILITY_CAN_PERFORM_GESTURES != 0

    fun appInForeground(): Boolean {
        val root = service.rootInActiveWindow ?: return false
        val inFront = root.packageName?.toString() == pkg
        NodeSupport.recycle(root)
        return inFront
    }

    /** Plays one action. Waits and snapshots are handled by the caller. */
    suspend fun execute(action: AutoAction): Outcome = when (action) {
        AutoAction.ToMain -> toMain()
        is AutoAction.Click -> click(action.id)
        is AutoAction.Tap -> tapPx(action.x * width(), action.y * height(), "tap")
        is AutoAction.BarItem -> barItem(action.index)
        is AutoAction.Swipe -> swipe(action.direction)
        AutoAction.Back -> back()
        is AutoAction.SetText -> setText(action.id, action.value)
        AutoAction.Await -> awaitApp()
        AutoAction.Launch -> launch()
        AutoAction.Home -> home()
        is AutoAction.Expect -> expect(action.check, action.timeoutMs)
        is AutoAction.Wait, AutoAction.Snapshot, is AutoAction.Rules -> Outcome(false, why = "notAnExecutorAction")
    }

    private fun home(): Outcome =
        if (service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)) {
            Outcome(true, via = "global")
        } else {
            Outcome(false, why = "rejected")
        }

    /** Waits for the app to come to the front, for as long as [timeoutMs]. */
    private suspend fun awaitApp(timeoutMs: Long = LAUNCH_WAIT_MS): Outcome {
        val begin = SystemClock.uptimeMillis()
        while (SystemClock.uptimeMillis() - begin < timeoutMs) {
            if (appInForeground()) return Outcome(true, via = "front")
            delay(POLL_MS)
        }
        return Outcome(false, why = "timeout")
    }

    /**
     * Makes sure the app is on screen. If it is not, the service opens it (an accessibility service may start
     * an activity from the background, but not every Android version lets it): the launcher intent first and, if
     * the app has not come after a few seconds, the list of recent apps, where the card of the app just left is
     * the one in the middle.
     */
    private suspend fun launch(): Outcome {
        if (appInForeground()) return Outcome(true, via = "already")
        val intent = service.packageManager.getLaunchIntentForPackage(pkg)
            ?: return Outcome(false, why = "noLaunchIntent")
        try {
            service.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            return Outcome(false, why = "refused")
        }
        if (awaitApp(LAUNCH_FALLBACK_MS).ok) return Outcome(true, via = "intent")
        if (!service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS)) {
            return Outcome(false, why = "intentIgnored")
        }
        delay(RECENTS_SETTLE_MS)
        tapPx(width() * 0.5f, height() * 0.45f, "tap")
        val result = awaitApp()
        return if (result.ok) Outcome(true, via = "recents") else Outcome(false, why = "timeout")
    }

    /**
     * Waits until [check] holds, looking every 100 ms for [timeoutMs] at the most. On success `via` is what was
     * seen and the time it took is the action's `ms`; on failure `why` is `got:` and what was seen last.
     */
    private suspend fun expect(check: Check, timeoutMs: Long): Outcome {
        val begin = SystemClock.uptimeMillis()
        var outStreak = 0
        while (true) {
            val reading = read(check)
            // Instagram can be unreadable for a moment while a screen changes: "out" must hold for half a second.
            outStreak = if (check == Check.Out && reading.holds) outStreak + 1 else 0
            val passed = if (check == Check.Out) outStreak >= OUT_STREAK else reading.holds
            if (passed) return Outcome(true, via = reading.seen)
            if (SystemClock.uptimeMillis() - begin >= timeoutMs) return Outcome(false, why = "got:${reading.seen}")
            delay(POLL_MS)
        }
    }

    private class Reading(val holds: Boolean, val seen: String)

    private fun read(check: Check): Reading {
        if (check == Check.Out) {
            val inFront = appInForeground()
            return Reading(!inFront, if (inFront) "app" else "out")
        }
        val root = appRoot() ?: return Reading(false, "notInstagram")
        try {
            return when (check) {
                is Check.TabIs -> {
                    val tab = selectedTab(root)
                    Reading(tab == check.tab, tab?.name ?: "none")
                }
                is Check.ViewShown -> {
                    val node = find(root, check.id)
                    node?.let { NodeSupport.recycle(it) }
                    Reading(node != null, if (node != null) "shown" else "absent")
                }
                is Check.ViewGone -> {
                    val node = find(root, check.id)
                    node?.let { NodeSupport.recycle(it) }
                    Reading(node == null, if (node != null) "shown" else "absent")
                }
                is Check.Focused -> {
                    val node = find(root, check.id)
                    val focused = node?.isFocused == true
                    node?.let { NodeSupport.recycle(it) }
                    Reading(focused, if (node == null) "absent" else if (focused) "focused" else "notFocused")
                }
                Check.Out -> Reading(false, "?")
            }
        } finally {
            NodeSupport.recycle(root)
        }
    }

    /** The tab whose bar item is selected, or null when no tab bar is showing. */
    private fun selectedTab(root: AccessibilityNodeInfo): Tab? {
        for (tab in Tab.entries) {
            val nodes = root.findAccessibilityNodeInfosByViewId("$pkg:id/${tab.viewId}")
            if (nodes.isNullOrEmpty()) continue
            var selected = false
            for (node in nodes) {
                if (node.isSelected) selected = true
                NodeSupport.recycle(node)
            }
            if (selected) return tab
        }
        return null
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
        val root = appRoot() ?: return Bar.NOT_INSTAGRAM
        try {
            for (id in tabIds()) {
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
        val root = appRoot() ?: return Located.NotInstagram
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

    /**
     * Taps the item of the bottom bar. YouTube's bar is found by its view id; its items are the children of the first
     * node below it that has more than one (on the A23 the bar holds a single LinearLayout, whose children are the
     * buttons: the first run took that wrapper for the item and tapped the middle of the bar). The item at [index] is
     * tapped at its centre. If the bar or the item cannot be found the tap goes where that item would be in a bar of
     * [BAR_ITEMS] equal items, which the `via` of the action line says (`barGuess`).
     */
    private suspend fun barItem(index: Int): Outcome {
        if (app != App.YOUTUBE) return Outcome(false, why = "noBar")
        val root = appRoot() ?: return Outcome(false, why = "notInstagram")
        var x: Float? = null
        var y: Float? = null
        try {
            val bar = tabIds().firstNotNullOfOrNull { find(root, it) }
            if (bar != null) {
                try {
                    val center = itemCenter(bar, index)
                    if (center != null) {
                        x = center.first
                        y = center.second
                    }
                } finally {
                    NodeSupport.recycle(bar)
                }
            }
        } finally {
            NodeSupport.recycle(root)
        }
        val px = x
        val py = y
        if (px != null && py != null) return tapPx(px, py, "bar")
        return tapPx(width() * (index + 0.5f) / BAR_ITEMS, height() * BAR_GUESS_Y, "barGuess")
    }

    /** The centre of the [index]-th item of [bar], or null when it has none. [bar] stays the caller's to recycle. */
    private fun itemCenter(bar: AccessibilityNodeInfo, index: Int): Pair<Float, Float>? {
        var holder = bar
        var owned = false
        try {
            // Unwrap: a node with a single child is a wrapper, the items are the children of the first node with several.
            var depth = 0
            while (holder.childCount == 1 && depth < MAX_BAR_WRAPPERS) {
                val inner = holder.getChild(0) ?: return null
                if (owned) NodeSupport.recycle(holder)
                holder = inner
                owned = true
                depth++
            }
            if (index >= holder.childCount) return null
            val item = holder.getChild(index) ?: return null
            try {
                val b = NodeSupport.bounds(item)
                return if (b.isEmpty) null else Pair(b.exactCenterX(), b.exactCenterY())
            } finally {
                NodeSupport.recycle(item)
            }
        } finally {
            if (owned) NodeSupport.recycle(holder)
        }
    }

    private suspend fun click(id: String): Outcome = when (val located = clickNow(id)) {
        Located.NotInstagram -> Outcome(false, why = "notInstagram")
        Located.NotFound -> Outcome(false, why = "notFound")
        Located.Clicked -> Outcome(true, via = "action")
        is Located.NeedsTap -> tapPx(located.x, located.y, "tap")
    }

    private fun setText(id: String, value: String): Outcome {
        val root = appRoot() ?: return Outcome(false, why = "notInstagram")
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

    /** The root of the active window if it is the app's; the caller recycles it. */
    private fun appRoot(): AccessibilityNodeInfo? {
        val root = service.rootInActiveWindow ?: return null
        if (root.packageName?.toString() == pkg) return root
        NodeSupport.recycle(root)
        return null
    }

    /**
     * First visible node with this view id. An id without ':' is tried as a resource id of the app
     * first, then as is (Compose screens expose bare ids without a package prefix).
     */
    private fun find(root: AccessibilityNodeInfo, id: String): AccessibilityNodeInfo? {
        val candidates = if (id.contains(':')) listOf(id) else listOf("$pkg:id/$id", id)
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

    /** The views whose presence says that the app shows its main screen (its bottom bar). */
    private fun tabIds(): List<String> = when (app) {
        App.INSTAGRAM -> INSTAGRAM_TAB_IDS
        App.YOUTUBE -> YOUTUBE_BAR_IDS
    }

    private companion object {
        const val MAX_BACKS = 6
        /** Items of YouTube's bottom bar on the A23 (21.49): Home, Shorts, Create, and a fourth. Only a fallback. */
        const val BAR_ITEMS = 4
        const val MAX_BAR_WRAPPERS = 3
        const val BAR_GUESS_Y = 0.93f
        const val POLL_MS = 100L
        const val OUT_STREAK = 5
        const val LAUNCH_WAIT_MS = 20_000L
        const val LAUNCH_FALLBACK_MS = 4_000L
        const val RECENTS_SETTLE_MS = 1_200L
        const val BACK_SETTLE_MS = 700L
        const val TAP_MS = 50L
        const val SWIPE_MS = 350L
        val INSTAGRAM_TAB_IDS = listOf("direct_tab", "feed_tab", "search_tab", "clips_tab", "profile_tab")
        val YOUTUBE_BAR_IDS = listOf("pivot_bar")
    }
}
