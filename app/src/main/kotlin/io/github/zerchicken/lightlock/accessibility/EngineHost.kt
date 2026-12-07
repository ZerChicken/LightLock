package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.engine.Engine
import io.github.zerchicken.lightlock.engine.FeedSuggestion
import io.github.zerchicken.lightlock.engine.LaunchOutcome
import io.github.zerchicken.lightlock.engine.Move
import io.github.zerchicken.lightlock.engine.Tab
import io.github.zerchicken.lightlock.engine.ViewIds
import io.github.zerchicken.lightlock.rules.RulesStore

/**
 * The five kinds of event the engine needs, and nothing else (the fifth tells that the focus left the
 * search field, and is looked at only while the Search tab is shown). The normal edition declares them in
 * its service configuration; the development edition subscribes to them at run time while it blocks.
 */
internal const val ENGINE_EVENT_TYPES: Int =
    AccessibilityEvent.TYPE_VIEW_SELECTED or
        AccessibilityEvent.TYPE_VIEW_CLICKED or
        AccessibilityEvent.TYPE_VIEW_SCROLLED or
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
        AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED

/**
 * Where the development edition's host reports what it decides, so that a test session can show why
 * something did or did not happen. [what] is a short name and [detail] holds codes only (tab names, view
 * ids, numbers), never anything Instagram displays. The normal edition passes none.
 */
internal fun interface EngineTrace {
    fun note(what: String, detail: String)
}

/**
 * Connects the [Engine] to an accessibility service: feeds it the four kinds of event it needs and
 * carries out its moves. Everything runs on the main thread.
 *
 * It never reads displayed text: sources are told apart by view id and window by class name. Looking
 * at the tree is limited to targeted searches by view id. No standing polling: the only timers are the
 * engine's own deadline, the short waits before clicking the search field and, for a few seconds after
 * a launch (the first window event after a short silence) or a redirect, a look at the selected tab
 * every 100 ms until Messages shows (eight seconds at most for a launch, 2.5 s for a redirect), and, when
 * the main window comes back after another window (Back from a conversation sends no tab selection), the
 * same look for under a second, ended early once two looks in a row agree.
 */
