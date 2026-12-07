package io.github.zerchicken.lightlock.engine

/**
 * The groups the rules are shown in, each under one app. A group has a three-position switch of its own,
 * see [GroupMode].
 */
enum class Group(val app: App) {
    MESSAGES(App.INSTAGRAM),
    HOME(App.INSTAGRAM),
    REELS(App.INSTAGRAM),
    SEARCH(App.INSTAGRAM),
    SHORTS(App.YOUTUBE),
}

/**
 * What a group's own switch says about its rules. [CUSTOM] (the neutral position) leaves each rule to
 * its own switch; [ON] and [OFF] override them all without touching their switches, so that going back
 * to [CUSTOM] finds every switch as the user left it.
 */
enum class GroupMode { OFF, CUSTOM, ON }

/**
 * The rules the user can switch one by one. "On" always means that LightLock acts: a rule that
 * blocks, redirects or limits. A rule is on until the user says otherwise, except those that say
 * [defaultOn] = false.
 */
enum class Rule(val group: Group, val defaultOn: Boolean = true) {
    /**
     * The Home tab sends the user to Messages. Off (the default), Home can be consulted, within the
     * limit of [HOME_LIMIT].
     */
    HOME(Group.HOME, defaultOn = false),

    /**
     * With Home consultable, the feed stops at « Vous êtes à jour »: scrolling on past it is undone.
     * Only meaningful while [HOME] is off. On by default.
     */
    HOME_LIMIT(Group.HOME),

    /**
     * With Home consultable, the feed goes back to its top as soon as something no account you follow put
     * there shows in it: a suggested post (its header carries a « Suivre » button) or a strip of Reels.
     * Only meaningful while [HOME] is off. Off by default until the test on the A23 has confirmed it
     * (D13): a signal that also showed on a post you do follow would send the feed back to its top again
     * and again.
     */
    HOME_SUGGESTIONS(Group.HOME, defaultOn = false),

    /** Same, for sponsored posts: the feed goes back to its top as soon as an ad shows. Off by default. */
    HOME_ADS(Group.HOME, defaultOn = false),

    /** The Reels tab sends the user to Messages. */
    REELS(Group.REELS),

    /** A reel opened from a message, a profile or a link is watched once; going on closes it. */
    ONE_REEL(Group.REELS),

    /** A video or reel opened from the Explorer grid is closed at once. */
    EXPLORER(Group.REELS),

    /** The search field is clicked when the Search tab comes up, replacing the Explorer grid. */
    SEARCH_FIELD(Group.SEARCH),

    /** Leaving the search screen with Back goes to Messages instead of showing the Explorer grid. */
    SEARCH_BACK(Group.SEARCH),

    /** Back from the Messages root leaves Instagram instead of showing Home. */
    BACK_EXIT(Group.MESSAGES),

    /** Opening Instagram lands on Messages, whichever tab it was left on. */
    LAUNCH(Group.MESSAGES),

    /** YouTube: the Shorts tab is closed as soon as it shows, and Back returns to Home. */
    SHORTS_TAB(Group.SHORTS),

    /** YouTube: a short opened from Home, a link or a message is watched once; going on to the next closes it. */
    ONE_SHORT(Group.SHORTS),
}

/**
 * Which rules differ from their default and how each group is set; immutable, so the engine can read
 * it from any thread. [isOn] is what counts; [ownSwitch] is what the rule's own switch shows. Only
 * the deviations are kept, so a rule added later starts at its own default.
 */
data class BlockingRules(
    private val overrides: Map<Rule, Boolean> = emptyMap(),
    val modes: Map<Group, GroupMode> = emptyMap(),
) {
    fun mode(group: Group): GroupMode = modes[group] ?: GroupMode.CUSTOM

    /** Whether the rule is in force: its group's override if it has one, otherwise its own switch. */
    fun isOn(rule: Rule): Boolean = when (mode(rule.group)) {
        GroupMode.ON -> true
        GroupMode.OFF -> false
        GroupMode.CUSTOM -> ownSwitch(rule)
    }

    /** The position of the rule's own switch, which a group override does not change. */
    fun ownSwitch(rule: Rule): Boolean = overrides[rule] ?: rule.defaultOn

    /** Home is consultable and the feed stops at « Vous êtes à jour ». */
    val homeLimited: Boolean get() = !isOn(Rule.HOME) && isOn(Rule.HOME_LIMIT)

    /** Home is consultable and the feed goes back to its top when a suggestion or a strip of Reels shows. */
    val homeGuardsSuggestions: Boolean get() = !isOn(Rule.HOME) && isOn(Rule.HOME_SUGGESTIONS)

    /** Home is consultable and the feed goes back to its top when an ad shows. */
    val homeGuardsAds: Boolean get() = !isOn(Rule.HOME) && isOn(Rule.HOME_ADS)

    fun with(rule: Rule, on: Boolean): BlockingRules =
        copy(overrides = if (on == rule.defaultOn) overrides - rule else overrides + (rule to on))

    fun withMode(group: Group, mode: GroupMode): BlockingRules =
        copy(modes = if (mode == GroupMode.CUSTOM) modes - group else modes + (group to mode))

    /** Names of the rules switched off although they are on by default, for storage. */
    fun disabledNames(): Set<String> = names(on = false)

    /** Names of the rules switched on although they are off by default, for storage. */
    fun enabledNames(): Set<String> = names(on = true)

    private fun names(on: Boolean): Set<String> =
        overrides.filterValues { it == on }.keys.mapTo(HashSet()) { it.name }

    /** The groups that are not neutral, as `GROUP:MODE`, for storage. */
    fun modeNames(): Set<String> = modes.mapTo(HashSet()) { (group, mode) -> "${group.name}:${mode.name}" }

    companion object {
        /**
         * Rebuilds the rules from stored names; a name no rule or group has any more is dropped, and so
         * is a name that only says what the rule's default already is (a Home switched off, stored when
         * Home was blocked by default, becomes the default again).
         */
        fun fromNames(
            disabledNames: Collection<String>,
            modeNames: Collection<String> = emptyList(),
            enabledNames: Collection<String> = emptyList(),
        ): BlockingRules {
            val modes = HashMap<Group, GroupMode>()
            for (entry in modeNames) {
                val (groupName, modeName) = entry.split(':', limit = 2).let { it.first() to it.getOrNull(1) }
                val group = Group.entries.firstOrNull { it.name == groupName } ?: continue
                val mode = GroupMode.entries.firstOrNull { it.name == modeName } ?: continue
                if (mode != GroupMode.CUSTOM) modes[group] = mode
            }
            val overrides = HashMap<Rule, Boolean>()
            for (rule in Rule.entries) {
                val on = when {
                    rule.name in disabledNames -> false
                    rule.name in enabledNames -> true
                    else -> continue
                }
                if (on != rule.defaultOn) overrides[rule] = on
            }
            return BlockingRules(overrides, modes)
        }
    }
}
