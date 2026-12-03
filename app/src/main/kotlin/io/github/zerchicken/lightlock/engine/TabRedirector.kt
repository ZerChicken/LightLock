package io.github.zerchicken.lightlock.engine

/** What the engine makes of one tab-selection event. */
sealed interface TabDecision {
    /** The event's source is not a tab (for instance a sub-tab of the search results). */
    data object NotATab : TabDecision

    /** The same tab was reported again right after itself: Instagram sends each selection twice. */
    data object Duplicate : TabDecision

    /** A tab the policy accepts. */
    data class Allowed(val tab: Tab) : TabDecision

    /** A forbidden tab: click [to] instead. */
    data class Redirect(val to: Tab) : TabDecision

    /** A forbidden tab, but the circuit breaker is open: do nothing. */
    data object Paused : TabDecision
}

/**
 * The tab rule: Messages, Search and Profile are allowed, Home and Reels send the user back to
 * Messages. It reads only `TYPE_VIEW_SELECTED` events, whose source is the tab that just became
 * selected, whether the user tapped it or swiped to it (NAV-04, NAV-05, NAV-06, NAV-07). It never
 * touches Instagram itself: the caller performs the click it asks for.
 *
 * Event times are the events' own `eventTime`: the two events of one selection are a few
 * milliseconds apart there, although the system can deliver them half a second apart.
 */
class TabRedirector(
    private val breaker: CircuitBreaker = CircuitBreaker(),
    private val target: Tab = Tab.MESSAGES,
    private val duplicateWindowMs: Long = 300,
) {
    private var lastTab: Tab? = null
    private var lastEventTime = 0L

    init {
        require(target.allowed) { "the redirect target must be an allowed tab" }
    }

    fun onTabSelected(viewId: String?, eventTime: Long): TabDecision {
        val tab = Tab.fromViewId(viewId) ?: return TabDecision.NotATab
        if (tab == lastTab && eventTime - lastEventTime <= duplicateWindowMs) return TabDecision.Duplicate
        lastTab = tab
        lastEventTime = eventTime
        if (tab.allowed) return TabDecision.Allowed(tab)
        return if (breaker.tryAct(eventTime)) TabDecision.Redirect(target) else TabDecision.Paused
    }
}
