package io.github.zerchicken.lightlock.engine

/**
 * Everything the engine and its host know about Instagram's screens and about timing, as data: the view ids
 * (they change when Instagram does), the durations and thresholds, and the default position of each rule.
 * What a rule *does* stays in code. The built-in copy is `assets/config.json`; a newer one may be downloaded
 * (see docs/UPDATES.md). Every value is bounded when it is read (`config/ConfigParser`), so a bad file can
 * only make LightLock a little less good, never stall it.
 *
 * The values here are the defaults: what the engine's tests run on, and what is used if the built-in copy
 * cannot be read.
 */
data class EngineConfig(
    /** Grows with each published configuration; a download is taken only if it is newer than what is in force. */
    val version: Int = 1,
    /** The oldest app version (`MAJOR.MINOR`) that understands this configuration. */
    val minApp: String = "0.0",
    val views: ViewConfig = ViewConfig.DEFAULT,
    val timings: Timings = Timings.DEFAULT,
    val host: HostConfig = HostConfig.DEFAULT,
    val ruleDefaults: Map<Rule, Boolean> = Rule.entries.associateWith { it.builtInDefault },
    /** True for a configuration that came from GitHub; it is given up if the breaker keeps tripping (see ConfigGuard). */
    val fromDownload: Boolean = false,
)

/** View ids of Instagram, without the package prefix, told apart by id and never by text. */
data class ViewConfig(
    val tabs: Map<Tab, String>,
    val searchField: String,
    val viewerPager: String,
    val tabPager: String,
    val explorerCells: Set<String>,
    /**
     * Views of the « Vous êtes à jour » unit of the Home feed: the container, seen in the snapshots of ENG-ACC-01
     * on the A23 (Instagram 457), then a spare (the title, never seen). The unit stays in the tree, off screen,
     * while another tab is shown, which is why the host counts only a visible one.
     */
    val feedMarkers: List<String>,
) {
    /** Full resource names, built once: a look at the tab bar asks for several. */
    val tabResources: List<String> = Tab.entries.map { ViewIds.PACKAGE_PREFIX + tabs.getValue(it) }
    val feedEndResources: List<String> = feedMarkers.map { ViewIds.PACKAGE_PREFIX + it }
    val searchFieldResource: String = ViewIds.PACKAGE_PREFIX + searchField

    companion object {
        val DEFAULT = ViewConfig(
            tabs = mapOf(
                Tab.HOME to "feed_tab",
                Tab.REELS to "clips_tab",
                Tab.MESSAGES to "direct_tab",
                Tab.SEARCH to "search_tab",
                Tab.PROFILE to "profile_tab",
            ),
            searchField = "action_bar_search_edit_text",
            viewerPager = "clips_viewer_view_pager",
            tabPager = "swipeable_tab_view_pager",
            explorerCells = setOf("layout_container", "grid_card_layout_container", "image_preview", "image_button"),
            feedMarkers = listOf("end_of_feed_demarcator_container", "end_of_feed_demarcator_title"),
        )
    }
}

/** The engine's durations (milliseconds) and the circuit breaker's limits; see [Engine] for what each one does. */
data class Timings(
    val duplicateWindowMs: Long = 300,
    val backWaitMs: Long = 250,
    val launchWindowMs: Long = 1_500,
    val viewerWindowMs: Long = 2_000,
    val redirectCooldownMs: Long = 400,
    val viewerGuardMs: Long = 3_000,
    val focusCooldownMs: Long = 1_500,
    val userInputWindowMs: Long = 800,
    val launchProbeMs: Long = 8_000,
    val launchGraceMs: Long = 4_000,
    val barWatchMs: Long = 2_000,
    val reelsReloadMs: Long = 2_500,
    val verifyMs: Long = 2_500,
    val feedCheckMs: Long = 300,
    val feedRefreshCooldownMs: Long = 2_000,
    val markerMemoryMs: Long = 30 * 60_000,
    val settleMs: Long = 800,
    val unknownFeedCheckMs: Long = 1_000,
    val unselectedBarMs: Long = 500,
    val maxBlindClicks: Int = 5,
    val breakerMaxActions: Int = 4,
    val breakerWindowMs: Long = 3_000,
    val breakerPauseMs: Long = 15_000,
) {
    companion object {
        val DEFAULT = Timings()
    }
}

/** What the host (the Android side of the engine) uses. */
data class HostConfig(
    /** The marker may rise to this fraction of the screen height from the top, and no higher. */
    val feedLimitFraction: Double = 0.5,
    /** Time between the two taps of a refresh: long enough for the feed to have reached its top. */
    val refreshGapMs: Long = 900,
    /** A window event after this long a silence is Instagram being opened (or brought back). */
    val quietMs: Long = 5_000,
    /** Views up the tree that may carry the click when the field itself is not clickable. */
    val maxClickAncestors: Int = 3,
    /** Waits before clicking the search field, then between the tries. */
    val focusDelaysMs: List<Long> = listOf(250L, 400L, 600L, 900L, 1_300L),
) {
    companion object {
        val DEFAULT = HostConfig()
    }
}

/** The configuration in force. The engine host reads it at each event; an update swaps it as a whole. */
object Config {
    @Volatile
    var current: EngineConfig = EngineConfig()
        private set

    fun use(config: EngineConfig) {
        current = config
    }
}
