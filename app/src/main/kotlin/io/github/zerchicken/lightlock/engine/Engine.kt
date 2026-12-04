package io.github.zerchicken.lightlock.engine

/** What the engine asks the host to do after an event. The host performs it; the engine never touches Instagram. */
sealed interface Move {
    data object None : Move

    /** Click this tab in Instagram's tab bar. */
    data class ClickTab(val tab: Tab) : Move

    /**
     * Click the search field of the Search tab, which replaces the Explorer grid with the search
     * screen. The host may delay the click: the field is not always there the instant the tab is.
     */
    data object FocusSearch : Move

    /** Press the system Back button once (closes the viewer that just opened). */
    data object Back : Move

    /**
     * Leave Instagram for the phone's home screen. The host first selects the allowed tab again, so
     * that the next opening of Instagram does not start on the Home tab.
     */
    data object Leave : Move
}

/**
 * The blocking rules that need no knowledge of how Instagram opens a reel (docs/DESIGN.md):
 *
 * - **Tabs.** Messages, Search and Profile are allowed. Home and Reels send the user to Messages,
 *   whether they tapped the tab or swiped to it (NAV-04, NAV-06, NAV-07).
 * - **Back from the Messages root (D1).** Instagram answers it by showing Home, with no click on the
 *   tab. A Home selection that follows Messages and is not followed by a click within [backWaitMs]
 *   is that Back press, so the engine asks to leave Instagram.
 * - **Launch and resume.** When the main window is shown, the host reports the selected tab and Home
 *   or Reels is redirected, never answered with Back (DEM-01, DEM-02).
 * - **Search.** Whenever the Search tab comes up or is tapped again, its field is clicked so that the Explorer grid, a
 *   feed of recommended videos, is replaced by the search screen (REC-01, NAV-09). Taps on the grid,
 *   once Back has brought it back, are handled by the Explorer rule below.
 * - **Explorer.** Whatever opens within [viewerWindowMs] of a tap on a cell of the Explorer grid in
 *   the Search tab is closed with Back (REE-15), whether it is another window (the long-video viewer)
 *   or the reel viewer, which opens inside the main window.
 * - **One reel (D4, D5).** A reel opened from a message, a profile or a link is watched once: the
 *   first page change of the viewer's pager closes the viewer with Back (REE-03, REE-07). Every
 *   permitted reel falls under this rule, whatever opened it.
 * - **Circuit breaker.** Three actions in two seconds stop the engine for a minute (ROB-02); the
 *   host tells the user once, through [takePauseNotice].
 *
 * Time is passed in explicitly, in milliseconds. `now` is the time the event reached the engine, on
 * a clock that never goes back; `eventTime` is the event's own time, which pairs the two events of
 * one tab selection even when the system delivers them half a second apart. The class holds no
 * clock and no timer: when [deadline] is not null the host calls [onTick] at that time.
 */
