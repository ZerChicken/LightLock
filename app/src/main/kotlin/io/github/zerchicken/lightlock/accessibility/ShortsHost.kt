package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.engine.ShortsEngine
import io.github.zerchicken.lightlock.engine.ShortsMove
import io.github.zerchicken.lightlock.rules.RulesStore

/**
 * Connects the [ShortsEngine] to an accessibility service: feeds it the clicks, window changes and scrolls of
 * YouTube and carries out its one move, the system Back. Everything runs on the main thread.
 *
 * It never reads displayed text: a click is told to be on the bottom bar by the view ids above it and by where
 * it lies, a Shorts player by view ids that only it has. Looks are targeted searches by view id, made only
 * for a short while after a click or a window change that may have opened a player (every 250 ms, 2.5 s at the
 * most, ended as soon as the player is seen), and, once a player is known to be open, at a scroll that looks like
 * the Shorts pager. Before every Back the player is looked for once more: Back from Home would leave YouTube.
 *
 * The bar (`pivot_bar`), the player (`reel_player_page_container`) and the pager (`reel_recycler`) are measured on the
 * A23 (YouTube 21.49, see docs/OBSERVATIONS.md); the other player ids are those other open-source blockers use. The
 * development edition traces what it sees so that the rest can be checked.
 */
