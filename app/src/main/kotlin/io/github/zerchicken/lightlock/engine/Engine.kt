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
     * Tap the Home tab while Home is showing, which brings the feed back to its top and reloads it: the
     * way out when the user has scrolled past the « Vous êtes à jour » marker.
     */
    data object RefreshFeed : Move

    /**
     * Leave Instagram for the phone's home screen. The host first selects the allowed tab again, so
     * that the next opening of Instagram does not start on the Home tab.
     */
    data object Leave : Move
}

/** How a launch (Instagram opened, see [Engine.onMainWindowShown]) ended. */
enum class LaunchOutcome {
    /** Messages was selected. */
    MESSAGES,

    /** The time ran out with another tab, or no tab bar, on screen. */
    TIMEOUT,

    /** The user tapped Search or Profile: their choice. */
    USER,
}

/** A finished launch and how long it took, for the development edition's diagnostics. */
data class LaunchResult(val outcome: LaunchOutcome, val ms: Long)

/**
 * The blocking rules that need no knowledge of how Instagram opens a reel (docs/DESIGN.md):
 *
 * - **Tabs.** Messages, Search and Profile are allowed. Home and Reels send the user to Messages,
 *   whether they tapped the tab or swiped to it (NAV-04, NAV-06, NAV-07).
 * - **Back from the Messages root (D1).** Instagram answers it by showing Home, with no click on the
 *   tab. A Home selection that follows Messages and is not followed by a click within [backWaitMs]
 *   is that Back press, so the engine asks to leave Instagram.
 * - **Launch and resume.** A window event that is the first thing Instagram does after a quiet
 *   spell (the host tells: Instagram sends nothing while it is not on screen, and most navigation
 *   within it starts with a click or a scroll) starts a launch: another window first (a cold start
 *   goes through a launcher activity) or the main window, unless the main window follows another
 *   Instagram window. The launch sends the user to Messages whichever tab Instagram opened on, and the
 *   host keeps asking for the selected tab, every [probeIntervalMs], until Messages shows or
 *   [launchProbeMs] have passed (DEM-01, DEM-02). Home or Reels is never answered with Back then. A tab
 *   bar with no tab selected, which Instagram can show for a long time, gets a click on Messages after
 *   [unselectedBarMs].
 * - **Search.** Whenever the Search tab comes up or is tapped again, its field is clicked so that the Explorer grid, a
 *   feed of recommended videos, is replaced by the search screen (REC-01, NAV-09). Taps on the grid,
 *   once Back has brought it back, are handled by the Explorer rule below.
 * - **Explorer.** Whatever opens within [viewerWindowMs] of a tap on a cell of the Explorer grid in
 *   the Search tab is closed with Back (REE-15), whether it is another window (the long-video viewer)
 *   or the reel viewer, which opens inside the main window.
 * - **One reel (D4, D5).** A reel opened from a message, a profile or a link is watched once: the
 *   first page change of the viewer's pager closes the viewer with Back (REE-03, REE-07). Every
 *   permitted reel falls under this rule, whatever opened it.
 * - **Back from the search screen.** Once the search field has had the focus, the focus leaving it is
 *   the second Back (the first only hides the keyboard, silently): the user goes to Messages.
 * - **Reels reload.** Instagram reloads the Reels tab on its own after a redirect away from it; the
 *   viewer events of that reload are ignored for [reelsReloadMs], so that tapping Reels again and
 *   again never closes anything.
 * - **Circuit breaker.** Four actions in three seconds that nobody asked for stop the engine for
 *   fifteen seconds (ROB-02); the host tells the user once, through [takePauseNotice]. A redirect
 *   that follows the user's own tap or swipe does not count and is never held back: a tap shows as a
 *   click on the tab, a swipe as a scroll of the tab pager (the engine itself never does either).
 * - **Switches.** Each rule can be turned off through [rules]; the host updates it as the user
 *   changes the settings.
 *
 * Time is passed in explicitly, in milliseconds. `now` is the time the event reached the engine, on
 * a clock that never goes back; `eventTime` is the event's own time, which pairs the two events of
 * one tab selection even when the system delivers them half a second apart. The class holds no
 * clock and no timer: when [deadline] is not null the host calls [onTick] at that time.
 */
