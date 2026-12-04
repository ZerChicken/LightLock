package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.engine.Engine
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
 * Connects the [Engine] to an accessibility service: feeds it the four kinds of event it needs and
 * carries out its moves. Everything runs on the main thread.
 *
 * It never reads displayed text: sources are told apart by view id and window by class name. Looking
 * at the tree is limited to targeted searches by view id. No standing polling: the only timers are the
 * engine's own deadline, the short waits before clicking the search field and, at a launch only (the
 * first main-window event after a long silence), a look at the selected tab every 100 ms until
 * Messages shows or eight seconds have passed.
 */
internal class EngineHost(
    private val service: AccessibilityService,
    private val engine: Engine = Engine(),
    /** Told, by a short code and never with anything Instagram shows, why a click found no target. */
    private val diagnostics: ((String) -> Unit)? = null,
) {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { onTick() }
    private val probe = Runnable { onProbe() }
    private var probeScheduled = false
    private var lastEventAt: Long? = null
    private var focusTriesLeft = 0
    private val focus = Runnable { onFocusSearch() }

    /** The service delivers every event of its three subscribed types here. */
    fun onEvent(event: AccessibilityEvent) {
        if (!RulesStore.enabled.value) return
        val now = SystemClock.uptimeMillis()
        val quiet = lastEventAt?.let { now - it >= QUIET_MS } ?: true
        lastEventAt = now
        val rules = RulesStore.current
        if (engine.rules !== rules) engine.rules = rules
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SELECTED ->
                perform(engine.onTabSelected(sourceViewId(event), event.eventTime, now))

            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                // Thread scrolling floods clicks from the message list; they are never of interest.
                if (!engine.wantsClickSource(now) || isRecyclerView(event)) return
                perform(engine.onClicked(sourceViewId(event), now))
            }

            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                // Lists scroll all the time and only view pagers matter: they are told apart by
                // class, which costs no call to Instagram.
                if (!isViewPager(event)) return
                val source = event.source ?: return
                try {
                    perform(
                        engine.onPagerScrolled(
                            viewId = source.viewIdResourceName,
                            fromIndex = event.fromIndex,
                            toIndex = event.toIndex,
                            itemCount = event.itemCount,
                            visible = source.isVisibleToUser,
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

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                if (event.className?.toString() == MAIN_ACTIVITY) {
                    onMainWindow(now, quiet)
                } else {
                    perform(engine.onOtherWindowShown(now, quiet))
                    scheduleProbe()
                }
        }
        reportLaunch()
        schedule()
    }

    /** Cancels what is pending; the service is going away. */
    fun stop() {
        handler.removeCallbacksAndMessages(null)
        probeScheduled = false
    }

    private fun onMainWindow(now: Long, quiet: Boolean) {
        val selected = selectedTab()
        perform(engine.onMainWindowShown(selected, now, quiet))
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
        val selected = if (engine.isProbing(now)) selectedTab() else null
        perform(engine.onProbe(selected, now))
        reportLaunch()
        schedule()
        scheduleProbe()
    }

    /** Development edition: says on screen that a launch was seen and how it ended (codes only). */
    private fun reportLaunch() {
        val report = diagnostics ?: return
        if (engine.takeLaunchStarted()) report("ouverture détectée")
        val result = engine.takeLaunchResult() ?: return
        report(
            when (result.outcome) {
                LaunchOutcome.MESSAGES -> "Messages après ${result.ms} ms"
                LaunchOutcome.TIMEOUT -> "ouverture : Messages non atteint"
                LaunchOutcome.USER -> "ouverture : onglet choisi"
            },
        )
    }

    private fun onTick() {
        perform(engine.onTick(SystemClock.uptimeMillis()))
        schedule()
    }

    private fun schedule() {
        handler.removeCallbacks(tick)
        val due = engine.deadline ?: return
        handler.postDelayed(tick, (due - SystemClock.uptimeMillis()).coerceAtLeast(0))
    }

    private fun perform(move: Move) {
        try {
            when (move) {
                Move.None -> Unit
                is Move.ClickTab -> clickTab(move.tab)
                Move.FocusSearch -> startFocusSearch()
                Move.Back -> service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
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
            Toast.makeText(service, R.string.engine_paused_notice, Toast.LENGTH_LONG).show()
        }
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
            val node = findVisible(root, SEARCH_FIELD_ID) ?: return FocusOutcome.ABSENT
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

    private fun clickTab(tab: Tab) {
        val root = instagramRoot() ?: return
        try {
            val node = findVisible(root, tab.viewId) ?: return
            try {
                if (node.isClickable) node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } finally {
                recycle(node)
            }
        } finally {
            recycle(root)
        }
    }

    /** The tab whose bar item is selected, or null when the tab bar is not on screen yet. */
    private fun selectedTab(): Tab? {
        val root = instagramRoot() ?: return null
        try {
            // One look tells whether the bar is there at all, which saves four more while it is not.
            if (!hasNode(root, Tab.HOME.viewId)) return null
            for (tab in Tab.entries) {
                val nodes = root.findAccessibilityNodeInfosByViewId("$PACKAGE:id/${tab.viewId}")
                if (nodes.isNullOrEmpty()) continue
                var selected = false
                for (node in nodes) {
                    if (node.isSelected) selected = true
                    recycle(node)
                }
                if (selected) return tab
            }
            return null
        } finally {
            recycle(root)
        }
    }

    private fun hasNode(root: AccessibilityNodeInfo, id: String): Boolean {
        val nodes = root.findAccessibilityNodeInfosByViewId("$PACKAGE:id/$id")
        if (nodes.isNullOrEmpty()) return false
        for (node in nodes) recycle(node)
        return true
    }

    private fun findVisible(root: AccessibilityNodeInfo, id: String): AccessibilityNodeInfo? {
        val nodes = root.findAccessibilityNodeInfosByViewId("$PACKAGE:id/$id")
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
         * click or a scroll: a main-window event after this long a silence is Instagram being opened.
         */
        const val QUIET_MS = 15_000L

        /** Views up the tree that may carry the click when the field itself is not clickable. */
        const val MAX_CLICK_ANCESTORS = 3

        /** The search field of the Search tab, a button until clicked (A23, Instagram 457). */
        const val SEARCH_FIELD_ID = "action_bar_search_edit_text"

        /** Waits before clicking the search field, then between the tries: about three seconds at most. */
        val FOCUS_DELAYS_MS = longArrayOf(250L, 400L, 600L, 900L, 1_300L)
    }
}
