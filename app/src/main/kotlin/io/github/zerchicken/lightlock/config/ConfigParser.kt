package io.github.zerchicken.lightlock.config

import io.github.zerchicken.lightlock.engine.EngineConfig
import io.github.zerchicken.lightlock.engine.HostConfig
import io.github.zerchicken.lightlock.engine.Rule
import io.github.zerchicken.lightlock.engine.Tab
import io.github.zerchicken.lightlock.engine.Timings
import io.github.zerchicken.lightlock.engine.ViewConfig
import io.github.zerchicken.lightlock.update.core.Versions

/**
 * Turns the text of a configuration file into an [EngineConfig], or refuses it. Strict on purpose, because
 * the file may come from the network: every number has a range, every view id has a shape, a value of the
 * wrong type is a refusal rather than a default, and a file cannot ask for less safety than the engine
 * itself needs (the circuit breaker has floors, nothing can poll faster than every 100 ms). Keys the code
 * does not know are ignored, so a newer file stays readable; keys that are absent keep their built-in
 * value.
 *
 * What a configuration can express is only numbers, flags and view ids: it cannot read displayed text,
 * reach the network or add behaviour.
 */
object ConfigParser {
    const val MAX_BYTES = 64 * 1024

    sealed interface Result {
        data class Ok(val config: EngineConfig) : Result

        /** The file is not acceptable; [reason] is a short code for the diagnostics. */
        data class Rejected(val reason: String) : Result

        /** The file is fine but wants a newer app (`minApp`): that calls for a new APK, not a data update. */
        data class NeedsNewerApp(val minApp: String) : Result
    }

    private class Bad(val why: String) : Exception(why)

    private val ID = Regex("[A-Za-z][A-Za-z0-9_]{0,63}")

    /** Allowed range of each duration or count, in the order of [Timings]. */
    private val RANGES: Map<String, LongRange> = mapOf(
        "duplicateWindowMs" to 50L..2_000L,
        "backWaitMs" to 50L..2_000L,
        "launchWindowMs" to 200L..10_000L,
        "viewerWindowMs" to 200L..10_000L,
        "redirectCooldownMs" to 50L..5_000L,
        "viewerGuardMs" to 200L..15_000L,
        "focusCooldownMs" to 200L..10_000L,
        "userInputWindowMs" to 100L..5_000L,
        "launchProbeMs" to 1_000L..20_000L,
        "launchGraceMs" to 500L..20_000L,
        "barWatchMs" to 200L..10_000L,
        "reelsReloadMs" to 500L..10_000L,
        "verifyMs" to 500L..10_000L,
        "feedCheckMs" to 100L..5_000L,
        "feedRefreshCooldownMs" to 200L..10_000L,
        "markerMemoryMs" to 60_000L..3_600_000L,
        "settleMs" to 100L..3_000L,
        "unknownFeedCheckMs" to 300L..10_000L,
        "unselectedBarMs" to 100L..5_000L,
        "maxBlindClicks" to 0L..10L,
        // The breaker keeps floors: a file cannot switch it off.
        "breakerMaxActions" to 2L..10L,
        "breakerWindowMs" to 1_000L..10_000L,
        "breakerPauseMs" to 5_000L..120_000L,
    )

    /** Every duration and count a configuration sets, by name. */
    val TIMING_KEYS: Set<String> get() = RANGES.keys

    /** Every value of the `host` section. */
    val HOST_KEYS = setOf("feedLimitFraction", "refreshGapMs", "quietMs", "maxClickAncestors", "focusDelaysMs")

    /** Every id of the `views` section other than the tabs. */
    val VIEW_KEYS = setOf("searchField", "viewerPager", "tabPager", "explorerCells", "feedMarkers")

    fun parse(text: String, appVersion: String, fromDownload: Boolean = false): Result {
        if (text.length > MAX_BYTES) return Result.Rejected("too big")
        return try {
            val root = MiniJson.parse(text) as? Map<*, *> ?: throw Bad("not an object")
            val version = root.int("version", 1, 1..1_000_000)
            val minApp = root.string("minApp", "0.0")
            if (Versions.parse(minApp) == null) throw Bad("minApp")
            val current = Versions.compare(appVersion, minApp)
            if (current != null && current < 0) return Result.NeedsNewerApp(minApp)
            Result.Ok(
                EngineConfig(
                    version = version,
                    minApp = minApp,
                    views = views(root.obj("views")),
                    timings = timings(root.obj("timings")),
                    host = host(root.obj("host")),
                    ruleDefaults = ruleDefaults(root.obj("rules")),
                    fromDownload = fromDownload,
                ),
            )
        } catch (e: Bad) {
            Result.Rejected(e.why)
        } catch (e: MiniJson.JsonException) {
            Result.Rejected("json: ${e.message}")
        }
    }

    private fun views(o: Map<*, *>?): ViewConfig {
        val d = ViewConfig.DEFAULT
        if (o == null) return d
        val tabs = o.obj("tabs")?.let { t ->
            val map = LinkedHashMap<Tab, String>()
            for (tab in Tab.entries) map[tab] = t.id(tab.name, d.tabs.getValue(tab))
            if (map.values.toSet().size != map.size) throw Bad("tabs not distinct")
            map
        } ?: d.tabs
        return ViewConfig(
            tabs = tabs,
            searchField = o.id("searchField", d.searchField),
            viewerPager = o.id("viewerPager", d.viewerPager),
            tabPager = o.id("tabPager", d.tabPager),
            explorerCells = o.idList("explorerCells", d.explorerCells.toList(), 1..16).toSet(),
            feedMarkers = o.idList("feedMarkers", d.feedMarkers, 1..4),
        )
    }