internal class ShortsHost(
    private val service: AccessibilityService,
    private val engine: ShortsEngine = ShortsEngine(),
    /** Told, by a short code and never with anything YouTube shows, what the host found. */
    private val diagnostics: ((String) -> Unit)? = null,
    /** Told every decision, for the test sessions of the development edition. */
    private val trace: EngineTrace? = null,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val probe = Runnable { onProbe() }
    private var probeScheduled = false
    private var reportedPlayer: String? = null
    private var lastPlayer: String? = null

    /** Reused for every look at a click's bounds (main thread only). */
    private val bounds = Rect()

    private inline fun note(what: String, detail: () -> String) {
        val sink = trace ?: return
        sink.note(what, detail())
    }

    /** The service delivers every event of YouTube here. */
    fun onEvent(event: AccessibilityEvent) {
        if (!RulesStore.enabled.value) return
        val rules = RulesStore.current
        if (engine.rules !== rules) engine.rules = rules
        if (!engine.active()) return
        val now = SystemClock.uptimeMillis()
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                if (!engine.wantsClicks() || isEditText(event)) return
                val onBar = clickedOnBar(event)
                note("yclk") { "bar=$onBar open=${engine.sessionOpen}" }
                engine.onClicked(onBar, now)
            }

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                note("ywin") { event.className?.toString()?.substringAfterLast('.').orEmpty() }
                engine.onWindowShown(now)
            }

            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                onScrolled(event, now)
                return
            }

            else -> return
        }
        scheduleProbe()
    }

    /** Cancels what is pending; the service is going away. */
    fun stop() {
        handler.removeCallbacksAndMessages(null)
        probeScheduled = false
    }

    /**
     * A scroll while a Shorts player is known to be open (before that it costs nothing: Home scrolls all the time).
     * Only a list whose view id says reel or shorts can be the pager; any other scroll is a stray, and a few
     * in a row make the host check that the player is still there.
     */
    private fun onScrolled(event: AccessibilityEvent, now: Long) {
        if (!engine.wantsScrolls()) return
        val vertical = isVertical(event)
        val id = sourceViewId(event)
        val pager = id != null && SHORTS_PREFIXES.any { id.startsWith(it) }
        if (!pager) {
            if (engine.onStray() && !playerVisible()) {
                note("yscroll") { "stray id=${id ?: "?"} gone" }
                engine.onPlayerGone()
            }
            return
        }
        val visible = playerVisible()
        note("yscroll") {
            "id=$id from=${event.fromIndex} to=${event.toIndex} count=${event.itemCount} " +
                "vertical=$vertical visible=$visible"
        }
        perform(engine.onShortsScrolled(event.fromIndex, event.toIndex, vertical, visible, now))
        scheduleProbe()
    }

    /** One look at a time while the engine wants them: the next is posted [ShortsEngine.probeIntervalMs] later. */
    private fun scheduleProbe() {
        if (probeScheduled || !engine.isProbing(SystemClock.uptimeMillis())) return
        probeScheduled = true
        handler.postDelayed(probe, engine.probeIntervalMs)
    }

    private fun onProbe() {
        probeScheduled = false
        val now = SystemClock.uptimeMillis()
        if (!engine.isProbing(now)) return
        val visible = playerVisible()
        note("yprobe") { "player=$visible id=${if (visible) lastPlayer else "-"}" }
        perform(engine.onProbe(visible, now))
        scheduleProbe()
    }

    private fun perform(move: ShortsMove) {
        if (move == ShortsMove.BACK) {
            try {
                // Back from Home leaves YouTube: the player must still be there at the moment of the press.
                if (playerVisible()) {
                    note("ymove") { "Back" }
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                } else {
                    note("ymove") { "Back skipped, player gone" }
                    engine.onPlayerGone()
                }
            } catch (ignored: RuntimeException) {
                // The service may have been disconnected between the event and the action: nothing to do.
            }
        }
        if (engine.takePauseNotice()) {
            note("ypause") { "breaker" }
            Toast.makeText(service, R.string.engine_paused_notice, Toast.LENGTH_LONG).show()
        }
    }

    /** Whether a view of the Shorts player is on screen. The id found is kept for the trace and the report. */
    private fun playerVisible(): Boolean {
        val root = youtubeRoot() ?: return false
        try {
            for (resource in PLAYER_RESOURCES) {
                val nodes = root.findAccessibilityNodeInfosByViewId(resource)
                if (nodes.isNullOrEmpty()) continue
                var visible = false
                for (node in nodes) {
                    if (node.isVisibleToUser) visible = true
                    recycle(node)
                }
                if (visible) {
                    lastPlayer = resource.substringAfter(":id/")
                    if (lastPlayer != reportedPlayer) {
                        reportedPlayer = lastPlayer
                        diagnostics?.invoke("shorts : lecteur $lastPlayer")
                    }
                    return true
                }
            }
            return false
        } finally {
            recycle(root)
        }
    }

    /**
     * Whether a click was on the bottom bar: a view of it (or up to a few levels below its container) or
     * anything whose centre lies in the foot of the screen, where the bar is.
     */
    private fun clickedOnBar(event: AccessibilityEvent): Boolean {
        val source = event.source ?: return false
        try {
            if (barId(source.viewIdResourceName)) return true
            source.getBoundsInScreen(bounds)
            val height = service.resources.displayMetrics.heightPixels
            if (!bounds.isEmpty && bounds.centerY() > height * BAR_TOP_FRACTION) return true
            return hasBarAncestor(source)
        } finally {
            recycle(source)
        }
    }

    private fun hasBarAncestor(source: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = source.parent
        var depth = 0
        while (current != null && depth < MAX_BAR_ANCESTORS) {
            if (barId(current.viewIdResourceName)) {
                recycle(current)
                return true
            }
            val next = current.parent
            recycle(current)
            current = next
            depth++
        }
        current?.let { recycle(it) }
        return false
    }

    private fun barId(viewId: String?): Boolean = viewId != null && viewId.substringAfter(":id/") in BAR_IDS

    /** The root of the active window if it is YouTube's; the caller recycles it. */
    private fun youtubeRoot(): AccessibilityNodeInfo? {
        val root = service.rootInActiveWindow ?: return null
        if (root.packageName?.toString() == PACKAGE) return root
        recycle(root)
        return null
    }

    private fun sourceViewId(event: AccessibilityEvent): String? {
        val source = event.source ?: return null
        try {
            return source.viewIdResourceName?.substringAfter(":id/")
        } finally {
            recycle(source)
        }
    }

    /** Up or down, by the deltas of the event (API 28 and later; before, the look for the player decides). */
    private fun isVertical(event: AccessibilityEvent): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.P || (event.scrollDeltaY != 0 && event.scrollDeltaX == 0)

    private fun isEditText(event: AccessibilityEvent): Boolean =
        event.className?.toString()?.endsWith("EditText") == true

    /** Nodes must be recycled below API 33; from 33 on the call is a no-op and deprecated. */
    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle()
    }

    private companion object {
        val PACKAGE = App.YOUTUBE.packageName

        /**
         * Views that only the Shorts player has. The first is the one seen on the A23 (21.49); the others are what
         * other open-source blockers report, kept as a fallback for other versions. The shelves of Home may use
         * `reel_recycler` and `shorts_container` too, so those are no sign of a player.
         */
        val PLAYER_RESOURCES = arrayOf(
            "reel_player_page_container",
            "reel_watch_player",
            "reel_watch_fragment_root",
            "shorts_video_pager",
        ).map { "$PACKAGE:id/$it" }.toTypedArray()

        /** The bottom bar of YouTube. */
        val BAR_IDS = setOf("pivot_bar")

        /** Views up the tree that may be the bar when the clicked view is one of its items. */
        const val MAX_BAR_ANCESTORS = 5

        /** A click centred below this fraction of the screen height is on the bar, whatever the ids say. */
        const val BAR_TOP_FRACTION = 0.88

        /** Start of the ids of the lists that can be the Shorts pager. */
        val SHORTS_PREFIXES = arrayOf("reel_", "shorts_")
    }
}
