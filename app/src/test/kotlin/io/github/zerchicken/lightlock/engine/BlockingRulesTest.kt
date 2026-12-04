package io.github.zerchicken.lightlock.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockingRulesTest {
    @Test
    fun everyRuleIsOnByDefault() {
        val rules = BlockingRules()
        for (rule in Rule.entries) assertTrue(rule.name, rules.isOn(rule))
    }

    @Test
    fun aRuleSwitchedOffStaysOffUntilSwitchedOn() {
        val off = BlockingRules().with(Rule.LAUNCH, false)
        assertFalse(off.isOn(Rule.LAUNCH))
        assertTrue(off.isOn(Rule.HOME))
        assertTrue(off.with(Rule.LAUNCH, true).isOn(Rule.LAUNCH))
    }

    @Test
    fun storedNamesComeBackAndUnknownOnesAreDropped() {
        val rules = BlockingRules.fromNames(listOf("SEARCH_BACK", "ONCE_UPON_A_RULE"))
        assertEquals(setOf(Rule.SEARCH_BACK), rules.disabled)
        assertEquals(setOf("SEARCH_BACK"), rules.disabledNames())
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
        assertTrue(rules.isOn(Rule.HOME))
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
            names = listOf("LAUNCH"),
            modeNames = listOf("REELS:OFF", "HOME:ON", "SEARCH:CUSTOM", "NOPE:ON", "MESSAGES:MAYBE", "garbage"),
        )
        assertEquals(GroupMode.OFF, rules.mode(Group.REELS))
        assertEquals(GroupMode.ON, rules.mode(Group.HOME))
        assertEquals(GroupMode.CUSTOM, rules.mode(Group.SEARCH))
        assertEquals(GroupMode.CUSTOM, rules.mode(Group.MESSAGES))
        assertEquals(setOf("REELS:OFF", "HOME:ON"), rules.modeNames())
        assertEquals(setOf(Rule.LAUNCH), rules.disabled)
    }

    @Test
    fun homeIsLimitedOnlyWhenItIsConsultableAndTheLimitIsOn() {
        assertFalse(BlockingRules().homeLimited)
        assertTrue(BlockingRules().with(Rule.HOME, false).homeLimited)
        assertFalse(BlockingRules().with(Rule.HOME, false).with(Rule.HOME_LIMIT, false).homeLimited)
        // The group off: Home is free, with no limit either.
        assertFalse(BlockingRules().withMode(Group.HOME, GroupMode.OFF).homeLimited)
        assertFalse(BlockingRules().withMode(Group.HOME, GroupMode.ON).homeLimited)
    }

    @Test
    fun everyRuleBelongsToAGroupAndEveryGroupHasRules() {
        for (group in Group.entries) assertTrue(group.name, Rule.entries.any { it.group == group })
    }
}
