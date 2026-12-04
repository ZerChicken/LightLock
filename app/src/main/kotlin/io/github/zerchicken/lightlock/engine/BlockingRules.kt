package io.github.zerchicken.lightlock.engine

/** The rules the user can switch off one by one. Every rule is on until the user says otherwise. */
enum class Rule {
    /** The Home tab sends the user to Messages. */
    HOME,

    /** The Reels tab sends the user to Messages. */
    REELS,

    /** A reel opened from a message, a profile or a link is watched once; going on closes it. */
    ONE_REEL,

    /** A video or reel opened from the Explorer grid is closed at once. */
    EXPLORER,

    /** The search field is clicked when the Search tab comes up, replacing the Explorer grid. */
    SEARCH_FIELD,

    /** Back from the Messages root leaves Instagram instead of showing Home. */
    BACK_EXIT,

    /** Opening Instagram lands on Messages, whichever tab it was left on. */
    LAUNCH,

    /** Leaving the search screen with Back goes to Messages instead of showing the Explorer grid. */
    SEARCH_BACK,
}

/** Which rules are switched off; immutable, so the engine can read it from any thread. */
data class BlockingRules(val disabled: Set<Rule> = emptySet()) {
    fun isOn(rule: Rule): Boolean = rule !in disabled

    fun with(rule: Rule, on: Boolean): BlockingRules =
        BlockingRules(if (on) disabled - rule else disabled + rule)

    /** Names of the switched-off rules, for storage. */
    fun disabledNames(): Set<String> = disabled.mapTo(HashSet()) { it.name }

    companion object {
        /** Rebuilds the rules from stored names; a name no rule has any more is dropped. */
        fun fromNames(names: Collection<String>): BlockingRules =
            BlockingRules(Rule.entries.filterTo(HashSet()) { it.name in names })
    }
}