internal class EngineHost(
    private val service: AccessibilityService,
    private val engine: Engine = Engine(),
    /** Told, by a short code and never with anything Instagram shows, why a click found no target. */
    private val diagnostics: ((String) -> Unit)? = null,
    /** Told every decision, for the test sessions of the development edition. */
    private val trace: EngineTrace? = null,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { onTick() }
    private val probe = Runnable { onProbe() }
    private var probeScheduled = false
    private var lastEventAt: Long? = null
    private var focusTriesLeft = 0
    private var lastClickReportAt = Long.MIN_VALUE / 2
    private var feedMarkerReported = false

    /** When the posted [tick] is due, or [NO_TICK]: events come often and the deadline seldom moves. */
    private var tickDue = NO_TICK

    /** Reused for every look at the feed marker (main thread only). */
    private val bounds = Rect()
    private val focus = Runnable { onFocusSearch() }
    private val refreshAgain = Runnable { onRefreshAgain() }

    init {
        // The loop guards report to the development journal only.
        trace?.let { sink -> engine.onBreaker = { sink.note("breaker", it) } }
    }

    private inline fun note(what: String, detail: () -> String) {
        val sink = trace ?: return
        sink.note(what, detail())
    }

    /** The service delivers every event of its three subscribed types here. */
    fun onEvent(event: AccessibilityEvent) {
        if (!RulesStore.enabled.value) return
        val now = SystemClock.uptimeMillis()
        val gap = lastEventAt?.let { now - it }
        val quiet = gap == null || gap >= QUIET_MS
        lastEventAt = now
        val rules = RulesStore.current
        if (engine.rules !== rules) engine.rules = rules
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SELECTED -> {
                val id = sourceViewId(event)
                if (Tab.fromViewId(id) != null) note("sel") { id.orEmpty() }
                perform(engine.onTabSelected(id, event.eventTime, now))
            }

            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                // Thread scrolling floods clicks from the message list; they are never of interest. Nor are
                // those of a text field: the Explorer grid has none, and the search field's own click is not a tap on it.
                if (!engine.wantsClickSource(now) || isRecyclerView(event) || isEditText(event)) return
                val id = sourceViewId(event)
                note("clk") { id ?: "?" }
                perform(engine.onClicked(id, now))
            }

            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                // Lists scroll all the time and only view pagers matter, told apart by class, which
                // costs no call to Instagram. The one other thing of interest is the Home feed, and
                // only while Home is consultable and limited.
                if (!isViewPager(event)) {
                    // First the indexes of the feed list, which the event carries and which cost no call to
                    // Instagram: they tell that the feed went past the marker even when it left the screen
                    // between two looks. Then, at most every 300 ms, the look for the marker itself.
                    if (engine.wantsFeedMoves() && isVerticalListScroll(event)) {
                        val bound = engine.markerBound
                        val move = engine.onFeedMoved(event.fromIndex, event.toIndex, event.itemCount, now)
                        if (move != Move.None) {
                            note("feed") {
                                "past fi=${event.fromIndex} ti=${event.toIndex} ic=${event.itemCount} max=$bound"
                            }
                            perform(move)
                            return
                        }
                    }
                    if (engine.wantsFeedScroll(now)) {
                        val look = lookAtFeed()
                        val limit = feedLimit()
                        val move = engine.onFeedScrolled(look.markerTop, limit, now, look.suggestion)
                        note("feed") {
                            "top=${look.markerTop ?: "none"} limit=$limit sugg=${look.suggestion ?: "none"} " +
                                engine.feedState()
                        }
                        perform(move)
                    }
                    return
                }
                val source = event.source ?: return
                try {
                    val visible = source.isVisibleToUser
                    note("pager") {
                        "${source.viewIdResourceName} from=${event.fromIndex} to=${event.toIndex} " +
                            "count=${event.itemCount} visible=$visible"
                    }
                    perform(
                        engine.onPagerScrolled(
                            viewId = source.viewIdResourceName,
                            fromIndex = event.fromIndex,
                            toIndex = event.toIndex,
                            itemCount = event.itemCount,
                            visible = visible,
                            now = now,
                        ),
                    )
                } finally {
                    recycle(source)
                }
            }

            AccessibilityEvent.TYPE_VIEW_TEXT_SELECTION_CHANGED -> {
                // Typing sends these all the time: only the search field of the Search tab matters.
                if (!engine.wantsSearchFieldEvents()) return
                val source = event.source ?: return
                try {
                    if (ViewIds.bare(source.viewIdResourceName) == SEARCH_FIELD_ID) {
                        perform(engine.onSearchField(source.isFocused, now))
                    }
                } finally {
                    recycle(source)
                }
            }

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val main = event.className?.toString() == MAIN_ACTIVITY
                note("win") {
                    "${if (main) "main" else "other"} quiet=$quiet gap=${gap ?: -1} " +
                        "cls=${event.className?.toString()?.substringAfterLast('.')}"
                }
                if (main) {
                    onMainWindow(now, quiet)
                } else {
                    perform(engine.onOtherWindowShown(now, quiet))
                    scheduleProbe()
                }
            }
        }
        reportLaunch()
        schedule()
        scheduleProbe()
    }

    /** Cancels what is pending; the service is going away. */
    fun stop() {
        handler.removeCallbacksAndMessages(null)
        probeScheduled = false
        tickDue = NO_TICK
    }

    private fun onMainWindow(now: Long, quiet: Boolean) {
        val look = lookAtTabs()
        val selected = look.selected
        note("main") { "sel=${selected?.name ?: "none"} bar=${look.barShown}" }
        perform(engine.onMainWindowShown(selected, now, quiet, look.barShown))
        scheduleProbe()
    }

    /**
     * During a launch (or while a main window shows no tab bar yet) the engine asks again every 100 ms
     * until Messages is selected or time is up. One look is pending at a time: events arriving in
     * between do not push it back.
     */
    private fun scheduleProbe() {
        if (probeScheduled || !engine.isProbing(SystemClock.uptimeMillis())) return
        probeScheduled = true
        handler.postDelayed(probe, engine.probeIntervalMs)
    }

    private fun onProbe() {
        probeScheduled = false
        val now = SystemClock.uptimeMillis()
        // Once time is up the engine only needs to hear it: no look at Instagram.
        val probing = engine.isProbing(now)
        val look = if (probing) lookAtTabs() else TabLook(null, false)
        val selected = look.selected
        note("probe") { "sel=${selected?.name ?: "none"} bar=${look.barShown} probing=$probing" }
        perform(engine.onProbe(selected, now, look.barShown))
        reportLaunch()
        schedule()
        scheduleProbe()
    }

    /** Development edition: says on screen that a launch was seen and how it ended (codes only). */
    private fun reportLaunch() {
        if (diagnostics == null && trace == null) return
        if (engine.takeLaunchStarted()) {
            note("launch") { "started" }
            diagnostics?.invoke("ouverture détectée")
        }
        val result = engine.takeLaunchResult() ?: return
        note("launch") { "${result.outcome.name} ${result.ms}ms" }
        val report = diagnostics ?: return
        report(
            when (result.outcome) {
                LaunchOutcome.MESSAGES -> "Messages après ${result.ms} ms"
                LaunchOutcome.TIMEOUT -> "ouverture : Messages non atteint"
                LaunchOutcome.USER -> "ouverture : onglet choisi"
            },
        )
    }

    private fun onTick() {
        tickDue = NO_TICK
        perform(engine.onTick(SystemClock.uptimeMillis()))
        schedule()
    }

    /** Keeps one [tick] posted for the engine's deadline; the one already waiting is kept if it is the right one. */
    private fun schedule() {
        val due = engine.deadline
        if (due == null) {
            if (tickDue != NO_TICK) {
                handler.removeCallbacks(tick)
                tickDue = NO_TICK
            }
            return
        }
        if (due == tickDue) return
        handler.removeCallbacks(tick)
        tickDue = due
        handler.postDelayed(tick, (due - SystemClock.uptimeMillis()).coerceAtLeast(0))
    }

    private fun perform(move: Move) {
        if (move != Move.None) note("move") { "${describe(move)} tab=${engine.currentTab?.name ?: "none"}" }
        try {
            when (move) {
                Move.None -> Unit
                is Move.ClickTab -> clickTab(move.tab)
                Move.FocusSearch -> startFocusSearch()
                Move.Back -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                Move.RefreshFeed -> refreshFeed()
                Move.Leave -> {
                    // Messages first, so that Instagram does not wait on Home the next time.
                    clickTab(Tab.MESSAGES)
                    service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
                }
            }
        } catch (ignored: RuntimeException) {
            // The service may have been disconnected between the event and the action: nothing to do.
        }
        if (engine.takePauseNotice()) {
            note("pause") { "breaker" }
            Toast.makeText(service, R.string.engine_paused_notice, Toast.LENGTH_LONG).show()
        }
    }

    private fun describe(move: Move): String = when (move) {
        Move.None -> "None"
        is Move.ClickTab -> "ClickTab ${move.tab.name}"
        Move.FocusSearch -> "FocusSearch"
        Move.Back -> "Back"
        Move.RefreshFeed -> "RefreshFeed"
        Move.Leave -> "Leave"
    }

    /** The field is not always ready when the tab is selected: wait a little, and try once more. */
    private fun startFocusSearch() {
        focusTriesLeft = FOCUS_DELAYS_MS.size
        scheduleFocus()
    }

    private fun scheduleFocus() {
        handler.removeCallbacks(focus)
        if (focusTriesLeft <= 0) return
        handler.postDelayed(focus, FOCUS_DELAYS_MS[FOCUS_DELAYS_MS.size - focusTriesLeft])
    }

    private fun onFocusSearch() {
        focusTriesLeft--
        // The user may have left the Search tab in the meantime; an unknown tab is not a reason to stop.
        val tab = engine.currentTab
        if (tab != null && tab != Tab.SEARCH) {
            focusTriesLeft = 0
            return
        }
        val outcome = try {
            clickSearchField()
        } catch (ignored: RuntimeException) {
            FocusOutcome.REFUSED
        }
        note("focus") { "${outcome.name} left=$focusTriesLeft" }
        when {
            outcome == FocusOutcome.DONE -> focusTriesLeft = 0
            focusTriesLeft > 0 -> scheduleFocus()
            else -> diagnostics?.invoke("recherche : ${outcome.code}")
        }
    }

    /**
     * Clicks the search field, which is on screen only while the Search page is (the pager keeps the
     * other pages off screen). Done when the click went through or the field already has the focus.
     */
    private fun clickSearchField(): FocusOutcome {
        val root = instagramRoot() ?: return FocusOutcome.NO_WINDOW
        try {
            val node = findVisible(root, SEARCH_FIELD_RESOURCE) ?: return FocusOutcome.ABSENT
            try {
                if (node.isFocused) return FocusOutcome.DONE
                return if (clickWithAncestors(node)) FocusOutcome.DONE else FocusOutcome.REFUSED
            } finally {
                recycle(node)
            }
        } finally {
            recycle(root)
        }
    }

    /** Clicks the node, or the first clickable ancestor within a few levels if the node is not clickable. */
    private fun clickWithAncestors(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo = node
        var depth = 0
        while (true) {
            val owned = current !== node
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                if (owned) recycle(current)
                return true
            }
            val parent = current.parent
            if (owned) recycle(current)
            if (parent == null || ++depth > MAX_CLICK_ANCESTORS) {
                if (parent != null) recycle(parent)
                return false
            }
            current = parent
        }
    }

    /**
     * Clicks a tab of the bar. A click that does not go through is not final: during a launch, and for a
     * moment after any redirect, the engine asks again. The development edition says why, at most once
     * in a while, so that the retries do not pile up messages.
     */
    private fun clickTab(tab: Tab) {
        val outcome = try {
            tryClickTab(tab)
        } catch (ignored: RuntimeException) {
            FocusOutcome.REFUSED
        }
        note("click") { "${tab.name} ${outcome.name}" }
        if (outcome == FocusOutcome.DONE) return
        val report = diagnostics ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastClickReportAt < CLICK_REPORT_GAP_MS) return
        lastClickReportAt = now
        report("clic ${tab.name.lowercase()} : ${outcome.code}")
    }

    private fun tryClickTab(tab: Tab): FocusOutcome {
        val root = instagramRoot() ?: return FocusOutcome.NO_WINDOW
        try {
            val node = findTabNode(root, tab) ?: return FocusOutcome.ABSENT
            try {
                return if (clickWithAncestors(node)) FocusOutcome.DONE else FocusOutcome.REFUSED
            } finally {
                recycle(node)
            }
        } finally {
            recycle(root)
        }
    }

    /** The node of a tab, visible if possible: while Instagram opens, the bar may not count as visible yet. */
    private fun findTabNode(root: AccessibilityNodeInfo, tab: Tab): AccessibilityNodeInfo? {
        val nodes = root.findAccessibilityNodeInfosByViewId(TAB_RESOURCES[tab.ordinal])
        if (nodes.isNullOrEmpty()) return null
        var best: AccessibilityNodeInfo? = null
        for (node in nodes) {
            if (best == null || (!best.isVisibleToUser && node.isVisibleToUser)) {
                if (best != null) recycle(best)
                best = node
            } else {
                recycle(node)
            }
        }
        return best
    }

    /** What one look at the Home feed found: the marker's top edge, and what the algorithm put in it. */
    private class FeedLook(val markerTop: Int?, val suggestion: FeedSuggestion?)

    /**
     * One look at the Home feed, by view id (targeted searches, no walk of the tree): the marker if the
     * limit is on, then the suggestions if their guard is on, in the order of [FEED_SUGGESTION_RESOURCES]
     * and stopping at the first one visible. Only a view that shows counts ([findVisible]): the feed
     * stays in the tree, off screen, while another tab is shown.
     */
    private fun lookAtFeed(): FeedLook {
        val root = instagramRoot() ?: return FeedLook(null, null)
        try {
            val markerTop = if (engine.looksForMarker) markerTop(root) else null
            val suggestion = if (engine.looksForSuggestions || engine.looksForAds) suggestionIn(root) else null
            return FeedLook(markerTop, suggestion)
        } finally {
            recycle(root)
        }
    }

    /** Top edge on screen of the « Vous êtes à jour » marker if it is showing, otherwise null. */
    private fun markerTop(root: AccessibilityNodeInfo): Int? {
        for (resource in FEED_END_RESOURCES) {
            val node = findVisible(root, resource) ?: continue
            try {
                node.getBoundsInScreen(bounds)
                if (!feedMarkerReported) {
                    feedMarkerReported = true
                    diagnostics?.invoke("limite : marqueur « à jour » vu")
                }
                return bounds.top
            } finally {
                recycle(node)
            }
        }
        feedMarkerReported = false
        return null
    }

    /** The first suggestion showing in the feed, otherwise null. */
    private fun suggestionIn(root: AccessibilityNodeInfo): FeedSuggestion? {
        for ((resource, suggestion) in FEED_SUGGESTION_RESOURCES) {
            if (!engine.watches(suggestion)) continue
            val node = findVisible(root, resource) ?: continue
            recycle(node)
            return suggestion
        }
        return null
    }

    /** The line the marker may not rise above: half way up the screen. */
    private fun feedLimit(): Int = (service.resources.displayMetrics.heightPixels * FEED_LIMIT_FRACTION).toInt()

    /**
     * Taps the Home tab, which brings the feed back to its top, then once more a moment later, at the top,
     * which reloads it. The second tap is skipped if the user has left Home in the meantime.
     */
    private fun refreshFeed() {
        clickTab(Tab.HOME)
        handler.removeCallbacks(refreshAgain)
        handler.postDelayed(refreshAgain, REFRESH_GAP_MS)
    }

    private fun onRefreshAgain() {
        if (engine.currentTab != Tab.HOME) return
        try {
            clickTab(Tab.HOME)
        } catch (ignored: RuntimeException) {
            // The service may have been disconnected meanwhile.
        }
    }

    /** What one look at the tab bar found: the selected tab, and whether the bar is there at all. */
    private class TabLook(val selected: Tab?, val barShown: Boolean)

    /**
     * The tab whose bar item is selected, or none; the bar can be shown with no tab selected, which is not
     * the same as no bar yet (ENG-DEM-01, build 31).
     */
    private fun lookAtTabs(): TabLook {
        val root = instagramRoot() ?: return TabLook(null, false)
        try {
            // Home first: with no item for it the bar is not there at all, which saves four more searches;
            // with one, the same answer tells whether Home is the selected tab.
            val home = root.findAccessibilityNodeInfosByViewId(TAB_RESOURCES[Tab.HOME.ordinal])
            if (home.isNullOrEmpty()) return TabLook(null, false)
            if (anySelected(home)) return TabLook(Tab.HOME, true)
            for (tab in Tab.entries) {
                if (tab == Tab.HOME) continue
                val nodes = root.findAccessibilityNodeInfosByViewId(TAB_RESOURCES[tab.ordinal])
                if (!nodes.isNullOrEmpty() && anySelected(nodes)) return TabLook(tab, true)
            }
            return TabLook(null, true)
        } finally {
            recycle(root)
        }
    }

    /** True if one of the nodes is selected; recycles all of them. */
    private fun anySelected(nodes: List<AccessibilityNodeInfo>): Boolean {
        var selected = false
        for (node in nodes) {
            if (node.isSelected) selected = true
            recycle(node)
        }
        return selected
    }

    /** The first of the nodes of that view that is visible to the user (the others are recycled), or null. */
    private fun findVisible(root: AccessibilityNodeInfo, resource: String): AccessibilityNodeInfo? {
        val nodes = root.findAccessibilityNodeInfosByViewId(resource)
        if (nodes.isNullOrEmpty()) return null
        var best: AccessibilityNodeInfo? = null
        for (node in nodes) {
            if (best == null && node.isVisibleToUser) best = node else recycle(node)
        }
        return best
    }

    /** The root of the active window if it is Instagram's; the caller recycles it. */
    private fun instagramRoot(): AccessibilityNodeInfo? {
        val root = service.rootInActiveWindow ?: return null
        if (root.packageName?.toString() == PACKAGE) return root
        recycle(root)
        return null
    }

    private fun sourceViewId(event: AccessibilityEvent): String? {
        val source = event.source ?: return null
        try {
            return source.viewIdResourceName
        } finally {
            recycle(source)
        }
    }

    private fun isViewPager(event: AccessibilityEvent): Boolean =
        event.className?.toString()?.endsWith("ViewPager") == true

    private fun isRecyclerView(event: AccessibilityEvent): Boolean =
        event.className?.toString()?.endsWith("RecyclerView") == true

    /**
     * A list scrolled up or down, by the deltas of the event (API 28 and later; before, the feed safety
     * past the marker is simply not there). The stories tray scrolls sideways, so it never counts.
     */
    private fun isVerticalListScroll(event: AccessibilityEvent): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            event.scrollDeltaY != 0 && event.scrollDeltaX == 0 &&
            event.itemCount > 0 && event.fromIndex >= 0 && event.toIndex >= event.fromIndex

    private fun isEditText(event: AccessibilityEvent): Boolean =
        event.className?.toString()?.endsWith("EditText") == true

    /** Nodes must be recycled below API 33; from 33 on the call is a no-op and deprecated. */
    @Suppress("DEPRECATION")
    private fun recycle(node: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) node.recycle()
    }

    /** What came of one try at clicking the search field; [code] goes to the diagnostics. */
    private enum class FocusOutcome(val code: String) {
        DONE("ok"),
        NO_WINDOW("fenêtre Instagram absente"),
        ABSENT("champ introuvable"),
        REFUSED("clic refusé"),
    }

    private companion object {
        const val PACKAGE = "com.instagram.android"
        const val MAIN_ACTIVITY = "com.instagram.mainactivity.InstagramMainActivity"

        /**
         * Instagram sends nothing while it is off screen, and every navigation inside it starts with a
         * click or a scroll: a window event after this long a silence is Instagram being opened (or
         * brought back: leaving it and coming back takes a few seconds at the least).
         */
        const val QUIET_MS = 5_000L

        /** Views up the tree that may carry the click when the field itself is not clickable. */
        const val MAX_CLICK_ANCESTORS = 3

        /** Time between the two taps of a refresh: long enough for the feed to have reached its top. */
        const val REFRESH_GAP_MS = 900L

        /** Least time between two reports of a failed tab click, in the development edition. */
        const val CLICK_REPORT_GAP_MS = 3_000L

        /**
         * Views of the « Vous êtes à jour » unit of the Home feed. The container is the one seen in the
         * snapshots of ENG-ACC-01 on the A23 (Instagram 457); the title was not seen and is only a spare.
         * The unit stays in the tree, off screen, while another tab is shown, which is why only a visible
         * one counts ([findVisible]).
         */
        val FEED_END_RESOURCES = arrayOf(
            "$PACKAGE:id/end_of_feed_demarcator_container",
            "$PACKAGE:id/end_of_feed_demarcator_title",
        )

        /**
         * What tells, in the Home feed, that the algorithm and not an account the user follows chose what is
         * showing (D13). All three were seen in the snapshots of the A23 (Instagram 457), offline only:
         * `clips_items_view` and `clips_header_title` are the strip of Reels (and its title) that comes in
         * after « Vous êtes à jour », `inline_follow_button` the « Suivre » of the header of a suggested or
         * sponsored post. Whether a collaboration post of a followed account carries it too is not known
         * (hence the rule is off by default). Checked in this order, the strip of Reels first.
         */
        val FEED_SUGGESTION_RESOURCES = arrayOf(
            "$PACKAGE:id/clips_items_view" to FeedSuggestion.REELS_SHELF,
            "$PACKAGE:id/clips_header_title" to FeedSuggestion.REELS_SHELF,
            "$PACKAGE:id/inline_follow_button" to FeedSuggestion.SUGGESTED_POST,
            "$PACKAGE:id/cta_container" to FeedSuggestion.AD,
            "$PACKAGE:id/larger_cta_top_buffer" to FeedSuggestion.AD,
        )

        /** Full resource names of the tab bar items, built once: a look at the bar asks for several. */
        val TAB_RESOURCES = Array(Tab.entries.size) { "$PACKAGE:id/${Tab.entries[it].viewId}" }

        /** [tickDue] when no tick is posted. */
        const val NO_TICK = Long.MIN_VALUE

        /** The marker may rise to this fraction of the screen height from the top, and no higher. */
        const val FEED_LIMIT_FRACTION = 0.5

        /** The search field of the Search tab, a button until clicked (A23, Instagram 457). */
        const val SEARCH_FIELD_ID = "action_bar_search_edit_text"
        const val SEARCH_FIELD_RESOURCE = "$PACKAGE:id/$SEARCH_FIELD_ID"

        /** Waits before clicking the search field, then between the tries: about three seconds at most. */
        val FOCUS_DELAYS_MS = longArrayOf(250L, 400L, 600L, 900L, 1_300L)
    }
}