class Engine(
    private val breaker: CircuitBreaker = CircuitBreaker(),
    private val target: Tab = Tab.MESSAGES,
    private val duplicateWindowMs: Long = Timings.DEFAULT.duplicateWindowMs,
    private val backWaitMs: Long = Timings.DEFAULT.backWaitMs,
    private val launchWindowMs: Long = Timings.DEFAULT.launchWindowMs,
    private val viewerWindowMs: Long = Timings.DEFAULT.viewerWindowMs,
    private val redirectCooldownMs: Long = Timings.DEFAULT.redirectCooldownMs,
    private val viewerGuardMs: Long = Timings.DEFAULT.viewerGuardMs,
    private val focusCooldownMs: Long = Timings.DEFAULT.focusCooldownMs,
    private val userInputWindowMs: Long = Timings.DEFAULT.userInputWindowMs,
    private val launchProbeMs: Long = Timings.DEFAULT.launchProbeMs,
    private val launchGraceMs: Long = Timings.DEFAULT.launchGraceMs,
    private val barWatchMs: Long = Timings.DEFAULT.barWatchMs,
    private val reelsReloadMs: Long = Timings.DEFAULT.reelsReloadMs,
    private val verifyMs: Long = Timings.DEFAULT.verifyMs,
    private val feedCheckMs: Long = Timings.DEFAULT.feedCheckMs,
    private val feedRefreshCooldownMs: Long = Timings.DEFAULT.feedRefreshCooldownMs,
    private val markerMemoryMs: Long = Timings.DEFAULT.markerMemoryMs,
    private val settleMs: Long = Timings.DEFAULT.settleMs,
    private val unknownFeedCheckMs: Long = Timings.DEFAULT.unknownFeedCheckMs,
    private val unselectedBarMs: Long = Timings.DEFAULT.unselectedBarMs,
    private val maxBlindClicks: Int = Timings.DEFAULT.maxBlindClicks,
) {
    /** The rules in force; the host replaces it when the user flips a switch. */
    @Volatile
    var rules: BlockingRules = BlockingRules()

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
    private var lastSwipeAt: Long? = null
    private var lastRedirectCounted = false

    /** True once an allowed tab was selected since the last redirect: that redirect did its work and is over. */
    private var redirectSettled = true
    private var pauseNoticePending = false
    private var otherWindowShown = false
    private var launchUntil: Long? = null
    private var launchGraceUntil: Long? = null
    private var launchHoldUntil = 0L
    private var launchStartedAt = 0L
    private var launchStartedPending = false
    private var unselectedSince: Long? = null
    private var blindClicks = 0
    private var launchResult: LaunchResult? = null
    private var barWatchUntil: Long? = null
    private var verifyUntil: Long? = null
    private var settleUntil: Long? = null
    private var settleAgreed = 0
    private var lastFeedCheckAt = Long.MIN_VALUE / 2
    private var lastFeedRefreshAt = Long.MIN_VALUE / 2

    // What the index fields of the Home feed's scroll events say (no call into Instagram): the first and
    // last items showing and the number of items; -1 before the first such event.
    private var feedFirst = -1
    private var feedLast = -1
    private var feedCount = 0

    // The highest index the « Vous êtes à jour » marker can have, learnt when it was seen: it was showing,
    // so it was no later than the last item showing then. -1 when unknown. It tells that the feed has gone
    // past the marker even when the marker is no longer in sight (a fast fling, a feed that scrolled by itself).
    private var markerAtMost = -1
    private var markerSeenAt = Long.MIN_VALUE / 2
    private var searchScreenOpen = false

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

    /**
     * Whether the host should look up the source of a click: only a few situations need it (a Back
     * being told from a tap, the Search tab, a blocked tab showing, a redirect that a tap may confirm).
     */
    fun wantsClickSource(now: Long): Boolean {
        if (deadline != null || currentTab == Tab.SEARCH || launchUntil != null) return true
        val tab = currentTab
        if (tab != null && isBlocked(tab)) return true
        val at = lastRedirectAt
        return at != null && now - at < userInputWindowMs
    }

    /**
     * True while the host should keep asking for the selected tab: a launch that is not on Messages
     * yet, a main window still without tab bar, or a redirect not yet seen to have worked.
     */
    fun isProbing(now: Long): Boolean {
        val launch = launchUntil
        if (launch != null && now < launch) return true
        val verify = verifyUntil
        if (verify != null && now < verify) return true
        val settle = settleUntil
        if (settle != null && now < settle) return true
        val watch = barWatchUntil
        return watch != null && now < watch
    }

    /** How often the host asks for the selected tab while [isProbing]. */
    val probeIntervalMs: Long = 100

    /** True once after a launch started, for the development edition's diagnostics. */
    fun takeLaunchStarted(): Boolean {
        val pending = launchStartedPending
        launchStartedPending = false
        return pending
    }

    /** How the last launch ended, once, for the development edition's diagnostics; null while none ended. */
    fun takeLaunchResult(): LaunchResult? {
        val result = launchResult
        launchResult = null
        return result
    }

    /**
     * The host's answer to one question about the selected tab ([selected] is null while Instagram
     * shows no tab bar yet, or shows one with no tab selected: [barShown] tells which; the host passes
     * null without looking once time is up). During a launch anything but Messages sends the user to
     * Messages, and the probing ends when Messages is selected.
     * After a main window that showed no tab bar, the first tab bar found is treated as the main window
     * showing it: Home and Reels are sent away, Search gets its field clicked.
     */
    fun onProbe(selected: Tab?, now: Long, barShown: Boolean = selected != null): Move {
        val launch = launchUntil
        if (launch != null) {
            if (now >= launch) {
                endLaunch(LaunchOutcome.TIMEOUT, now)
                return Move.None
            }
            return probe(selected, now, barShown)
        }
        val verify = verifyUntil
        if (verify != null) {
            if (now < verify) return verifyStep(selected, now)
            verifyUntil = null
        }
        if (settleUntil != null) {
            val move = settleStep(selected, now)
            if (move != Move.None) return move
        }
        val watch = barWatchUntil ?: return Move.None
        if (now >= watch) {
            barWatchUntil = null
            return Move.None
        }
        if (selected == null) return Move.None
        barWatchUntil = null
        currentTab = selected
        return afterMainWindow(selected, now)
    }

    /**
     * A redirect was made a moment ago: if Instagram still shows a blocked tab, the click did not take
     * (the tab bar was not ready, say) and is made again. The retries ask for nobody's leave, since a
     * redirect only repeats what was already decided, but stop with the window, with the breaker's
     * pause, and while a tap is being told from a Back press.
     */
    private fun verifyStep(selected: Tab?, now: Long): Move {
        if (selected == null) return Move.None
        currentTab = selected
        if (!isBlocked(selected)) {
            verifyUntil = null
            redirectSettled = true
            return Move.None
        }
        if (deadline != null || breaker.isPaused(now)) return Move.None
        return redirect(selected, now, user = true, verify = false)
    }

    /**
     * Instagram's main window came back after another window (a conversation, a viewer) and sends no tab
     * selection for it: the first look at the tab bar may be too early or stale. The tab is read again
     * for [settleMs] and what is found then is what the engine goes by: a tab that differs is treated as
     * the main window showing it (Home and Reels are sent away, Search gets its field clicked). Two looks
     * in a row that agree with what the engine believes end it early.
     */
    private fun settleStep(selected: Tab?, now: Long): Move {
        val until = settleUntil ?: return Move.None
        if (now >= until) {
            settleUntil = null
            return Move.None
        }
        if (selected == null) {
            settleAgreed = 0
            return Move.None
        }
        if (selected == currentTab) {
            if (++settleAgreed >= SETTLE_AGREEMENTS) settleUntil = null
            return Move.None
        }
        settleAgreed = 0
        barWatchUntil = null
        currentTab = selected
        searchScreenOpen = false
        return afterMainWindow(selected, now)
    }

    private fun probe(selected: Tab?, now: Long, barShown: Boolean = selected != null): Move {
        if (selected == null) return if (barShown) probeUnselectedBar(now) else idleProbe()
        unselectedSince = null
        currentTab = selected
        if (selected == target) {
            redirectSettled = true
            endLaunch(LaunchOutcome.MESSAGES, now)
            return Move.None
        }
        if (now < launchHoldUntil) return Move.None
        // Asked for by the rules, not by anybody's finger, but bounded by the launch window: never counted.
        return redirect(selected, now, user = true)
    }

    private fun idleProbe(): Move {
        unselectedSince = null
        return Move.None
    }

    /**
     * Instagram can open on its feed with the tab bar shown and no tab selected, and stay so until the user
     * taps one (A23, ENG-DEM-01, build 31: over 13 s): nothing then says which tab is showing, and no
     * selection event comes. After [unselectedBarMs] of it, during a launch, Messages is clicked all the same,
     * a few times at most.
     */
    private fun probeUnselectedBar(now: Long): Move {
        val since = unselectedSince ?: now.also { unselectedSince = it }
        if (now - since < unselectedBarMs || now < launchHoldUntil || blindClicks >= maxBlindClicks) return Move.None
        blindClicks++
        val move = redirect(Tab.HOME, now, user = true)
        if (move == Move.None) blindClicks--
        return move
    }

    private fun startLaunch(now: Long) {
        unselectedSince = null
        blindClicks = 0
        launchUntil = now + launchProbeMs
        launchGraceUntil = now + launchGraceMs
        launchHoldUntil = 0L
        launchStartedAt = now
        launchStartedPending = true
    }

    private fun endLaunch(outcome: LaunchOutcome, now: Long) {
        if (launchUntil == null) return
        launchUntil = null
        launchResult = LaunchResult(outcome, now - launchStartedAt)
    }

    /** Whether the host should report the focus state of the search field (see [onSearchField]). */
    fun wantsSearchFieldEvents(): Boolean =
        rules.isOn(Rule.SEARCH_BACK) && (currentTab == Tab.SEARCH || currentTab == null)

    /**
     * A selection change in the search field, with whether the field has the focus. The field gets it
     * when the search screen opens; losing it, with the Search tab still shown, means the user left the
     * search screen with Back.
     */
    fun onSearchField(focused: Boolean, now: Long): Move {
        if (!wantsSearchFieldEvents()) return Move.None
        if (focused) {
            searchScreenOpen = true
            return Move.None
        }
        if (!searchScreenOpen) return Move.None
        searchScreenOpen = false
        return redirect(Tab.SEARCH, now, user = true)
    }

    /** A `TYPE_VIEW_SELECTED` event whose source has this view id. */
    fun onTabSelected(viewId: String?, eventTime: Long, now: Long): Move {
        val tab = Tab.fromViewId(viewId) ?: return Move.None
        if (tab == lastSelectedTab && eventTime - lastSelectedEventTime <= duplicateWindowMs) return Move.None
        val previous = currentTab
        lastSelectedTab = tab
        lastSelectedEventTime = eventTime
        currentTab = tab
        // A selection event is the word of Instagram itself: no need to look again.
        settleUntil = null
        // Only the main window has a tab bar: whatever other window was shown has gone.
        otherWindowShown = false
        if (tab != Tab.SEARCH) searchScreenOpen = false
        if (!isBlocked(tab)) redirectSettled = true
        if (tab == target) {
            verifyUntil = null
            endLaunch(LaunchOutcome.MESSAGES, now)
        } else if (tab.allowed && launchUntil != null) {
            // A tab the user may stay on, selected during a launch: wait for the tap that confirms it.
            launchHoldUntil = now + userInputWindowMs
        }
        // Back from the Messages root shows Home with no click (D1), Home consultable or not: wait for a tap's click.
        if (tab == Tab.HOME && previous == Tab.MESSAGES && rules.isOn(Rule.BACK_EXIT)) {
            deadline = now + backWaitMs
            return Move.None
        }
        if (!isBlocked(tab)) {
            deadline = null
            return if (tab == Tab.SEARCH) focusSearch(now) else Move.None
        }
        return redirect(tab, now, user = swipedRecently(now))
    }

    /** A `TYPE_VIEW_CLICKED` event whose source has this view id; call it only if [wantsClickSource]. */
    fun onClicked(viewId: String?, now: Long): Move {
        val tab = Tab.fromViewId(viewId)
        // A tap on a tab the user may stay on, during a launch: they chose it, the launch lets go.
        if (tab == Tab.SEARCH || tab == Tab.PROFILE) endLaunch(LaunchOutcome.USER, now)
        if (tab == Tab.HOME && deadline != null) {
            deadline = null
            return if (isBlocked(Tab.HOME)) redirect(Tab.HOME, now, user = true) else Move.None
        }
        if (tab != null && isBlocked(tab)) return onBlockedTabTapped(tab, now)
        // Tapping the Search tab again changes no selection, but it can bring the grid back (REC-07).
        if (tab == Tab.SEARCH && currentTab == Tab.SEARCH) return focusSearch(now)
        if (tab == null && tapsOnExplorerGrid(viewId, now)) lastExplorerClickAt = now
        return Move.None
    }

    /**
     * Whether a click that is no tab's is a tap on the Explorer grid. A click that arrives late loses its
     * source (A23, ENG-REE-15: the window of the long video opened 60 ms after a click with none), so a
     * click without a view id counts too while the grid is showing, that is, while the search screen
     * is not open; the engine's own click on the search field is not one.
     */
    private fun tapsOnExplorerGrid(viewId: String?, now: Long): Boolean {
        if (currentTab != Tab.SEARCH || !rules.isOn(Rule.EXPLORER)) return false
        if (viewId != null) return ViewIds.bare(viewId) in Config.current.views.explorerCells
        if (searchScreenOpen) return false
        val focused = lastFocusAt
        return focused == null || now - focused >= focusCooldownMs
    }

    /**
     * The user tapped a tab that is blocked. Usually the selection event came first and the redirect
     * is already on its way: it was the user's doing, so it is taken off the breaker's books. If no
     * redirect was made (the breaker was paused), the tap is the proof that the user is there, and
     * the redirect is made now.
     */
    private fun onBlockedTabTapped(tab: Tab, now: Long): Move {
        val at = lastRedirectAt
        if (at != null && lastRedirectFrom == tab && now - at < userInputWindowMs) {
            if (lastRedirectCounted) {
                breaker.forgive()
                lastRedirectCounted = false
            }
            return Move.None
        }
        return if (currentTab == tab) redirect(tab, now, user = true) else Move.None
    }

    /**
     * Instagram's main window came to the front (launch, resume, return from a conversation, or any
     * navigation inside it). [selected] is the selected tab found by the host, or null if it could not
     * tell. [quiet] says that this event is the first one after a long silence: Instagram was just
     * opened or brought back (unless it follows another Instagram window, which was then still showing).
     */
    fun onMainWindowShown(selected: Tab?, now: Long, quiet: Boolean = false, barShown: Boolean = selected != null): Move {
        val launch = quiet && !otherWindowShown
        val back = otherWindowShown && !launch
        otherWindowShown = false
        lastMainShownAt = now
        currentTab = selected
        deadline = null
        searchScreenOpen = false
        barWatchUntil = null
        verifyUntil = null
        settleUntil = if (back) now + settleMs else null
        settleAgreed = 0
        if (launch && rules.isOn(Rule.LAUNCH)) startLaunch(now)
        // A launch under way (this event or an earlier one, such as a launcher activity) is answered first.
        if (launchUntil != null) return probe(selected, now, barShown)
        if (selected == null) {
            barWatchUntil = now + barWatchMs
            return Move.None
        }
        return afterMainWindow(selected, now)
    }

    private fun afterMainWindow(selected: Tab, now: Long): Move {
        if (selected == Tab.SEARCH) return focusSearch(now)
        if (!isBlocked(selected)) return Move.None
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
        val id = ViewIds.bare(viewId)
        val views = Config.current.views
        if (id == views.tabPager) {
            // The pages of the tab bar scroll under the user's finger: a swipe between tabs.
            lastSwipeAt = now
            return Move.None
        }
        if (id != views.viewerPager || !visible) return Move.None
        // The Reels tab is itself a reel pager. Blocked, the tab rule sends the user away as soon as it shows; if
        // the user is on it all the same (the redirect did not take, the breaker was paused, quick taps), going
        // on to another reel sends them to Messages, as for a reel opened from a message. The swipe is the user's
        // doing, so it is neither counted by the breaker nor held back by it. Allowed, the tab is the user's choice.
        if (currentTab == Tab.REELS && isBlocked(Tab.REELS)) {
            return if (maxOf(fromIndex, toIndex) >= 1) redirect(Tab.REELS, now, user = true) else Move.None
        }
        // Right after a redirect away from the Reels tab, the tab reloads its pager by itself: not a viewer.
        // (Not while the user is on the Reels tab again: above, that is the user's swipe.)
        val redirectedAt = lastRedirectAt
        if (redirectedAt != null && lastRedirectFrom == Tab.REELS && now - redirectedAt < reelsReloadMs) {
            return Move.None
        }
        // On Home the pager is the hidden Reels page unless Home is consultable, where a viewer may open.
        if (currentTab == Tab.REELS || (currentTab == Tab.HOME && isBlocked(Tab.HOME))) return Move.None
        val opened = itemCount < 2
        val guard = viewerGuardUntil
        if (opened) {
            viewerGuardUntil = null
        } else if (guard != null && now < guard) {
            return Move.None
        }
        if (maxOf(fromIndex, toIndex) >= 1) return if (rules.isOn(Rule.ONE_REEL)) closeViewer(now) else Move.None
        if (!opened) return Move.None
        val clicked = lastExplorerClickAt ?: return Move.None
        if (now - clicked > viewerWindowMs) return Move.None
        return closeViewer(now)
    }

    /**
     * Another window of Instagram came to the front (a conversation, a viewer, a dialog, the launcher
     * activity of a cold start). [quiet] is as for [onMainWindowShown]: the first event after a silence.
     */
    fun onOtherWindowShown(now: Long, quiet: Boolean = false): Move {
        otherWindowShown = true
        settleUntil = null
        if (quiet && rules.isOn(Rule.LAUNCH)) startLaunch(now)
        if (!rules.isOn(Rule.EXPLORER)) return Move.None
        val clicked = lastExplorerClickAt ?: return Move.None
        if (now - clicked > viewerWindowMs) return Move.None
        lastExplorerClickAt = null
        return if (act(now)) Move.Back else Move.None
    }

    /**
     * Whether the host should look for the end-of-feed marker on this scroll of a list: Home is shown,
     * consultable and limited. Asked at most every [feedCheckMs], since each look is a call into Instagram.
     */
    fun wantsFeedScroll(now: Long): Boolean {
        if (!rules.homeLimited) return false
        return when (currentTab) {
            Tab.HOME -> now - lastFeedCheckAt >= feedCheckMs
            // The tab is not known (a tab bar with none selected, which Instagram can keep for a long time): the
            // marker is the proof that Home is showing, so it is looked for, less often.
            null -> now - lastFeedCheckAt >= unknownFeedCheckMs
            else -> false
        }
    }

    /**
     * The result of the host's look for the « Vous êtes à jour » marker: [markerTop] is its top edge on
     * screen, null if it is not showing, and [limit] the line it must not rise above. Past the line the
     * Home tab is refreshed; the user is not counted against the breaker, since they are the cause.
     * The marker exists on the Home feed only: seen while the tab is unknown, it tells that Home is showing.
     */
    fun onFeedScrolled(markerTop: Int?, limit: Int, now: Long): Move {
        lastFeedCheckAt = now
        if (markerTop == null) return Move.None
        if (currentTab == null) currentTab = Tab.HOME
        // While a refresh is under way the feed travels up and is reloaded: what is seen then says nothing
        // about the list that will be there.
        if (now - lastFeedRefreshAt >= feedRefreshCooldownMs) noteMarkerSeen(now)
        if (markerTop >= limit) return Move.None
        return refreshFeed(now)
    }

    /** Whether the host should pass on the index fields of the Home feed's vertical scrolls: free to read. */
    fun wantsFeedMoves(): Boolean = rules.homeLimited && currentTab == Tab.HOME

    /**
     * A vertical scroll of the Home feed list, by the index fields of its event ([first] and [last] items
     * showing, [count] items): no call into Instagram. Once the marker has been seen, the feed is past it
     * as soon as the first item showing is later than the marker can be, even if the marker is out of sight
     * since: a fling can carry it from below the limit to above the screen between two looks. The Home tab
     * is then refreshed, like when the marker rises above the limit, and the user is not counted against
     * the breaker.
     */
    fun onFeedMoved(first: Int, last: Int, count: Int, now: Long): Move {
        // A list that shrank is another list (the feed was reloaded): what was learnt about it is stale.
        if (count < feedCount) markerAtMost = -1
        feedFirst = first
        feedLast = last
        feedCount = count
        if (markerAtMost < 0) return Move.None
        if (now - markerSeenAt > markerMemoryMs) {
            markerAtMost = -1
            return Move.None
        }
        if (first <= markerAtMost) return Move.None
        return refreshFeed(now)
    }

    /** The highest index the marker can have, learnt when it was seen; -1 when unknown. */
    val markerBound: Int get() = markerAtMost

    /** What the engine knows of the feed, as codes for the journal. */
    fun feedState(): String = "fi=$feedFirst ti=$feedLast ic=$feedCount max=$markerAtMost"

    private fun noteMarkerSeen(now: Long) {
        if (now - markerSeenAt > markerMemoryMs) markerAtMost = -1
        markerSeenAt = now
        if (feedLast >= 0 && (markerAtMost < 0 || feedLast < markerAtMost)) markerAtMost = feedLast
    }

    /** At most one refresh every [feedRefreshCooldownMs]: it needs time to bring the feed up. */
    private fun refreshFeed(now: Long): Move {
        if (now - lastFeedRefreshAt < feedRefreshCooldownMs) return Move.None
        lastFeedRefreshAt = now
        markerAtMost = -1
        return Move.RefreshFeed
    }

    /** The host calls this at [deadline]. */
    fun onTick(now: Long): Move {
        val due = deadline ?: return Move.None
        if (now < due) return Move.None
        deadline = null
        if (currentTab != Tab.HOME) return Move.None
        val shown = lastMainShownAt
        val grace = launchGraceUntil
        // Home with no click: just after Instagram opened it is the opening; later it is Back from Messages.
        val atLaunch = (grace != null && now <= grace) || (shown != null && now - shown <= launchWindowMs)
        if (atLaunch || !rules.isOn(Rule.BACK_EXIT)) {
            return if (isBlocked(Tab.HOME)) redirect(Tab.HOME, now) else Move.None
        }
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

    /**
     * Sends the user to the target tab. A redirect that answers the user's own tap or swipe ([user])
     * is neither counted by the breaker nor held back by it.
     */
    private fun redirect(from: Tab, now: Long, user: Boolean = false, verify: Boolean = true): Move {
        val at = lastRedirectAt
        // The cooldown stops an echo of a redirect still on its way. Once an allowed tab has shown, that redirect
        // is over, and the same tab selected again is a new tap (quick taps on Reels must not slip through).
        if (!redirectSettled && at != null && lastRedirectFrom == from && now - at < redirectCooldownMs) return Move.None
        if (!user && !act(now)) return Move.None
        // The click may not take (tab bar not ready): the host keeps looking for a moment and the engine repeats it.
        if (verify && launchUntil == null) verifyUntil = now + verifyMs
        redirectSettled = false
        lastRedirectAt = now
        lastRedirectFrom = from
        lastRedirectCounted = !user
        return Move.ClickTab(target)
    }

    /** A tab that the rules send away from: Home and Reels, unless their switch is off. */
    private fun isBlocked(tab: Tab): Boolean = when (tab) {
        Tab.HOME -> rules.isOn(Rule.HOME)
        Tab.REELS -> rules.isOn(Rule.REELS)
        else -> false
    }

    private fun swipedRecently(now: Long): Boolean {
        val at = lastSwipeAt ?: return false
        return now - at <= userInputWindowMs
    }

    /**
     * Focusing the search field changes no tab, so it does not feed the breaker; the cooldown stops
     * a launch that reports the Search tab twice from clicking twice.
     */
    private fun focusSearch(now: Long): Move {
        if (!rules.isOn(Rule.SEARCH_FIELD) || breaker.isPaused(now)) return Move.None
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

    companion object {
        /** An engine with the durations and the breaker's limits of [config] (the one in force by default). */
        fun create(config: EngineConfig = Config.current): Engine {
            val t = config.timings
            return Engine(
                breaker = CircuitBreaker(t.breakerMaxActions, t.breakerWindowMs, t.breakerPauseMs),
                duplicateWindowMs = t.duplicateWindowMs,
                backWaitMs = t.backWaitMs,
                launchWindowMs = t.launchWindowMs,
                viewerWindowMs = t.viewerWindowMs,
                redirectCooldownMs = t.redirectCooldownMs,
                viewerGuardMs = t.viewerGuardMs,
                focusCooldownMs = t.focusCooldownMs,
                userInputWindowMs = t.userInputWindowMs,
                launchProbeMs = t.launchProbeMs,
                launchGraceMs = t.launchGraceMs,
                barWatchMs = t.barWatchMs,
                reelsReloadMs = t.reelsReloadMs,
                verifyMs = t.verifyMs,
                feedCheckMs = t.feedCheckMs,
                feedRefreshCooldownMs = t.feedRefreshCooldownMs,
                markerMemoryMs = t.markerMemoryMs,
                settleMs = t.settleMs,
                unknownFeedCheckMs = t.unknownFeedCheckMs,
                unselectedBarMs = t.unselectedBarMs,
                maxBlindClicks = t.maxBlindClicks,
            )
        }

        /** Looks in a row, after another window, that agree with what the engine believes: the tab is settled. */
        const val SETTLE_AGREEMENTS = 2
    }
}