class Engine(
    private val breaker: CircuitBreaker = CircuitBreaker(),
    private val target: Tab = Tab.MESSAGES,
    private val duplicateWindowMs: Long = 300,
    private val backWaitMs: Long = 250,
    private val launchWindowMs: Long = 1_500,
    private val viewerWindowMs: Long = 2_000,
    private val redirectCooldownMs: Long = 400,
    private val viewerGuardMs: Long = 3_000,
    private val focusCooldownMs: Long = 1_500,
) {
    /** The tab last seen selected, or null when unknown. */
    var currentTab: Tab? = null
        private set

    /** When [onTick] must be called, or null when nothing is waiting. */
    var deadline: Long? = null
        private set

    private var lastSelectedTab: Tab? = null
    private var lastSelectedEventTime = 0L
    private var lastMainShownAt: Long? = null
    private var lastExplorerClickAt: Long? = null
    private var lastRedirectAt: Long? = null
    private var lastRedirectFrom: Tab? = null
    private var viewerGuardUntil: Long? = null
    private var lastFocusAt: Long? = null
    private var pauseNoticePending = false

    init {
        require(target.allowed) { "the redirect target must be an allowed tab" }
    }

    /** True while the breaker has stopped the engine. */
    fun isPaused(now: Long): Boolean = breaker.isPaused(now)

    /** True once after the breaker stopped the engine, so the host can say why nothing happens. */
    fun takePauseNotice(): Boolean {
        val pending = pauseNoticePending
        pauseNoticePending = false
        return pending
    }

    /** Whether the host should look up the source of a click: only two situations need it. */
    fun wantsClickSource(): Boolean = deadline != null || currentTab == Tab.SEARCH

    /** A `TYPE_VIEW_SELECTED` event whose source has this view id. */
    fun onTabSelected(viewId: String?, eventTime: Long, now: Long): Move {
        val tab = Tab.fromViewId(viewId) ?: return Move.None
        if (tab == lastSelectedTab && eventTime - lastSelectedEventTime <= duplicateWindowMs) return Move.None
        val previous = currentTab
        lastSelectedTab = tab
        lastSelectedEventTime = eventTime
        currentTab = tab
        if (tab.allowed) {
            deadline = null
            return if (tab == Tab.SEARCH) focusSearch(now) else Move.None
        }
        if (tab == Tab.HOME && previous == Tab.MESSAGES) {
            deadline = now + backWaitMs
            return Move.None
        }
        return redirect(tab, now)
    }

    /** A `TYPE_VIEW_CLICKED` event whose source has this view id; call it only if [wantsClickSource]. */
    fun onClicked(viewId: String?, now: Long): Move {
        val tab = Tab.fromViewId(viewId)
        if (tab == Tab.HOME && deadline != null) {
            deadline = null
            return redirect(Tab.HOME, now)
        }
        // Tapping the Search tab again changes no selection, but it can bring the grid back (REC-07).
        if (tab == Tab.SEARCH && currentTab == Tab.SEARCH) return focusSearch(now)
        if (tab == null && currentTab == Tab.SEARCH && ViewIds.bare(viewId) in EXPLORER_CELL_IDS) {
            lastExplorerClickAt = now
        }
        return Move.None
    }

    /**
     * Instagram's main window came to the front (launch, resume, return from a conversation).
     * [selected] is the selected tab found by the host, or null if it could not tell.
     */
    fun onMainWindowShown(selected: Tab?, now: Long): Move {
        lastMainShownAt = now
        currentTab = selected
        deadline = null
        if (selected == null) return Move.None
        if (selected == Tab.SEARCH) return focusSearch(now)
        if (selected.allowed) return Move.None
        return redirect(selected, now)
    }

    /**
     * A `TYPE_VIEW_SCROLLED` event from a view pager. Only the reel viewer's pager counts; the host
     * may pass any pager. [fromIndex], [toIndex] and [itemCount] are the event's own values, -1 when
     * the event has none; [visible] is whether the source is visible to the user.
     *
     * A pager that reports no item count was just built: a viewer opened. Later events carry the
     * count, and one on a page after the first means the user went on to another reel.
     */
    fun onPagerScrolled(
        viewId: String?,
        fromIndex: Int,
        toIndex: Int,
        itemCount: Int,
        visible: Boolean,
        now: Long,
    ): Move {
        if (ViewIds.bare(viewId) != VIEWER_PAGER_ID || !visible) return Move.None
        // On Home or Reels the tab rule is already at work; the pager there is the Reels tab itself.
        if (currentTab == Tab.REELS || currentTab == Tab.HOME) return Move.None
        val opened = itemCount < 2
        val guard = viewerGuardUntil
        if (opened) {
            viewerGuardUntil = null
        } else if (guard != null && now < guard) {
            return Move.None
        }
        if (maxOf(fromIndex, toIndex) >= 1) return closeViewer(now)
        if (!opened) return Move.None
        val clicked = lastExplorerClickAt ?: return Move.None
        if (now - clicked > viewerWindowMs) return Move.None
        return closeViewer(now)
    }

    /** Another window of Instagram came to the front (a conversation, a viewer, a dialog). */
    fun onOtherWindowShown(now: Long): Move {
        val clicked = lastExplorerClickAt ?: return Move.None
        if (now - clicked > viewerWindowMs) return Move.None
        lastExplorerClickAt = null
        return if (act(now)) Move.Back else Move.None
    }

    /** The host calls this at [deadline]. */
    fun onTick(now: Long): Move {
        val due = deadline ?: return Move.None
        if (now < due) return Move.None
        deadline = null
        if (currentTab != Tab.HOME) return Move.None
        val shown = lastMainShownAt
        if (shown != null && now - shown <= launchWindowMs) return redirect(Tab.HOME, now)
        if (!act(now)) return Move.None
        currentTab = null
        return Move.Leave
    }

    /** Back closes the viewer; its stray late events are ignored until a viewer opens again. */
    private fun closeViewer(now: Long): Move {
        if (!act(now)) return Move.None
        lastExplorerClickAt = null
        viewerGuardUntil = now + viewerGuardMs
        return Move.Back
    }

    private fun redirect(from: Tab, now: Long): Move {
        val at = lastRedirectAt
        if (at != null && lastRedirectFrom == from && now - at < redirectCooldownMs) return Move.None
        if (!act(now)) return Move.None
        lastRedirectAt = now
        lastRedirectFrom = from
        return Move.ClickTab(target)
    }

    /**
     * Focusing the search field changes no tab, so it does not feed the breaker; the cooldown stops
     * a launch that reports the Search tab twice from clicking twice.
     */
    private fun focusSearch(now: Long): Move {
        if (breaker.isPaused(now)) return Move.None
        val at = lastFocusAt
        if (at != null && now - at < focusCooldownMs) return Move.None
        lastFocusAt = now
        return Move.FocusSearch
    }

    /** Asks the breaker for leave to act, and remembers that the user is owed a word if it trips. */
    private fun act(now: Long): Boolean {
        if (!breaker.tryAct(now)) return false
        if (breaker.isPaused(now)) pauseNoticePending = true
        return true
    }

    private companion object {
        /** Cells of the Explorer grid (Search tab at rest), as seen in the A23 snapshots. */
        val EXPLORER_CELL_IDS = setOf("layout_container", "grid_card_layout_container", "image_preview", "image_button")

        /** The page container of the reel viewer, and of the Reels tab, which is the same screen. */
        const val VIEWER_PAGER_ID = "clips_viewer_view_pager"
    }
}
