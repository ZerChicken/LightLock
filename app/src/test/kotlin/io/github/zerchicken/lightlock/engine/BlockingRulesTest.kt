package io.github.zerchicken.lightlock.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockingRulesTest {
    @Test
    fun everyRuleStartsAtItsDefaultAndOnlyHomeAndItsSuggestionsGuardAreOffByDefault() {
        val rules = BlockingRules()
        for (rule in Rule.entries) assertEquals(rule.name, rule.defaultOn, rules.isOn(rule))
        assertEquals(listOf(Rule.HOME, Rule.HOME_SUGGESTIONS, Rule.HOME_ADS), Rule.entries.filter { !it.defaultOn })
        assertTrue(rules.isOn(Rule.HOME_LIMIT))
    }

    @Test
    fun aRuleSwitchedOffStaysOffUntilSwitchedOn() {
        val off = BlockingRules().with(Rule.LAUNCH, false)
        assertFalse(off.isOn(Rule.LAUNCH))
        assertTrue(off.isOn(Rule.REELS))
        assertTrue(off.with(Rule.LAUNCH, true).isOn(Rule.LAUNCH))
    }

    @Test
    fun storedNamesComeBackAndUnknownOnesAreDropped() {
        val rules = BlockingRules.fromNames(listOf("SEARCH_BACK", "ONCE_UPON_A_RULE"))
        assertFalse(rules.isOn(Rule.SEARCH_BACK))
        assertEquals(setOf("SEARCH_BACK"), rules.disabledNames())
        assertEquals(emptySet<String>(), rules.enabledNames())
    }

    @Test
    fun aRuleOffByDefaultIsStoredOnlyWhenSwitchedOn() {
        val blocked = BlockingRules().with(Rule.HOME, true)
        assertTrue(blocked.isOn(Rule.HOME))
        assertEquals(setOf("HOME"), blocked.enabledNames())
        assertEquals(emptySet<String>(), blocked.disabledNames())
        // Back to the default: nothing left to store.
        assertEquals(BlockingRules(), blocked.with(Rule.HOME, false))
        assertEquals(emptySet<String>(), blocked.with(Rule.HOME, false).enabledNames())
        // Storage round trip.
        val back = BlockingRules.fromNames(blocked.disabledNames(), enabledNames = blocked.enabledNames())
        assertEquals(blocked, back)
    }

    @Test
    fun aSwitchStoredBeforeTheDefaultChangedFallsBackToTheNewDefault() {
        // Home used to be on by default: a stored "HOME switched off" now says nothing, and Home was never stored when blocked.
        assertEquals(BlockingRules(), BlockingRules.fromNames(listOf("HOME")))
        assertEquals(BlockingRules(), BlockingRules.fromNames(emptyList()))
        // A rule that is on by default and listed as switched on says nothing either.
        assertEquals(BlockingRules(), BlockingRules.fromNames(emptyList(), enabledNames = listOf("LAUNCH")))
    }

    @Test
    fun aGroupSetToOnOverridesItsRulesWithoutChangingTheirSwitches() {
        val rules = BlockingRules().with(Rule.ONE_REEL, false).withMode(Group.REELS, GroupMode.ON)
        assertTrue(rules.isOn(Rule.ONE_REEL))
        assertFalse(rules.ownSwitch(Rule.ONE_REEL))
        assertFalse(rules.withMode(Group.REELS, GroupMode.CUSTOM).isOn(Rule.ONE_REEL))
    }

    @Test
    fun aGroupSetToOffGreysOutItsRulesAndKeepsTheirSwitches() {
        val rules = BlockingRules().withMode(Group.SEARCH, GroupMode.OFF)
        assertFalse(rules.isOn(Rule.SEARCH_FIELD))
        assertFalse(rules.isOn(Rule.SEARCH_BACK))
        assertTrue(rules.ownSwitch(Rule.SEARCH_FIELD))
        assertTrue(rules.isOn(Rule.REELS))
        assertTrue(rules.withMode(Group.SEARCH, GroupMode.CUSTOM).isOn(Rule.SEARCH_FIELD))
    }

    @Test
    fun theNeutralPositionIsNotStored() {
        val rules = BlockingRules().withMode(Group.HOME, GroupMode.ON).withMode(Group.HOME, GroupMode.CUSTOM)
        assertEquals(emptySet<String>(), rules.modeNames())
        assertEquals(GroupMode.CUSTOM, rules.mode(Group.HOME))
    }

    @Test
    fun groupModesComeBackFromStorageAndUnknownOnesAreDropped() {
        val rules = BlockingRules.fromNames(
            disabledNames = listOf("LAUNCH"),
            modeNames = listOf("REELS:OFF", "HOME:ON", "SEARCH:CUSTOM", "NOPE:ON", "MESSAGES:MAYBE", "garbage"),
        )
        assertEquals(GroupMode.OFF, rules.mode(Group.REELS))
        assertEquals(GroupMode.ON, rules.mode(Group.HOME))
        assertEquals(GroupMode.CUSTOM, rules.mode(Group.SEARCH))
        assertEquals(GroupMode.CUSTOM, rules.mode(Group.MESSAGES))
        assertEquals(setOf("REELS:OFF", "HOME:ON"), rules.modeNames())
        assertEquals(setOf("LAUNCH"), rules.disabledNames())
    }

    @Test
    fun homeIsLimitedOnlyWhenItIsConsultableAndTheLimitIsOn() {
        // The defaults: Home consultable, with the limit.
        assertTrue(BlockingRules().homeLimited)
        assertFalse(BlockingRules().with(Rule.HOME, true).homeLimited)
        assertFalse(BlockingRules().with(Rule.HOME_LIMIT, false).homeLimited)
        // The group off: Home is free, with no limit either.
        assertFalse(BlockingRules().withMode(Group.HOME, GroupMode.OFF).homeLimited)
        assertFalse(BlockingRules().withMode(Group.HOME, GroupMode.ON).homeLimited)
    }

    @Test
    fun theSuggestionsGuardNeedsHomeConsultableAndItsOwnSwitchOn() {
        // Off by default: the feed is left alone until the user, or a test, asks for it.
        assertFalse(BlockingRules().homeGuardsSuggestions)
        val on = BlockingRules().with(Rule.HOME_SUGGESTIONS, true)
        assertTrue(on.homeGuardsSuggestions)
        // It does not depend on the limit at « Vous êtes à jour »: each one works alone.
        assertTrue(on.with(Rule.HOME_LIMIT, false).homeGuardsSuggestions)
        assertTrue(on.homeLimited)
        // Home blocked: there is no feed to guard.
        assertFalse(on.with(Rule.HOME, true).homeGuardsSuggestions)
        // A group switched off is free, switched on means every rule in it, Home blocked included.
        assertFalse(on.withMode(Group.HOME, GroupMode.OFF).homeGuardsSuggestions)
        assertFalse(on.withMode(Group.HOME, GroupMode.ON).homeGuardsSuggestions)
    }

    @Test
    fun theSuggestionsGuardIsStoredAsAnEnabledRule() {
        val on = BlockingRules().with(Rule.HOME_SUGGESTIONS, true)
        assertEquals(setOf("HOME_SUGGESTIONS"), on.enabledNames())
        assertTrue(BlockingRules.fromNames(emptyList(), enabledNames = listOf("HOME_SUGGESTIONS")).homeGuardsSuggestions)
        // Switched back to its default, nothing is kept.
        assertEquals(emptySet<String>(), on.with(Rule.HOME_SUGGESTIONS, false).enabledNames())
    }

    @Test
    fun everyRuleBelongsToAGroupAndEveryGroupHasRules() {
        for (group in Group.entries) assertTrue(group.name, Rule.entries.any { it.group == group })
    }

    @Test
    fun everyGroupBelongsToAnApp() {
        assertEquals(setOf(App.INSTAGRAM, App.YOUTUBE), Group.entries.map { it.app }.toSet())
        assertEquals(App.YOUTUBE, Rule.SHORTS_TAB.group.app)
        assertEquals(App.YOUTUBE, Rule.ONE_SHORT.group.app)
        assertEquals(App.INSTAGRAM, Rule.REELS.group.app)
        assertTrue(BlockingRules().isOn(Rule.SHORTS_TAB) && BlockingRules().isOn(Rule.ONE_SHORT))
    }

    @Test
    fun anAppIsFoundByItsPackage() {
        assertEquals(App.INSTAGRAM, App.fromPackage("com.instagram.android"))
        assertEquals(App.YOUTUBE, App.fromPackage("com.google.android.youtube"))
        assertEquals(null, App.fromPackage("com.example"))
        assertEquals(null, App.fromPackage(null))
    }
}
