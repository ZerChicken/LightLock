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
 * The rules the user can switch off one by one. Every rule is on until the user says otherwise, and
 * "on" always means that LightLock acts: a rule that blocks, redirects or limits.
 */
enum class Rule(val group: Group) {
    /** The Home tab sends the user to Messages. Off, Home can be consulted (see [HOME_LIMIT]). */
    HOME(Group.HOME),

    /**
     * With Home consultable, the feed stops at « Vous êtes à jour »: scrolling on past it is undone.
     * Only meaningful while [HOME] is off.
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
}

/**
 * Which rules are switched off and how each group is set; immutable, so the engine can read it from
 * any thread. [isOn] is what counts; [ownSwitch] is what the rule's own switch shows.
 */
data class BlockingRules(
    val disabled: Set<Rule> = emptySet(),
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
    fun ownSwitch(rule: Rule): Boolean = rule !in disabled

    /** Home is consultable and the feed stops at « Vous êtes à jour ». */
    val homeLimited: Boolean get() = !isOn(Rule.HOME) && isOn(Rule.HOME_LIMIT)

    fun with(rule: Rule, on: Boolean): BlockingRules =
        copy(disabled = if (on) disabled - rule else disabled + rule)

    fun withMode(group: Group, mode: GroupMode): BlockingRules =
        copy(modes = if (mode == GroupMode.CUSTOM) modes - group else modes + (group to mode))

    /** Names of the switched-off rules, for storage. */
    fun disabledNames(): Set<String> = disabled.mapTo(HashSet()) { it.name }

    /** The groups that are not neutral, as `GROUP:MODE`, for storage. */
    fun modeNames(): Set<String> = modes.mapTo(HashSet()) { (group, mode) -> "${group.name}:${mode.name}" }

    companion object {
        /** Rebuilds the rules from stored names; a name no rule or group has any more is dropped. */
        fun fromNames(names: Collection<String>, modeNames: Collection<String> = emptyList()): BlockingRules {
            val modes = HashMap<Group, GroupMode>()
            for (entry in modeNames) {
                val (groupName, modeName) = entry.split(':', limit = 2).let { it.first() to it.getOrNull(1) }
                val group = Group.entries.firstOrNull { it.name == groupName } ?: continue
                val mode = GroupMode.entries.firstOrNull { it.name == modeName } ?: continue
                if (mode != GroupMode.CUSTOM) modes[group] = mode
            }
            return BlockingRules(Rule.entries.filterTo(HashSet()) { it.name in names }, modes)
        }
    }
}
