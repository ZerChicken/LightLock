package io.github.zerchicken.lightlock.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortsEngineTest {
    private val engine = ShortsEngine()

    private fun rulesWith(vararg changes: Pair<Rule, Boolean>) =
        changes.fold(BlockingRules()) { rules, (rule, on) -> rules.with(rule, on) }

    /** Shorts tab: a tap on the bar, then the player seen twice, 250 ms apart. */
    private fun openShortsTab(from: Long = 0): ShortsMove {
        engine.onClicked(onBar = true, now = from)
        assertEquals(ShortsMove.NONE, engine.onProbe(true, from + 250))
        return engine.onProbe(true, from + 500)
    }

    @Test
    fun theShortsTabIsClosedOnceItStays() {
        assertEquals(ShortsMove.BACK, openShortsTab())
        assertTrue(engine.sessionOpen)
    }

    @Test
    fun theTabIsNotClosedOnFirstSight() {
        engine.onClicked(onBar = true, now = 0)
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 250))
        assertTrue(engine.isProbing(260))
    }

    @Test
    fun homeTappedFromAPlayerIsLeftAlone() {
        // The player is still on screen for one look, then gone: Back from Home would leave YouTube.
        engine.onClicked(onBar = true, now = 0)
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 250))
        assertEquals(ShortsMove.NONE, engine.onProbe(false, 500))
        assertFalse(engine.sessionOpen)
    }

    @Test
    fun aTapOnTheBarLongBeforeThePlayerIsNotTheTab() {
        engine.onClicked(onBar = true, now = 0)
        assertEquals(ShortsMove.NONE, engine.onProbe(false, 250))
        // The player shows 4 s later, with no new tap: a shelf of Home or a link.
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 4_000))
        assertTrue(engine.sessionOpen)
    }

    @Test
    fun anotherWayInLetsOneShortBeWatched() {
        engine.onClicked(onBar = false, now = 0)
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 250))
        assertTrue(engine.sessionOpen)
        assertFalse(engine.isProbing(300))
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(0, 0, vertical = true, playerVisible = true, now = 3_000))
        assertEquals(ShortsMove.BACK, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 4_000))
    }

    @Test
    fun aWindowOpenedByALinkIsLookedAt() {
        engine.onWindowShown(0)
        assertTrue(engine.isProbing(100))
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 250))
        assertTrue(engine.sessionOpen)
        assertEquals(ShortsMove.BACK, engine.onShortsScrolled(-1, -1, vertical = true, playerVisible = true, now = 3_000))
    }

    @Test
    fun theLookStopsAfterItsWindow() {
        engine.onWindowShown(0)
        assertTrue(engine.isProbing(2_499))
        assertFalse(engine.isProbing(2_500))
    }

    @Test
    fun scrollsRightAfterOpeningAreNotTheUser() {
        engine.onClicked(onBar = false, now = 0)
        engine.onProbe(true, 100)
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 300))
    }

    @Test
    fun sidewaysScrollsAndTheFirstPageDoNotCount() {
        engine.onClicked(onBar = false, now = 0)
        engine.onProbe(true, 100)
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(0, 1, vertical = false, playerVisible = true, now = 3_000))
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(0, 0, vertical = true, playerVisible = true, now = 3_100))
    }

    @Test
    fun aScrollOfAnUnseenPlayerOpensItAndWaitsForTheNextOne() {
        // No click and no window came first: the scroll itself shows the player. Its own settling is not a swipe.
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 5_000))
        assertTrue(engine.sessionOpen)
        assertEquals(ShortsMove.BACK, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 6_000))
    }

    @Test
    fun aScrollWithNoPlayerOnScreenEndsTheSession() {
        engine.onClicked(onBar = false, now = 0)
        engine.onProbe(true, 100)
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = false, now = 3_000))
        assertFalse(engine.sessionOpen)
    }

    @Test
    fun theTabRuleOffLeavesTheTabOpenButTheSwipeStillCloses() {
        engine.rules = rulesWith(Rule.SHORTS_TAB to false)
        engine.onClicked(onBar = true, now = 0)
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 250))
        assertTrue(engine.sessionOpen)
        assertEquals(ShortsMove.BACK, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 3_000))
    }

    @Test
    fun theOneShortRuleOffLetsThemScroll() {
        engine.rules = rulesWith(Rule.ONE_SHORT to false)
        engine.onClicked(onBar = false, now = 0)
        engine.onProbe(true, 100)
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 3_000))
        // The tab rule still holds.
        assertEquals(ShortsMove.BACK, openShortsTab(10_000))
    }

    @Test
    fun withBothRulesOffNothingIsAsked() {
        engine.rules = rulesWith(Rule.SHORTS_TAB to false, Rule.ONE_SHORT to false)
        assertFalse(engine.active())
        assertFalse(engine.wantsClicks())
        engine.onClicked(onBar = true, now = 0)
        engine.onWindowShown(0)
        assertFalse(engine.isProbing(1))
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 500))
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 3_000))
    }

    @Test
    fun groupSwitchesCountLikeRuleSwitches() {
        engine.rules = BlockingRules().withMode(Group.SHORTS, GroupMode.OFF)
        assertFalse(engine.active())
        engine.rules = rulesWith(Rule.SHORTS_TAB to false, Rule.ONE_SHORT to false).withMode(Group.SHORTS, GroupMode.ON)
        assertTrue(engine.active())
    }

    @Test
    fun aBackThatDidNotTakeIsRepeatedOnce() {
        assertEquals(ShortsMove.BACK, openShortsTab()) // Back at 500
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 750))
        assertEquals(ShortsMove.BACK, engine.onProbe(true, 1_400))
        assertEquals(ShortsMove.NONE, engine.onProbe(true, 2_500))
    }

    @Test
    fun aBackThatTookEndsTheLook() {
        assertEquals(ShortsMove.BACK, openShortsTab())
        assertTrue(engine.isProbing(600))
        assertEquals(ShortsMove.NONE, engine.onProbe(false, 750))
        assertFalse(engine.sessionOpen)
        assertFalse(engine.isProbing(800))
    }

    @Test
    fun whatTheClosingPlayerSendsIsIgnored() {
        engine.onClicked(onBar = false, now = 0)
        engine.onProbe(true, 100)
        assertEquals(ShortsMove.BACK, engine.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 3_000))
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(1, 2, vertical = true, playerVisible = true, now = 3_500))
        assertEquals(ShortsMove.NONE, engine.onShortsScrolled(1, 2, vertical = true, playerVisible = true, now = 4_900))
        // Past the guard, a player still on screen is swiped again: Back once more.
        assertEquals(ShortsMove.BACK, engine.onShortsScrolled(1, 2, vertical = true, playerVisible = true, now = 5_100))
    }

    @Test
    fun theBreakerStopsALoopAndTellsOnce() {
        val quick = ShortsEngine(guardMs = 1)
        quick.onClicked(onBar = false, now = 0)
        quick.onProbe(true, 100)
        var backs = 0
        for (k in 1..6) {
            val move = quick.onShortsScrolled(0, 1, vertical = true, playerVisible = true, now = 1_000L + k * 100)
            if (move == ShortsMove.BACK) backs++
        }
        assertEquals(4, backs)
        assertTrue(quick.takePauseNotice())
        assertFalse(quick.takePauseNotice())
    }

    @Test
    fun clicksInsideAKnownPlayerStartNoLook() {
        engine.onClicked(onBar = false, now = 0)
        engine.onProbe(true, 100)
        engine.onClicked(onBar = false, now = 5_000)
        assertFalse(engine.isProbing(5_100))
        engine.onWindowShown(6_000)
        assertFalse(engine.isProbing(6_100))
    }

    @Test
    fun strayScrollsMakeTheHostLookAgain() {
        engine.onClicked(onBar = false, now = 0)
        engine.onProbe(true, 100)
        assertTrue(engine.wantsScrolls())
        assertFalse(engine.onStray())
        assertFalse(engine.onStray())
        assertTrue(engine.onStray())
        assertFalse(engine.onStray())
        engine.onPlayerGone()
        assertFalse(engine.wantsScrolls())
    }

    @Test
    fun theTabIsClosedAgainOnTheNextTap() {
        assertEquals(ShortsMove.BACK, openShortsTab())
        assertEquals(ShortsMove.NONE, engine.onProbe(false, 700))
        assertEquals(ShortsMove.BACK, openShortsTab(5_000))
    }
}