    private fun timings(o: Map<*, *>?): Timings {
        val d = Timings.DEFAULT
        if (o == null) return d
        fun l(name: String, default: Long) = o.long(name, default, RANGES.getValue(name))
        fun n(name: String, default: Int) = l(name, default.toLong()).toInt()
        return Timings(
            duplicateWindowMs = l("duplicateWindowMs", d.duplicateWindowMs),
            backWaitMs = l("backWaitMs", d.backWaitMs),
            launchWindowMs = l("launchWindowMs", d.launchWindowMs),
            viewerWindowMs = l("viewerWindowMs", d.viewerWindowMs),
            redirectCooldownMs = l("redirectCooldownMs", d.redirectCooldownMs),
            viewerGuardMs = l("viewerGuardMs", d.viewerGuardMs),
            focusCooldownMs = l("focusCooldownMs", d.focusCooldownMs),
            userInputWindowMs = l("userInputWindowMs", d.userInputWindowMs),
            launchProbeMs = l("launchProbeMs", d.launchProbeMs),
            launchGraceMs = l("launchGraceMs", d.launchGraceMs),
            barWatchMs = l("barWatchMs", d.barWatchMs),
            reelsReloadMs = l("reelsReloadMs", d.reelsReloadMs),
            verifyMs = l("verifyMs", d.verifyMs),
            feedCheckMs = l("feedCheckMs", d.feedCheckMs),
            feedRefreshCooldownMs = l("feedRefreshCooldownMs", d.feedRefreshCooldownMs),
            markerMemoryMs = l("markerMemoryMs", d.markerMemoryMs),
            settleMs = l("settleMs", d.settleMs),
            unknownFeedCheckMs = l("unknownFeedCheckMs", d.unknownFeedCheckMs),
            unselectedBarMs = l("unselectedBarMs", d.unselectedBarMs),
            maxBlindClicks = n("maxBlindClicks", d.maxBlindClicks),
            breakerMaxActions = n("breakerMaxActions", d.breakerMaxActions),
            breakerWindowMs = l("breakerWindowMs", d.breakerWindowMs),
            breakerPauseMs = l("breakerPauseMs", d.breakerPauseMs),
        )
    }

    private fun host(o: Map<*, *>?): HostConfig {
        val d = HostConfig.DEFAULT
        if (o == null) return d
        val delays = o.list("focusDelaysMs")?.let { list ->
            if (list.size !in 1..8) throw Bad("focusDelaysMs size")
            list.map { v ->
                val n = (v as? Long) ?: throw Bad("focusDelaysMs type")
                if (n !in 50L..5_000L) throw Bad("focusDelaysMs range")
                n
            }
        } ?: d.focusDelaysMs
        return HostConfig(
            feedLimitFraction = o.double("feedLimitFraction", d.feedLimitFraction, 0.2..0.8),
            refreshGapMs = o.long("refreshGapMs", d.refreshGapMs, 300L..3_000L),
            quietMs = o.long("quietMs", d.quietMs, 2_000L..30_000L),
            maxClickAncestors = o.int("maxClickAncestors", d.maxClickAncestors, 0..6),
            focusDelaysMs = delays,
        )
    }

    private fun ruleDefaults(o: Map<*, *>?): Map<Rule, Boolean> {
        val result = Rule.entries.associateWithTo(LinkedHashMap()) { it.builtInDefault }
        if (o == null) return result
        for ((key, value) in o) {
            val rule = Rule.entries.firstOrNull { it.name == key } ?: continue
            result[rule] = value as? Boolean ?: throw Bad("rule ${rule.name} type")
        }
        return result
    }

    // --- typed access: absent = default, wrong type or out of range = refusal ---

    private fun Map<*, *>.obj(key: String): Map<*, *>? {
        val v = this[key] ?: return null
        return v as? Map<*, *> ?: throw Bad("$key type")
    }

    private fun Map<*, *>.list(key: String): List<*>? {
        val v = this[key] ?: return null
        return v as? List<*> ?: throw Bad("$key type")
    }

    private fun Map<*, *>.string(key: String, default: String): String {
        val v = this[key] ?: return default
        return v as? String ?: throw Bad("$key type")
    }

    private fun Map<*, *>.long(key: String, default: Long, range: LongRange): Long {
        val v = this[key] ?: return default
        val n = v as? Long ?: throw Bad("$key type")
        if (n !in range) throw Bad("$key range")
        return n
    }

    private fun Map<*, *>.int(key: String, default: Int, range: IntRange): Int =
        long(key, default.toLong(), range.first.toLong()..range.last.toLong()).toInt()

    private fun Map<*, *>.double(key: String, default: Double, range: ClosedFloatingPointRange<Double>): Double {
        val v = this[key] ?: return default
        val n = when (v) {
            is Double -> v
            is Long -> v.toDouble()
            else -> throw Bad("$key type")
        }
        if (n !in range) throw Bad("$key range")
        return n
    }

    private fun Map<*, *>.id(key: String, default: String): String {
        val v = string(key, default)
        if (!ID.matches(v)) throw Bad("$key shape")
        return v
    }

    private fun Map<*, *>.idList(key: String, default: List<String>, size: IntRange): List<String> {
        val list = list(key) ?: return default
        if (list.size !in size) throw Bad("$key size")
        return list.map { v ->
            val s = v as? String ?: throw Bad("$key type")
            if (!ID.matches(s)) throw Bad("$key shape")
            s
        }
    }
}
