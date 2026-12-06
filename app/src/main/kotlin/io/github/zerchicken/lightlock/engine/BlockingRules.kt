package io.github.zerchicken.lightlock.engine

/** The groups the rules are shown in. A group has a three-position switch of its own, see [GroupMode]. */
enum class Group { MESSAGES, HOME, REELS, SEARCH }

/**
 * What a group's own switch says about its rules. [CUSTOM] (the neutral position) leaves each rule to
 * its own switch; [ON] and [OFF] override them all without touching their switches, so that going back
 * to [CUSTOM] finds every switch as the user left it.
 */
enum class GroupMode { OFF, CUSTOM, ON }

/**
 * The rules the user can switch one by one. "On" always means that LightLock acts: a rule that
 * blocks, redirects or limits. A rule is on until the user says otherwise, except those whose
 * [defaultOn] is false. The defaults are data (`rules` of `assets/config.json`); [builtInDefault] is
 * what the code falls back on.
 */
enum class Rule(val group: Group, val builtInDefault: Boolean = true) {
    /**
     * The Home tab sends the user to Messages. Off (the default), Home can be consulted, within the
     * limit of [HOME_LIMIT].
     */
    HOME(Group.HOME, builtInDefault = false),

    /**
     * With Home consultable, the feed stops at « Vous êtes à jour »: scrolling on past it is undone.
     * Only meaningful while [HOME] is off. On by default.
     */
    HOME_LIMIT(Group.HOME),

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
    ;

    /** Whether the rule is on until the user says otherwise, by the configuration in force. */
    val defaultOn: Boolean get() = Config.current.ruleDefaults[this] ?: builtInDefault
}

/**
 * Which rules differ from their default and how each group is set; immutable, so the engine can read
 * it from any thread. [isOn] is what counts; [ownSwitch] is what the rule's own switch shows. Only
 * the deviations are kept, so a rule added later starts at its own default.
 */
data class BlockingRules(
    private val overrides: Map<Rule, Boolean> = emptyMap(),
    val modes: Map<Group, GroupMode> = emptyMap(),
    /** Changes when the defaults changed under the same switches, so that what shows them is drawn again. */
    private val generation: Int = 0,
) {
    /** The same rules, told apart from them by what shows them, after the defaults changed under the switches. */
    fun withGeneration(generation: Int): BlockingRules = copy(generation = generation)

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
