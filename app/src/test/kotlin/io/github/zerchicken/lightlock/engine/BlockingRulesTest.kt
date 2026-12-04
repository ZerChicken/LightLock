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
}
