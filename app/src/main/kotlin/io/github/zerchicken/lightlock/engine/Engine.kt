package io.github.zerchicken.lightlock.engine

/** What the engine asks the host to do after an event. The host performs it; the engine never touches Instagram. */
sealed interface Move {
    data object None : Move

    /** Click this tab in Instagram's tab bar. */
    data class ClickTab(val tab: Tab) : Move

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
 * - **Explorer.** Whatever opens within [viewerWindowMs] of a tap on a cell of the Explorer grid in
 *   the Search tab is closed with Back (REE-15).
 * - **Circuit breaker.** Three actions in two seconds stop the engine for a minute (ROB-02).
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

    init {
        require(target.allowed) { "the redirect target must be an allowed tab" }
    }

    /** True while the breaker has stopped the engine. */
    fun isPaused(now: Long): Boolean = breaker.isPaused(now)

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
            return Move.None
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
        if (selected == null || selected.allowed) return Move.None
        return redirect(selected, now)
    }

    /** Another window of Instagram came to the front (a conversation, a viewer, a dialog). */
    fun onOtherWindowShown(now: Long): Move {
        val clicked = lastExplorerClickAt ?: return Move.None
        if (now - clicked > viewerWindowMs) return Move.None
        lastExplorerClickAt = null
        return if (breaker.tryAct(now)) Move.Back else Move.None
    }

    /** The host calls this at [deadline]. */
    fun onTick(now: Long): Move {
        val due = deadline ?: return Move.None
        if (now < due) return Move.None
        deadline = null
        if (currentTab != Tab.HOME) return Move.None
        val shown = lastMainShownAt
        if (shown != null && now - shown <= launchWindowMs) return redirect(Tab.HOME, now)
        if (!breaker.tryAct(now)) return Move.None
        currentTab = null
        return Move.Leave
    }

    private fun redirect(from: Tab, now: Long): Move {
        val at = lastRedirectAt
        if (at != null && lastRedirectFrom == from && now - at < redirectCooldownMs) return Move.None
        if (!breaker.tryAct(now)) return Move.None
        lastRedirectAt = now
        lastRedirectFrom = from
        return Move.ClickTab(target)
    }

    private companion object {
        /** Cells of the Explorer grid (Search tab at rest), as seen in the A23 snapshots. */
        val EXPLORER_CELL_IDS = setOf("layout_container", "grid_card_layout_container", "image_preview", "image_button")
    }
}
