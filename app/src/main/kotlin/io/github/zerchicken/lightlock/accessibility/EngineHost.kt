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
import io.github.zerchicken.lightlock.engine.Move
import io.github.zerchicken.lightlock.engine.Tab

/**
 * The four kinds of event the engine needs, and nothing else. The normal edition declares them in
 * its service configuration; the development edition subscribes to them at run time while it blocks.
 */
internal const val ENGINE_EVENT_TYPES: Int =
    AccessibilityEvent.TYPE_VIEW_SELECTED or
        AccessibilityEvent.TYPE_VIEW_CLICKED or
        AccessibilityEvent.TYPE_VIEW_SCROLLED or
        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

/**
 * Connects the [Engine] to an accessibility service: feeds it the four kinds of event it needs and
 * carries out its moves. Everything runs on the main thread.
 *
 * It never reads displayed text: sources are told apart by view id and window by class name. Looking
 * at the tree is limited to targeted searches by view id, made only when Instagram's main window
 * comes to the front. No polling: the only timers are the engine's own deadline and, at most twice
 * after a window event that found no tab bar yet, a short retry, and the short wait before clicking
 * the search field.
 */
internal class EngineHost(
    private val service: AccessibilityService,
    private val engine: Engine = Engine(),
) {
    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { onTick() }
    private var retriesLeft = 0
    private val retry = Runnable { onRetry() }
    private var focusTriesLeft = 0
    private val focus = Runnable { onFocusSearch() }

    /** The service delivers every event of its three subscribed types here. */
    fun onEvent(event: AccessibilityEvent) {
        val now = SystemClock.uptimeMillis()
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SELECTED ->
                perform(engine.onTabSelected(sourceViewId(event), event.eventTime, now))

            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                // Thread scrolling floods clicks from the message list; they are never of interest.
                if (!engine.wantsClickSource() || isRecyclerView(event)) return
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

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                if (event.className?.toString() == MAIN_ACTIVITY) {
                    onMainWindow(now)
                } else {
                    perform(engine.onOtherWindowShown(now))
                }
        }
        schedule()
    }

    /** Cancels what is pending; the service is going away. */
    fun stop() {
        handler.removeCallbacksAndMessages(null)
    }

    private fun onMainWindow(now: Long) {
        handler.removeCallbacks(retry)
        val selected = selectedTab()
        perform(engine.onMainWindowShown(selected, now))
        retriesLeft = if (selected == null) RETRY_DELAYS_MS.size else 0
        scheduleRetry()
    }

    private fun scheduleRetry() {
        if (retriesLeft <= 0) return
        val delay = RETRY_DELAYS_MS[RETRY_DELAYS_MS.size - retriesLeft]
        handler.postDelayed(retry, delay)
    }

    private fun onRetry() {
        retriesLeft--
        val selected = selectedTab()
        if (selected != null) {
            retriesLeft = 0
            perform(engine.onMainWindowShown(selected, SystemClock.uptimeMillis()))
            schedule()
        } else {
            scheduleRetry()
        }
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
        // The user may have left the Search tab in the meantime.
        if (engine.currentTab != Tab.SEARCH) {
            focusTriesLeft = 0
            return
        }
        try {
            if (clickSearchField()) focusTriesLeft = 0 else scheduleFocus()
        } catch (ignored: RuntimeException) {
            focusTriesLeft = 0
        }
    }

    /** True when the field is now active (clicked, or already focused); false to try again later. */
    private fun clickSearchField(): Boolean {
        val root = instagramRoot() ?: return false
        try {
            val node = findVisible(root, SEARCH_FIELD_ID) ?: return false
            try {
                if (node.isFocused) return true
                return node.isClickable && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } finally {
                recycle(node)
            }
        } finally {
            recycle(root)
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

    private companion object {
        const val PACKAGE = "com.instagram.android"
        const val MAIN_ACTIVITY = "com.instagram.mainactivity.InstagramMainActivity"

        /** Waits before looking again for the tab bar after a launch that showed none. */
        val RETRY_DELAYS_MS = longArrayOf(500L, 1_000L)

        /** The search field of the Search tab, a button until clicked (A23, Instagram 457). */
        const val SEARCH_FIELD_ID = "action_bar_search_edit_text"

        /** Waits before clicking the search field, then before the one retry. */
        val FOCUS_DELAYS_MS = longArrayOf(350L, 700L)
    }
}
