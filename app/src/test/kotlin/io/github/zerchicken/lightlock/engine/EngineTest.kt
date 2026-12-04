package io.github.zerchicken.lightlock.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val home = "com.instagram.android:id/feed_tab"
    private val reels = "com.instagram.android:id/clips_tab"
    private val messages = "com.instagram.android:id/direct_tab"
    private val search = "com.instagram.android:id/search_tab"
    private val profile = "com.instagram.android:id/profile_tab"
    private val cell = "com.instagram.android:id/layout_container"
    private val click = Move.ClickTab(Tab.MESSAGES)

    @Test
    fun allowedTabsAreLeftAlone() {
        val engine = Engine()
        assertEquals(Move.None, engine.onTabSelected(messages, 0, 0))
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 5_000, 5_000))
        assertEquals(Move.None, engine.onTabSelected(profile, 10_000, 10_000))
        assertEquals(Tab.PROFILE, engine.currentTab)
        assertNull(engine.deadline)
    }

    @Test
    fun reelsAndHomeFromAnotherTabSendTheUserToMessages() {
        val engine = Engine()
        assertEquals(click, engine.onTabSelected(reels, 0, 0))
        assertEquals(Move.None, engine.onTabSelected(messages, 200, 200))
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 5_000, 5_000))
        assertEquals(click, engine.onTabSelected(home, 10_000, 10_000))
    }

    @Test
    fun eachSelectionIsSentTwiceAndActedOnOnce() {
        val engine = Engine()
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_100))
        assertEquals(Move.None, engine.onTabSelected(reels, 1_003, 1_700))
        assertEquals(Move.None, engine.onTabSelected(reels, 1_150, 1_800))
    }

    @Test
    fun thingsThatAreNotTabsAreIgnored() {
        val engine = Engine()
        assertEquals(Move.None, engine.onTabSelected(null, 0, 0))
        assertEquals(Move.None, engine.onTabSelected("android:id/text1", 10, 10))
        assertEquals(click, engine.onTabSelected(home, 20, 20))
    }

    @Test
    fun aTapOnHomeFromMessagesIsRedirectedAsSoonAsItsClickArrives() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onTabSelected(home, 1_000, 1_100))
        assertEquals(1_350L, engine.deadline)
        assertTrue(engine.wantsClickSource(1_100))
        assertEquals(click, engine.onClicked(home, 1_150))
        assertNull(engine.deadline)
        assertEquals(Move.None, engine.onTick(1_350))
    }

    @Test
    fun homeWithoutAClickIsTheBackPressAndTheUserLeavesInstagram() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onTabSelected(home, 1_000, 1_100))
        assertEquals(Move.None, engine.onTick(1_200))
        assertEquals(1_350L, engine.deadline)
        assertEquals(Move.Leave, engine.onTick(1_350))
        assertNull(engine.deadline)
        assertNull(engine.currentTab)
        assertEquals(Move.None, engine.onTick(1_400))
    }

    @Test
    fun homeAfterALaunchIsRedirectedNotAnsweredWithBack() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        // Instagram restarts: the stale state says Messages, the selection arrives before the window event.
        assertEquals(Move.None, engine.onTabSelected(home, 5_000, 5_100))
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 5_200))
        assertNull(engine.deadline)
        assertEquals(Move.None, engine.onTick(5_350))
    }

    @Test
    fun aWindowEventJustBeforeTheDeadlineStillMeansLaunch() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onMainWindowShown(Tab.MESSAGES, 900))
        assertEquals(Move.None, engine.onTabSelected(home, 1_000, 1_000))
        assertEquals(click, engine.onTick(1_250))
    }

    @Test
    fun aWindowEventLongBeforeDoesNotHideARealBackPress() {
        val engine = Engine()
        engine.onMainWindowShown(Tab.MESSAGES, 0)
        assertEquals(Move.None, engine.onTabSelected(home, 20_000, 20_000))
        assertEquals(Move.Leave, engine.onTick(20_250))
    }

    @Test
    fun theMainWindowReportsTheTabAtLaunchAndResume() {
        val engine = Engine()
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 0))
        assertEquals(Move.None, engine.onMainWindowShown(Tab.MESSAGES, 5_000))
        assertEquals(Tab.MESSAGES, engine.currentTab)
        assertEquals(click, engine.onMainWindowShown(Tab.REELS, 20_000))
        assertEquals(Move.None, engine.onMainWindowShown(null, 30_000))
        assertNull(engine.currentTab)
    }

    @Test
    fun theLaunchRedirectAndTheSelectionEventAreOneAction() {
        val engine = Engine()
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 0))
        assertEquals(Move.None, engine.onTabSelected(home, 50, 120))
    }

    @Test
    fun backFromSearchOrProfileLandsOnHomeAndGoesToMessages() {
        val engine = Engine()
        engine.onTabSelected(search, 0, 0)
        assertEquals(click, engine.onTabSelected(home, 1_000, 1_000))
        engine.onTabSelected(messages, 1_200, 1_200)
        engine.onTabSelected(profile, 5_000, 5_000)
        assertEquals(click, engine.onTabSelected(home, 6_000, 6_000))
    }

    @Test
    fun whatOpensRightAfterATapOnAnExplorerCellIsClosed() {
        val engine = Engine()
        engine.onTabSelected(search, 0, 0)
        assertTrue(engine.wantsClickSource(5_000))
        assertEquals(Move.None, engine.onClicked(cell, 10_000))
        assertEquals(Move.Back, engine.onOtherWindowShown(10_480))
        assertEquals(Move.None, engine.onOtherWindowShown(10_900))
    }

    @Test
    fun aWindowThatOpensLongAfterAnExplorerTapIsLeftAlone() {
        val engine = Engine()
        engine.onTabSelected(search, 0, 0)
        engine.onClicked(cell, 10_000)
        assertEquals(Move.None, engine.onOtherWindowShown(12_100))
    }

    @Test
    fun clicksOutsideTheSearchTabAreNotLookedAt() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertFalse(engine.wantsClickSource(5_000))
        assertEquals(Move.None, engine.onClicked(cell, 10_000))
        assertEquals(Move.None, engine.onOtherWindowShown(10_400))
    }

    @Test
    fun otherClicksInTheSearchTabDoNotCount() {
        val engine = Engine()
        engine.onTabSelected(search, 0, 0)
        engine.onClicked("com.instagram.android:id/action_bar_search_edit_text", 10_000)
        assertEquals(Move.None, engine.onOtherWindowShown(10_300))
    }

    @Test
    fun aLoopAgainstInstagramEndsInAPauseThenResumes() {
        val engine = Engine()
        engine.onTabSelected(search, 0, 0)
        assertEquals(click, engine.onTabSelected(home, 100, 100))
        engine.onTabSelected(search, 200, 200)
        assertEquals(click, engine.onTabSelected(home, 600, 600))
        engine.onTabSelected(search, 800, 800)
        assertEquals(click, engine.onTabSelected(home, 1_200, 1_200))
        engine.onTabSelected(search, 1_400, 1_400)
        assertEquals(click, engine.onTabSelected(home, 1_800, 1_800))
        assertTrue(engine.isPaused(1_900))
        engine.onTabSelected(search, 2_400, 2_400)
        assertEquals(Move.None, engine.onTabSelected(home, 2_800, 2_800))
        assertEquals(Move.None, engine.onTabSelected(reels, 10_000, 10_000))
        engine.onTabSelected(search, 17_000, 17_000)
        assertEquals(click, engine.onTabSelected(home, 18_000, 18_000))
    }

    @Test
    fun backAndRedirectsShareTheSameBreaker() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        engine.onTabSelected(home, 100, 100)
        assertEquals(Move.Leave, engine.onTick(350))
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 500))
        assertEquals(click, engine.onTabSelected(reels, 900, 900))
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 1_400))
        assertTrue(engine.isPaused(1_500))
    }

    private val pager = "com.instagram.android:id/clips_viewer_view_pager"

    @Test
    fun theFirstReelOfAViewerIsLeftAlone() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 1_000))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, 4, true, 2_000))
    }

    @Test
    fun goingOnToTheNextReelClosesTheViewer() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        engine.onPagerScrolled(pager, 0, 0, -1, true, 1_000)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 3, true, 5_000))
    }

    @Test
    fun strayEventsAfterTheBackAreIgnoredUntilAViewerOpensAgain() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 7, true, 5_000))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 7, true, 5_100))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 2, 2, 7, true, 6_500))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 7_000))
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 4, true, 9_000))
    }

    @Test
    fun aViewerThatSurvivedTheBackIsClosedAgainOnceTheGuardEnds() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 7, true, 5_000))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 7, true, 7_900))
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 7, true, 8_100))
    }

    @Test
    fun aViewerRestoredOnALaterPageIsClosed() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, -1, true, 5_000))
    }

    @Test
    fun theHiddenPagerOfTheReelsTabAndOtherPagersAreIgnored() {
        val engine = Engine()
        engine.onTabSelected(profile, 0, 0)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 2, 2, 6, false, 1_000))
        assertEquals(Move.None, engine.onPagerScrolled("com.instagram.android:id/profile_viewpager", 2, 2, 4, true, 2_000))
        assertEquals(Move.None, engine.onPagerScrolled("com.instagram.android:id/swipeable_tab_view_pager", 3, 3, 5, true, 3_000))
        assertEquals(Move.None, engine.onPagerScrolled(null, 3, 3, 5, true, 4_000))
    }

    @Test
    fun onTheReelsTabThePagerIsLeftToTheTabRule() {
        val engine = Engine()
        assertEquals(click, engine.onTabSelected(reels, 0, 0))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 6, true, 100))
    }

    @Test
    fun aReelThatOpensRightAfterATapOnAnExplorerCellIsClosed() {
        val engine = Engine()
        engine.onTabSelected(search, 0, 0)
        engine.onClicked(cell, 10_000)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 0, 0, -1, true, 10_300))
        // The click is used up: the next viewer is not the Explorer's.
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 20_000))
    }

    @Test
    fun aReelThatOpensLongAfterAnExplorerTapIsLeftAlone() {
        val engine = Engine()
        engine.onTabSelected(search, 0, 0)
        engine.onClicked(cell, 10_000)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 12_500))
    }

    @Test
    fun aReelOpenedFromAProfileIsLeftAlone() {
        val engine = Engine()
        engine.onTabSelected(profile, 0, 0)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 10_000))
    }

    @Test
    fun pagerClosuresShareTheBreaker() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        for (round in 0 until 4) {
            val t = round * 200L
            engine.onPagerScrolled(pager, 0, 0, -1, true, t + 100)
            assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 7, true, t + 150))
        }
        engine.onPagerScrolled(pager, 0, 0, -1, true, 900)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 7, true, 950))
        assertTrue(engine.isPaused(1_000))
    }

    @Test
    fun theSearchFieldIsClickedOnceForTheTwoEventsOfOneSelection() {
        val engine = Engine()
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 1_000, 1_000))
        assertEquals(Move.None, engine.onTabSelected(search, 1_030, 1_030))
    }

    @Test
    fun theSearchFieldIsClickedAgainOnLaterVisitsButNotRightAfterALaunch() {
        val engine = Engine()
        assertEquals(Move.FocusSearch, engine.onMainWindowShown(Tab.SEARCH, 1_000))
        // The tab selection that Instagram reports just after the window is the same arrival.
        assertEquals(Move.None, engine.onTabSelected(search, 1_200, 1_200))
        assertEquals(Move.None, engine.onTabSelected(messages, 5_000, 5_000))
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 6_000, 6_000))
    }

    @Test
    fun tappingTheSearchTabAgainClicksTheFieldAgain() {
        val engine = Engine()
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 1_000, 1_000))
        // The click that goes with the selection is the same arrival...
        assertEquals(Move.None, engine.onClicked(search, 1_050))
        // ...a later tap on the active tab is a new one (REC-07).
        assertEquals(Move.FocusSearch, engine.onClicked(search, 5_000))
    }

    @Test
    fun aSearchTabClickFromAnotherTabIsLeftToTheSelection() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onClicked(search, 100))
    }

    /** Four redirects that nobody asked for, 500 ms apart: the engine seems to run on its own. */
    private fun runAway(engine: Engine) {
        for (i in 0 until 4) engine.onTabSelected(reels, 1_000L + i * 500, 1_000L + i * 500)
    }

    @Test
    fun theSearchFieldIsLeftAloneWhileTheBreakerPausesTheEngine() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        runAway(engine)
        assertTrue(engine.isPaused(2_600))
        assertEquals(Move.None, engine.onTabSelected(search, 3_000, 3_000))
    }

    @Test
    fun theUserIsToldOnceWhenTheBreakerTrips() {
        val engine = Engine()
        assertFalse(engine.takePauseNotice())
        engine.onTabSelected(messages, 0, 0)
        for (i in 0 until 3) engine.onTabSelected(reels, 1_000L + i * 500, 1_000L + i * 500)
        assertFalse(engine.takePauseNotice())
        engine.onTabSelected(reels, 2_500, 2_500)
        assertTrue(engine.takePauseNotice())
        assertFalse(engine.takePauseNotice())
    }

    private fun tabTap(engine: Engine, tab: String, t: Long): Move {
        // A tap on a tab: the selection arrives first (twice), the click a little later.
        val move = engine.onTabSelected(tab, t, t + 20)
        engine.onTabSelected(tab, t + 30, t + 50)
        if (engine.wantsClickSource(t + 100)) engine.onClicked(tab, t + 100)
        return move
    }

    @Test
    fun tappingTheBlockedTabsAsFastAsPossibleNeverTripsTheBreaker() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        for (i in 0 until 20) {
            assertEquals("tap $i", click, tabTap(engine, if (i % 2 == 0) reels else home, 1_000L + i * 450))
        }
        assertFalse(engine.isPaused(11_000))
        assertFalse(engine.takePauseNotice())
    }

    @Test
    fun swipingToTheBlockedTabsAsFastAsPossibleNeverTripsTheBreaker() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        for (i in 0 until 20) {
            val t = 1_000L + i * 450
            engine.onPagerScrolled(tabPager, 0, 0, 5, true, t)
            assertEquals("swipe $i", click, engine.onTabSelected(reels, t + 100, t + 100))
        }
        assertFalse(engine.isPaused(11_000))
    }

    @Test
    fun aTapWhileTheBreakerPausesTheEngineIsStillRedirected() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        runAway(engine)
        assertTrue(engine.isPaused(2_600))
        // The selection is refused, but the click that follows proves that a finger is there.
        assertEquals(Move.None, engine.onTabSelected(home, 3_000, 3_000))
        assertTrue(engine.wantsClickSource(3_050))
        assertEquals(click, engine.onClicked(home, 3_050))
    }

    @Test
    fun aRedirectTheUserCausedIsTakenOffTheBreakersBooks() {
        val engine = Engine()
        engine.onTabSelected(messages, 0, 0)
        // Three redirects nobody asked for, then a tap whose redirect would have been the fourth.
        for (i in 0 until 3) engine.onTabSelected(reels, 1_000L + i * 500, 1_000L + i * 500)
        assertEquals(click, engine.onTabSelected(home, 2_600, 2_600))
        assertEquals(Move.None, engine.onClicked(home, 2_650))
        assertFalse(engine.isPaused(2_700))
        assertEquals(click, engine.onTabSelected(reels, 3_000, 3_000))
    }

    private val tabPager = "com.instagram.android:id/swipeable_tab_view_pager"

    @Test
    fun aSwitchedOffRuleLeavesItsTabAlone() {
        val engine = Engine()
        engine.rules = BlockingRules().with(Rule.HOME, false)
        assertEquals(Move.None, engine.onTabSelected(home, 0, 0))
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_000))
        engine.rules = BlockingRules().with(Rule.REELS, false)
        assertEquals(Move.None, engine.onTabSelected(reels, 5_000, 5_000))
        assertEquals(Move.None, engine.onMainWindowShown(Tab.REELS, 6_000))
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 7_000))
    }

    @Test
    fun withoutTheOneReelRuleTheViewerMayScroll() {
        val engine = Engine()
        engine.rules = BlockingRules().with(Rule.ONE_REEL, false)
        engine.onTabSelected(messages, 0, 0)
        engine.onPagerScrolled(pager, 0, 0, -1, true, 1_000)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 3, true, 5_000))
    }

    @Test
    fun withoutTheExplorerRuleItsCellsOpenWhateverTheyOpen() {
        val engine = Engine()
        engine.rules = BlockingRules().with(Rule.EXPLORER, false)
        engine.onTabSelected(search, 0, 0)
        engine.onClicked(cell, 10_000)
        assertEquals(Move.None, engine.onOtherWindowShown(10_400))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 10_500))
    }

    @Test
    fun withoutTheSearchRuleTheFieldIsNotClicked() {
        val engine = Engine()
        engine.rules = BlockingRules().with(Rule.SEARCH_FIELD, false)
        assertEquals(Move.None, engine.onTabSelected(search, 0, 0))
        assertEquals(Move.None, engine.onClicked(search, 5_000))
        assertEquals(Move.None, engine.onMainWindowShown(Tab.SEARCH, 9_000))
    }

    @Test
    fun withoutTheBackRuleBackFromMessagesStaysOnMessages() {
        val engine = Engine()
        engine.rules = BlockingRules().with(Rule.BACK_EXIT, false)
        engine.onTabSelected(messages, 0, 0)
        // Back selects Home with no click: nothing waits, the user is sent straight back to Messages.
        assertEquals(click, engine.onTabSelected(home, 1_000, 1_000))
        assertNull(engine.deadline)
    }

    @Test(expected = IllegalArgumentException::class)
    fun theTargetMustBeAnAllowedTab() {
        Engine(target = Tab.HOME)
    }
}
