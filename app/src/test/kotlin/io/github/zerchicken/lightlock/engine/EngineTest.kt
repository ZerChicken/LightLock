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

    /** Home blocked, which is not the default: most of these tests are about the tabs being redirected. */
    private val homeBlocked = BlockingRules().with(Rule.HOME, true)

    private fun newEngine() = Engine().also { it.rules = homeBlocked }

    @Test
    fun allowedTabsAreLeftAlone() {
        val engine = newEngine()
        assertEquals(Move.None, engine.onTabSelected(messages, 0, 0))
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 5_000, 5_000))
        assertEquals(Move.None, engine.onTabSelected(profile, 10_000, 10_000))
        assertEquals(Tab.PROFILE, engine.currentTab)
        assertNull(engine.deadline)
    }

    @Test
    fun reelsAndHomeFromAnotherTabSendTheUserToMessages() {
        val engine = newEngine()
        assertEquals(click, engine.onTabSelected(reels, 0, 0))
        assertEquals(Move.None, engine.onTabSelected(messages, 200, 200))
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 5_000, 5_000))
        assertEquals(click, engine.onTabSelected(home, 10_000, 10_000))
    }

    @Test
    fun eachSelectionIsSentTwiceAndActedOnOnce() {
        val engine = newEngine()
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_100))
        assertEquals(Move.None, engine.onTabSelected(reels, 1_003, 1_700))
        assertEquals(Move.None, engine.onTabSelected(reels, 1_150, 1_800))
    }

    // ---- Tapping a blocked tab again and again

    @Test
    fun aQuickTapOnReelsAfterMessagesCameUpIsSentBackLikeTheFirst() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_000))
        assertEquals(Move.None, engine.onTabSelected(messages, 1_150, 1_150))
        // Messages showed, so that redirect is over: a tap 300 ms after the first is a new one, not an echo of it.
        assertEquals(click, engine.onTabSelected(reels, 1_300, 1_300))
        assertEquals(Move.None, engine.onTabSelected(messages, 1_450, 1_450))
        assertEquals(click, engine.onTabSelected(reels, 1_600, 1_600))
        assertEquals(Tab.REELS, engine.currentTab)
    }

    @Test
    fun aQuickTapOnHomeAfterMessagesCameUpIsSentBackToo() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        // From Messages, Home is told from Back by the tap's click (D1): the redirect comes with it.
        assertEquals(Move.None, engine.onTabSelected(home, 1_000, 1_000))
        assertEquals(click, engine.onClicked(home, 1_100))
        assertEquals(Move.None, engine.onTabSelected(messages, 1_200, 1_200))
        assertEquals(Move.None, engine.onTabSelected(home, 1_250, 1_250))
        assertEquals(click, engine.onClicked(home, 1_350))
    }

    @Test
    fun theRedirectStillWaitsItsCooldownWhileMessagesHasNotShown() {
        val engine = newEngine()
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_000))
        // No Messages yet: what the host sees 300 ms later is the same redirect on its way.
        assertEquals(Move.None, engine.onProbe(Tab.REELS, 1_300))
        assertEquals(click, engine.onProbe(Tab.REELS, 1_500))
    }

    // ---- Reels reached all the same

    private val viewerPager = "com.instagram.android:id/clips_viewer_view_pager"

    /** The user is on the Reels tab although it is blocked: the redirect did not take. */
    private fun engineStuckOnReels(): Engine {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_000))
        return engine
    }

    @Test
    fun goingOnToAnotherReelOnTheReelsTabSendsTheUserToMessages() {
        val engine = engineStuckOnReels()
        assertEquals(click, engine.onPagerScrolled(viewerPager, 0, 1, 6, visible = true, now = 3_000))
        assertEquals(Tab.REELS, engine.currentTab)
    }

    @Test
    fun theFirstReelOfTheReelsTabIsNotAPageChange() {
        val engine = engineStuckOnReels()
        assertEquals(Move.None, engine.onPagerScrolled(viewerPager, 0, 0, 6, visible = true, now = 3_000))
        assertEquals(Move.None, engine.onPagerScrolled(viewerPager, -1, -1, -1, visible = true, now = 3_100))
    }

    @Test
    fun aHiddenReelsPagerIsLeftAlone() {
        val engine = engineStuckOnReels()
        assertEquals(Move.None, engine.onPagerScrolled(viewerPager, 0, 1, 6, visible = false, now = 3_000))
    }

    @Test
    fun scrollingTheReelsTabIsAllowedWhenItsRuleIsOff() {
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.REELS, false)
        engine.onTabSelected(reels, 1_000, 1_000)
        assertEquals(Move.None, engine.onPagerScrolled(viewerPager, 0, 1, 6, visible = true, now = 3_000))
    }

    @Test
    fun everySwipeOnTheReelsTabIsAnsweredAndNoneCountsAgainstTheBreaker() {
        val engine = engineStuckOnReels()
        var t = 3_000L
        repeat(8) {
            assertEquals(click, engine.onPagerScrolled(viewerPager, 0, 1, 6, visible = true, now = t))
            t += 500
        }
        assertFalse(engine.isPaused(t))
    }

    @Test
    fun theReelsTabIsStillScrollableAgainstNothingWhileTheBreakerIsPausedExceptByTheUsersSwipe() {
        val engine = newEngine()
        // Four selections that nobody's tap explains trip the breaker (no click ever follows them).
        var t = 0L
        repeat(4) {
            assertEquals(click, engine.onTabSelected(reels, t, t))
            engine.onTabSelected(messages, t + 150, t + 150)
            t += 700
        }
        assertTrue(engine.isPaused(t))
        // Paused, a bare selection is left alone ...
        assertEquals(Move.None, engine.onTabSelected(reels, t, t))
        // ... but the user going on to another reel is their own doing: sent to Messages all the same.
        assertEquals(click, engine.onPagerScrolled(viewerPager, 0, 1, 6, visible = true, now = t + 1_000))
        assertTrue(engine.isPaused(t + 1_000))
    }

    @Test
    fun theReloadOfTheReelsPagerRightAfterARedirectIsNotASwipe() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_000))
        engine.onTabSelected(messages, 1_150, 1_150)
        // The tab reloads its pager by itself while Messages shows.
        assertEquals(Move.None, engine.onPagerScrolled(viewerPager, 3, 0, 6, visible = true, now = 1_500))
        assertEquals(Move.None, engine.onPagerScrolled(viewerPager, 0, 1, 6, visible = true, now = 2_000))
    }

    @Test
    fun thingsThatAreNotTabsAreIgnored() {
        val engine = newEngine()
        assertEquals(Move.None, engine.onTabSelected(null, 0, 0))
        assertEquals(Move.None, engine.onTabSelected("android:id/text1", 10, 10))
        assertEquals(click, engine.onTabSelected(home, 20, 20))
    }

    @Test
    fun aTapOnHomeFromMessagesIsRedirectedAsSoonAsItsClickArrives() {
        val engine = newEngine()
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
        val engine = newEngine()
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
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        // Instagram restarts: the stale state says Messages, the selection arrives before the window event.
        assertEquals(Move.None, engine.onTabSelected(home, 5_000, 5_100))
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 5_200))
        assertNull(engine.deadline)
        assertEquals(Move.None, engine.onTick(5_350))
    }

    @Test
    fun aWindowEventJustBeforeTheDeadlineStillMeansLaunch() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onMainWindowShown(Tab.MESSAGES, 900))
        assertEquals(Move.None, engine.onTabSelected(home, 1_000, 1_000))
        assertEquals(click, engine.onTick(1_250))
    }

    @Test
    fun aWindowEventLongBeforeDoesNotHideARealBackPress() {
        val engine = newEngine()
        engine.onMainWindowShown(Tab.MESSAGES, 0)
        assertEquals(Move.None, engine.onTabSelected(home, 20_000, 20_000))
        assertEquals(Move.Leave, engine.onTick(20_250))
    }

    @Test
    fun theMainWindowReportsTheTabAtLaunchAndResume() {
        val engine = newEngine()
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 0))
        assertEquals(Move.None, engine.onMainWindowShown(Tab.MESSAGES, 5_000))
        assertEquals(Tab.MESSAGES, engine.currentTab)
        assertEquals(click, engine.onMainWindowShown(Tab.REELS, 20_000))
        assertEquals(Move.None, engine.onMainWindowShown(null, 30_000))
        assertNull(engine.currentTab)
    }

    @Test
    fun theLaunchRedirectAndTheSelectionEventAreOneAction() {
        val engine = newEngine()
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 0))
        assertEquals(Move.None, engine.onTabSelected(home, 50, 120))
    }

    @Test
    fun backFromSearchOrProfileLandsOnHomeAndGoesToMessages() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        assertEquals(click, engine.onTabSelected(home, 1_000, 1_000))
        engine.onTabSelected(messages, 1_200, 1_200)
        engine.onTabSelected(profile, 5_000, 5_000)
        assertEquals(click, engine.onTabSelected(home, 6_000, 6_000))
    }

    @Test
    fun whatOpensRightAfterATapOnAnExplorerCellIsClosed() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        assertTrue(engine.wantsClickSource(5_000))
        assertEquals(Move.None, engine.onClicked(cell, 10_000))
        assertEquals(Move.Back, engine.onOtherWindowShown(10_480))
        assertEquals(Move.None, engine.onOtherWindowShown(10_900))
    }

    @Test
    fun aTapOnTheGridWhoseSourceWasLostIsStillClosed() {
        // ENG-REE-15 on the A23: the click reached the service with no source, the long video 60 ms later.
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        assertEquals(Move.None, engine.onClicked(null, 29_323))
        assertEquals(Move.Back, engine.onOtherWindowShown(29_383))
    }

    @Test
    fun aClickWithoutSourceOnTheSearchScreenIsNotAGridTap() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        engine.onSearchField(true, 1_000)
        engine.onClicked(null, 10_000)
        assertEquals(Move.None, engine.onOtherWindowShown(10_300))
    }

    @Test
    fun theEnginesOwnClickOnTheSearchFieldIsNotAGridTap() {
        val engine = newEngine()
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 0, 0))
        engine.onClicked(null, 600)
        assertEquals(Move.None, engine.onOtherWindowShown(900))
    }

    @Test
    fun aClickWithoutSourceOutsideTheSearchTabIsNotAGridTap() {
        val engine = newEngine()
        engine.onTabSelected(profile, 0, 0)
        engine.onClicked(null, 10_000)
        assertEquals(Move.None, engine.onOtherWindowShown(10_300))
    }

    @Test
    fun aWindowThatOpensLongAfterAnExplorerTapIsLeftAlone() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        engine.onClicked(cell, 10_000)
        assertEquals(Move.None, engine.onOtherWindowShown(12_100))
    }

    @Test
    fun clicksOutsideTheSearchTabAreNotLookedAt() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertFalse(engine.wantsClickSource(5_000))
        assertEquals(Move.None, engine.onClicked(cell, 10_000))
        assertEquals(Move.None, engine.onOtherWindowShown(10_400))
    }

    @Test
    fun otherClicksInTheSearchTabDoNotCount() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        engine.onClicked("com.instagram.android:id/action_bar_search_edit_text", 10_000)
        assertEquals(Move.None, engine.onOtherWindowShown(10_300))
    }

    @Test
    fun aLoopAgainstInstagramEndsInAPauseThenResumes() {
        val engine = newEngine()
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
        val engine = newEngine()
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
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 1_000))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, 4, true, 2_000))
    }

    @Test
    fun goingOnToTheNextReelClosesTheViewer() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        engine.onPagerScrolled(pager, 0, 0, -1, true, 1_000)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 3, true, 5_000))
    }

    @Test
    fun strayEventsAfterTheBackAreIgnoredUntilAViewerOpensAgain() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 7, true, 5_000))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 7, true, 5_100))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 2, 2, 7, true, 6_500))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 7_000))
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 4, true, 9_000))
    }

    @Test
    fun aViewerThatSurvivedTheBackIsClosedAgainOnceTheGuardEnds() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 7, true, 5_000))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 7, true, 7_900))
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 7, true, 8_100))
    }

    @Test
    fun aViewerRestoredOnALaterPageIsClosed() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, -1, true, 5_000))
    }

    @Test
    fun theHiddenPagerOfTheReelsTabAndOtherPagersAreIgnored() {
        val engine = newEngine()
        engine.onTabSelected(profile, 0, 0)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 2, 2, 6, false, 1_000))
        assertEquals(Move.None, engine.onPagerScrolled("com.instagram.android:id/profile_viewpager", 2, 2, 4, true, 2_000))
        assertEquals(Move.None, engine.onPagerScrolled("com.instagram.android:id/swipeable_tab_view_pager", 3, 3, 5, true, 3_000))
        assertEquals(Move.None, engine.onPagerScrolled(null, 3, 3, 5, true, 4_000))
    }

    @Test
    fun onTheReelsTabThePagerIsLeftToTheTabRule() {
        val engine = newEngine()
        assertEquals(click, engine.onTabSelected(reels, 0, 0))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 6, true, 100))
    }

    @Test
    fun aReelThatOpensRightAfterATapOnAnExplorerCellIsClosed() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        engine.onClicked(cell, 10_000)
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 0, 0, -1, true, 10_300))
        // The click is used up: the next viewer is not the Explorer's.
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 20_000))
    }

    @Test
    fun aReelThatOpensLongAfterAnExplorerTapIsLeftAlone() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        engine.onClicked(cell, 10_000)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 12_500))
    }

    @Test
    fun aReelOpenedFromAProfileIsLeftAlone() {
        val engine = newEngine()
        engine.onTabSelected(profile, 0, 0)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 10_000))
    }

    @Test
    fun pagerClosuresShareTheBreaker() {
        val engine = newEngine()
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
        val engine = newEngine()
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 1_000, 1_000))
        assertEquals(Move.None, engine.onTabSelected(search, 1_030, 1_030))
    }

    @Test
    fun theSearchFieldIsClickedAgainOnLaterVisitsButNotRightAfterALaunch() {
        val engine = newEngine()
        assertEquals(Move.FocusSearch, engine.onMainWindowShown(Tab.SEARCH, 1_000))
        // The tab selection that Instagram reports just after the window is the same arrival.
        assertEquals(Move.None, engine.onTabSelected(search, 1_200, 1_200))
        assertEquals(Move.None, engine.onTabSelected(messages, 5_000, 5_000))
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 6_000, 6_000))
    }

    @Test
    fun tappingTheSearchTabAgainClicksTheFieldAgain() {
        val engine = newEngine()
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 1_000, 1_000))
        // The click that goes with the selection is the same arrival...
        assertEquals(Move.None, engine.onClicked(search, 1_050))
        // ...a later tap on the active tab is a new one (REC-07).
        assertEquals(Move.FocusSearch, engine.onClicked(search, 5_000))
    }

    @Test
    fun aSearchTabClickFromAnotherTabIsLeftToTheSelection() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onClicked(search, 100))
    }

    /** Four redirects that nobody asked for, 500 ms apart: the engine seems to run on its own. */
    private fun runAway(engine: Engine) {
        for (i in 0 until 4) engine.onTabSelected(reels, 1_000L + i * 500, 1_000L + i * 500)
    }

    @Test
    fun theSearchFieldIsLeftAloneWhileTheBreakerPausesTheEngine() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        runAway(engine)
        assertTrue(engine.isPaused(2_600))
        assertEquals(Move.None, engine.onTabSelected(search, 3_000, 3_000))
    }

    @Test
    fun theUserIsToldOnceWhenTheBreakerTrips() {
        val engine = newEngine()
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
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        for (i in 0 until 20) {
            assertEquals("tap $i", click, tabTap(engine, if (i % 2 == 0) reels else home, 1_000L + i * 450))
        }
        assertFalse(engine.isPaused(11_000))
        assertFalse(engine.takePauseNotice())
    }

    @Test
    fun swipingToTheBlockedTabsAsFastAsPossibleNeverTripsTheBreaker() {
        val engine = newEngine()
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
        val engine = newEngine()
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
        val engine = newEngine()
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
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.HOME, false)
        assertEquals(Move.None, engine.onTabSelected(home, 0, 0))
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_000))
        engine.rules = homeBlocked.with(Rule.REELS, false)
        assertEquals(Move.None, engine.onTabSelected(reels, 5_000, 5_000))
        assertEquals(Move.None, engine.onMainWindowShown(Tab.REELS, 6_000))
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 7_000))
    }

    @Test
    fun withoutTheOneReelRuleTheViewerMayScroll() {
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.ONE_REEL, false)
        engine.onTabSelected(messages, 0, 0)
        engine.onPagerScrolled(pager, 0, 0, -1, true, 1_000)
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 3, true, 5_000))
    }

    @Test
    fun withoutTheExplorerRuleItsCellsOpenWhateverTheyOpen() {
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.EXPLORER, false)
        engine.onTabSelected(search, 0, 0)
        engine.onClicked(cell, 10_000)
        assertEquals(Move.None, engine.onOtherWindowShown(10_400))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 10_500))
    }

    @Test
    fun withoutTheSearchRuleTheFieldIsNotClicked() {
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.SEARCH_FIELD, false)
        assertEquals(Move.None, engine.onTabSelected(search, 0, 0))
        assertEquals(Move.None, engine.onClicked(search, 5_000))
        assertEquals(Move.None, engine.onMainWindowShown(Tab.SEARCH, 9_000))
    }

    @Test
    fun withoutTheBackRuleBackFromMessagesStaysOnMessages() {
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.BACK_EXIT, false)
        engine.onTabSelected(messages, 0, 0)
        // Back selects Home with no click: nothing waits, the user is sent straight back to Messages.
        assertEquals(click, engine.onTabSelected(home, 1_000, 1_000))
        assertNull(engine.deadline)
    }

    // ---- Launch: the engine asks for the selected tab until Messages shows (the host asks every 100 ms).

    @Test
    fun aLaunchOnAnotherTabSendsTheUserToMessagesAndKeepsAskingUntilMessagesShows() {
        val engine = newEngine()
        assertEquals(click, engine.onMainWindowShown(Tab.SEARCH, 0, quiet = true))
        assertTrue(engine.isProbing(100))
        // The click was not taken yet: the next looks do not click again before the cooldown ends.
        assertEquals(Move.None, engine.onProbe(Tab.SEARCH, 100))
        assertEquals(Move.None, engine.onProbe(Tab.SEARCH, 300))
        assertEquals(click, engine.onProbe(Tab.SEARCH, 500))
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 700))
        assertFalse(engine.isProbing(800))
        assertEquals(Move.None, engine.onProbe(Tab.SEARCH, 900))
    }

    @Test
    fun aLaunchWithoutTabBarWaitsForTheBarAndThenRedirects() {
        val engine = newEngine()
        assertEquals(Move.None, engine.onMainWindowShown(null, 0, quiet = true))
        for (t in 100L..1_000L step 100) assertEquals(Move.None, engine.onProbe(null, t))
        assertTrue(engine.isProbing(1_000))
        assertEquals(click, engine.onProbe(Tab.HOME, 1_100))
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 1_300))
        assertFalse(engine.isProbing(1_400))
    }

    @Test
    fun aLaunchOnATabBarWithNoTabSelectedClicksMessagesAfterAShortWait() {
        // ENG-DEM-01 on the A23 (build 31): the feed shows, the bar is there and no tab is selected, for
        // over 13 s; no selection event ever comes.
        val engine = newEngine()
        assertEquals(Move.None, engine.onMainWindowShown(null, 0, quiet = true, barShown = true))
        for (t in 100L..400L step 100) assertEquals(Move.None, engine.onProbe(null, t, barShown = true))
        assertEquals(click, engine.onProbe(null, 500, barShown = true))
        // The click may not have taken: it is repeated after the cooldown, not before.
        assertEquals(Move.None, engine.onProbe(null, 600, barShown = true))
        assertEquals(click, engine.onProbe(null, 900, barShown = true))
        assertEquals(Move.None, engine.onTabSelected(messages, 1_000, 1_000))
        assertFalse(engine.isProbing(1_100))
        assertEquals(Move.None, engine.onProbe(null, 1_400, barShown = true))
    }

    @Test
    fun aTabBarThatAppearsBeforeTheWaitIsOverIsNotClickedBlindly() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0, quiet = true, barShown = true)
        assertEquals(Move.None, engine.onProbe(null, 300, barShown = true))
        // Home gets selected on its own: the usual redirect, not a blind click.
        assertEquals(click, engine.onProbe(Tab.HOME, 400))
    }

    @Test
    fun noTabBarMeansNoBlindClick() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0, quiet = true, barShown = false)
        for (t in 100L..3_000L step 100) assertEquals(Move.None, engine.onProbe(null, t, barShown = false))
        // A bar that comes and goes starts the wait again.
        assertEquals(Move.None, engine.onProbe(null, 3_100, barShown = true))
        assertEquals(Move.None, engine.onProbe(null, 3_300, barShown = false))
        assertEquals(Move.None, engine.onProbe(null, 3_400, barShown = true))
        assertEquals(Move.None, engine.onProbe(null, 3_800, barShown = true))
        assertEquals(click, engine.onProbe(null, 3_900, barShown = true))
    }

    @Test
    fun blindClicksAreFewAndOnlyDuringALaunch() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0, quiet = true, barShown = true)
        var clicks = 0
        for (t in 100L..7_900L step 100) if (engine.onProbe(null, t, barShown = true) == click) clicks++
        assertEquals(5, clicks)
        // A main window that is not a launch is left alone, whatever the bar shows.
        val other = newEngine()
        assertEquals(Move.None, other.onMainWindowShown(null, 0, quiet = false, barShown = true))
        assertEquals(Move.None, other.onProbe(null, 2_000, barShown = true))
    }

    @Test
    fun theLaunchGivesUpAfterEightSeconds() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0, quiet = true)
        assertTrue(engine.isProbing(7_900))
        assertFalse(engine.isProbing(8_000))
        assertEquals(Move.None, engine.onProbe(Tab.PROFILE, 8_100))
    }

    @Test
    fun aMainWindowInTheMiddleOfNavigationIsNotALaunch() {
        val engine = newEngine()
        assertEquals(Move.None, engine.onMainWindowShown(Tab.PROFILE, 0, quiet = false))
        assertFalse(engine.isProbing(100))
        assertEquals(Move.FocusSearch, engine.onMainWindowShown(Tab.SEARCH, 5_000, quiet = false))
    }

    @Test
    fun returningFromAnotherInstagramWindowIsNotALaunchEvenAfterALongSilence() {
        val engine = newEngine()
        engine.onOtherWindowShown(0)
        assertEquals(Move.None, engine.onMainWindowShown(Tab.PROFILE, 60_000, quiet = true))
        assertFalse(engine.takeLaunchStarted())
    }

    // ---- Back from another window: Instagram sends no tab selection, so the tab is read again

    @Test
    fun aStaleReadOfTheTabAfterAnotherWindowIsCorrectedByTheLooksThatFollow() {
        val engine = Engine()
        engine.rules = BlockingRules()
        engine.onTabSelected(messages, 0, 0)
        engine.onOtherWindowShown(10_000)
        // Back from a conversation that landed on Home: the bar still says Messages at the first look.
        assertEquals(Move.None, engine.onMainWindowShown(Tab.MESSAGES, 20_000))
        assertTrue(engine.isProbing(20_050))
        assertFalse(engine.wantsFeedMoves())
        assertEquals(Move.None, engine.onProbe(Tab.HOME, 20_100))
        assertEquals(Tab.HOME, engine.currentTab)
        assertTrue(engine.wantsFeedMoves())
        assertTrue(engine.wantsFeedScroll(20_200))
    }

    @Test
    fun aHomeFoundAfterAnotherWindowIsSentAwayWhenHomeIsBlocked() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        engine.onOtherWindowShown(10_000)
        assertEquals(Move.None, engine.onMainWindowShown(Tab.MESSAGES, 20_000))
        assertEquals(click, engine.onProbe(Tab.HOME, 20_100))
    }

    @Test
    fun theLooksAfterAnotherWindowEndOnceTwoInARowAgree() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        engine.onOtherWindowShown(10_000)
        engine.onMainWindowShown(Tab.MESSAGES, 20_000)
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 20_100))
        assertTrue(engine.isProbing(20_150))
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 20_200))
        assertFalse(engine.isProbing(20_250))
    }

    @Test
    fun theLooksAfterAnotherWindowEndAtTheirTimeAndSayNothingMore() {
        val engine = Engine(settleMs = 800)
        engine.rules = BlockingRules()
        engine.onTabSelected(messages, 0, 0)
        engine.onOtherWindowShown(10_000)
        engine.onMainWindowShown(Tab.MESSAGES, 20_000)
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 20_100))
        // The bar goes blank: the agreement starts over, and time runs out before a second one.
        assertEquals(Move.None, engine.onProbe(null, 20_200, barShown = true))
        assertEquals(Move.None, engine.onProbe(null, 20_500, barShown = true))
        assertTrue(engine.isProbing(20_700))
        assertFalse(engine.isProbing(20_800))
        assertEquals(Move.None, engine.onProbe(Tab.HOME, 20_900))
        assertEquals(Tab.MESSAGES, engine.currentTab)
    }

    @Test
    fun aMainWindowThatDoesNotFollowAnotherWindowIsNotLookedAtAgain() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onMainWindowShown(Tab.MESSAGES, 20_000))
        assertFalse(engine.isProbing(20_050))
    }

    @Test
    fun anotherWindowOrATabSelectionCancelsTheLooksAfterAnotherWindow() {
        val engine = Engine()
        engine.rules = BlockingRules()
        engine.onOtherWindowShown(10_000)
        engine.onMainWindowShown(Tab.MESSAGES, 20_000)
        engine.onOtherWindowShown(20_200)
        assertFalse(engine.isProbing(20_250))
        engine.onMainWindowShown(Tab.MESSAGES, 30_000)
        assertTrue(engine.isProbing(30_050))
        // Instagram's own selection event is not second-guessed by a late look.
        engine.onTabSelected(home, 30_100, 30_100)
        assertFalse(engine.isProbing(30_150))
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 30_200))
        assertEquals(Tab.HOME, engine.currentTab)
    }

    // ---- A tab bar with no tab selected: the marker is the proof that Home is showing

    private fun engineWithUnknownTab(): Engine {
        val engine = Engine()
        engine.rules = BlockingRules()
        assertEquals(Move.None, engine.onMainWindowShown(null, 0, barShown = true))
        assertEquals(Move.None, engine.onProbe(null, 2_500, barShown = true))
        assertNull(engine.currentTab)
        return engine
    }

    @Test
    fun theMarkerSeenWhileTheTabIsUnknownTellsThatHomeIsShowing() {
        val engine = engineWithUnknownTab()
        assertFalse(engine.wantsFeedMoves())
        assertTrue(engine.wantsFeedScroll(3_000))
        assertEquals(Move.None, engine.onFeedScrolled(1_900, 1_150, 3_000))
        assertEquals(Tab.HOME, engine.currentTab)
        assertTrue(engine.wantsFeedMoves())
    }

    @Test
    fun theMarkerSeenAboveTheLimitWhileTheTabIsUnknownRefreshesHome() {
        val engine = engineWithUnknownTab()
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(900, 1_150, 3_000))
        assertEquals(Tab.HOME, engine.currentTab)
    }

    @Test
    fun whileTheTabIsUnknownTheMarkerIsLookedForOnceASecondAtMost() {
        val engine = engineWithUnknownTab()
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 3_000))
        assertFalse(engine.wantsFeedScroll(3_500))
        assertTrue(engine.wantsFeedScroll(4_000))
        assertNull(engine.currentTab)
    }

    @Test
    fun anUnknownTabIsNotLookedIntoWhenHomeIsNotConsultableAndLimited() {
        val blocked = newEngine()
        blocked.onMainWindowShown(null, 0, barShown = true)
        blocked.onProbe(null, 2_500, barShown = true)
        assertFalse(blocked.wantsFeedScroll(3_000))
        val unlimited = Engine()
        unlimited.rules = BlockingRules().with(Rule.HOME_LIMIT, false)
        unlimited.onMainWindowShown(null, 0, barShown = true)
        unlimited.onProbe(null, 2_500, barShown = true)
        assertFalse(unlimited.wantsFeedScroll(3_000))
    }

    @Test
    fun withoutTheLaunchRuleOnlyBlockedTabsAreRedirected() {
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.LAUNCH, false)
        assertEquals(Move.None, engine.onMainWindowShown(Tab.PROFILE, 0, quiet = true))
        assertFalse(engine.isProbing(100))
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 5_000, quiet = true))
    }

    @Test
    fun aTapOnSearchOrProfileDuringALaunchEndsIt() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0, quiet = true)
        assertEquals(Move.FocusSearch, engine.onTabSelected(search, 400, 400))
        // Selected a moment ago, not yet clicked: the launch waits for the click that proves a finger.
        assertEquals(Move.None, engine.onProbe(Tab.SEARCH, 500))
        engine.onClicked(search, 550)
        assertFalse(engine.isProbing(600))
        assertEquals(Move.None, engine.onProbe(Tab.SEARCH, 1_500))
    }

    @Test
    fun aSelectionOfSearchOrProfileThatNoTapFollowsIsSentToMessagesAfterAShortWait() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0, quiet = true)
        engine.onTabSelected(profile, 400, 400)
        assertEquals(Move.None, engine.onProbe(Tab.PROFILE, 900))
        assertEquals(click, engine.onProbe(Tab.PROFILE, 1_300))
    }

    @Test
    fun aHomeThatInstagramShowsLateAfterALaunchIsRedirectedNotAnExit() {
        val engine = newEngine()
        engine.onMainWindowShown(Tab.MESSAGES, 0, quiet = true)
        engine.onTabSelected(messages, 100, 100)
        // Instagram flips to Home by itself 1.8 s after the launch: no click follows it.
        assertEquals(Move.None, engine.onTabSelected(home, 1_900, 1_900))
        assertEquals(click, engine.onTick(2_150))
        // Long after, the same sequence is a Back press.
        engine.onTabSelected(messages, 20_000, 20_000)
        assertEquals(Move.None, engine.onTabSelected(home, 30_000, 30_000))
        assertEquals(Move.Leave, engine.onTick(30_250))
    }

    @Test
    fun aColdStartThroughAnotherWindowIsALaunchToo() {
        val engine = newEngine()
        // The launcher activity comes first, the main window 300 ms later (not quiet any more).
        assertEquals(Move.None, engine.onOtherWindowShown(0, quiet = true))
        assertTrue(engine.takeLaunchStarted())
        assertFalse(engine.takeLaunchStarted())
        assertEquals(Move.None, engine.onMainWindowShown(null, 300, quiet = false))
        assertTrue(engine.isProbing(400))
        assertEquals(Move.None, engine.onProbe(null, 700))
        assertEquals(click, engine.onProbe(Tab.HOME, 900))
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 1_300))
        assertEquals(LaunchResult(LaunchOutcome.MESSAGES, 1_300), engine.takeLaunchResult())
        assertNull(engine.takeLaunchResult())
    }

    @Test
    fun anotherWindowDuringALaunchDoesNotEndIt() {
        val engine = newEngine()
        engine.onOtherWindowShown(0, quiet = true)
        engine.onOtherWindowShown(500)
        assertTrue(engine.isProbing(1_000))
    }

    @Test
    fun aLaunchThatNeverReachesMessagesReportsTheTimeout() {
        val engine = newEngine()
        engine.onMainWindowShown(Tab.PROFILE, 0, quiet = true)
        assertEquals(Move.None, engine.onProbe(null, 8_000))
        assertEquals(LaunchResult(LaunchOutcome.TIMEOUT, 8_000), engine.takeLaunchResult())
        assertFalse(engine.isProbing(8_100))
    }

    @Test
    fun aLaunchEndedByATapReportsTheUsersChoice() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0, quiet = true)
        engine.onClicked(profile, 700)
        assertEquals(LaunchResult(LaunchOutcome.USER, 700), engine.takeLaunchResult())
    }

    @Test
    fun aMainWindowWithoutTabBarIsWatchedForAShortWhileEvenWithoutALaunch() {
        val engine = newEngine()
        assertEquals(Move.None, engine.onMainWindowShown(null, 0))
        assertTrue(engine.isProbing(100))
        assertEquals(Move.None, engine.onProbe(null, 100))
        assertEquals(click, engine.onProbe(Tab.HOME, 600))
        // The redirect is looked at for a moment: once Messages shows, the looking stops.
        assertTrue(engine.isProbing(700))
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 700))
        assertFalse(engine.isProbing(800))
        assertNull(engine.takeLaunchResult())
    }

    @Test
    fun theWatchForTheTabBarGivesUpAfterTwoSeconds() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0)
        assertTrue(engine.isProbing(1_900))
        assertFalse(engine.isProbing(2_000))
        assertEquals(Move.None, engine.onProbe(Tab.HOME, 2_100))
    }

    @Test
    fun theWatchedTabBarOnSearchGetsItsFieldClickedAndAllowedTabsAreLeftAlone() {
        val engine = newEngine()
        engine.onMainWindowShown(null, 0)
        assertEquals(Move.FocusSearch, engine.onProbe(Tab.SEARCH, 300))
        engine.onMainWindowShown(null, 5_000)
        assertEquals(Move.None, engine.onProbe(Tab.PROFILE, 5_300))
    }

    // ---- Spamming the Reels button: the reload of the Reels tab is not a viewer.

    @Test
    fun theReloadOfTheReelsTabRightAfterARedirectIsIgnored() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(click, engine.onTabSelected(reels, 1_000, 1_000))
        engine.onTabSelected(messages, 1_200, 1_200)
        // The Reels pager reloads while Messages is already selected: a page change would close a "viewer".
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 1_400))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 7, true, 1_900))
        assertEquals(Move.None, engine.onPagerScrolled(pager, 2, 2, 7, true, 3_400))
        // Much later, a reel opened from a message is watched once, as ever.
        assertEquals(Move.None, engine.onPagerScrolled(pager, 0, 0, -1, true, 9_000))
        assertEquals(Move.Back, engine.onPagerScrolled(pager, 1, 1, 7, true, 12_000))
    }

    @Test
    fun spammingTheReelsTabNeverClosesAnything() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        for (i in 0 until 12) {
            val t = 1_000L + i * 450
            assertEquals(click, tabTap(engine, reels, t))
            engine.onTabSelected(messages, t + 150, t + 150)
            assertEquals(Move.None, engine.onPagerScrolled(pager, 1, 1, 7, true, t + 300))
        }
        assertFalse(engine.isPaused(7_000))
    }

    // ---- Back from the search screen.

    @Test
    fun theFocusLeavingTheSearchFieldSendsTheUserToMessages() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        assertTrue(engine.wantsSearchFieldEvents())
        assertEquals(Move.None, engine.onSearchField(focused = true, now = 400))
        // Typing keeps the focus: nothing happens.
        assertEquals(Move.None, engine.onSearchField(focused = true, now = 3_000))
        assertEquals(click, engine.onSearchField(focused = false, now = 8_000))
        // Only once.
        assertEquals(Move.None, engine.onSearchField(focused = false, now = 8_100))
    }

    @Test
    fun anUnfocusedFieldNeverSeenFocusedIsLeftAlone() {
        val engine = newEngine()
        engine.onTabSelected(search, 0, 0)
        assertEquals(Move.None, engine.onSearchField(focused = false, now = 500))
    }

    @Test
    fun theSearchFieldIsOnlyWatchedOnTheSearchTab() {
        val engine = newEngine()
        engine.onTabSelected(messages, 0, 0)
        assertFalse(engine.wantsSearchFieldEvents())
        assertEquals(Move.None, engine.onSearchField(focused = true, now = 100))
        assertEquals(Move.None, engine.onSearchField(focused = false, now = 5_000))
        // Leaving the Search tab forgets the screen.
        engine.onTabSelected(search, 6_000, 6_000)
        engine.onSearchField(focused = true, now = 6_400)
        engine.onTabSelected(profile, 7_000, 7_000)
        engine.onTabSelected(search, 8_000, 8_000)
        assertEquals(Move.None, engine.onSearchField(focused = false, now = 8_500))
    }

    @Test
    fun withoutTheSearchBackRuleTheFocusIsNotWatched() {
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.SEARCH_BACK, false)
        engine.onTabSelected(search, 0, 0)
        assertFalse(engine.wantsSearchFieldEvents())
        engine.onSearchField(focused = true, now = 400)
        assertEquals(Move.None, engine.onSearchField(focused = false, now = 8_000))
    }

    @Test
    fun leavingTheSearchScreenDoesNotCountForTheBreaker() {
        val engine = newEngine()
        for (i in 0 until 10) {
            val t = i * 10_000L
            engine.onTabSelected(search, t, t)
            engine.onSearchField(focused = true, now = t + 400)
            assertEquals(click, engine.onSearchField(focused = false, now = t + 4_000))
            engine.onTabSelected(messages, t + 4_200, t + 4_200)
        }
        assertFalse(engine.isPaused(100_000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun theTargetMustBeAnAllowedTab() {
        Engine(target = Tab.HOME)
    }

    @Test
    fun aRedirectThatDidNotTakeIsRepeatedUntilMessagesShows() {
        val engine = newEngine()
        // The tab bar shows Home when the main window opens; the first click is lost.
        assertEquals(click, engine.onMainWindowShown(Tab.HOME, 0))
        assertTrue(engine.isProbing(100))
        // Inside the cooldown nothing is clicked twice...
        assertEquals(Move.None, engine.onProbe(Tab.HOME, 100))
        assertEquals(Move.None, engine.onProbe(Tab.HOME, 300))
        // ...after it, Home still showing means the click did not take.
        assertEquals(click, engine.onProbe(Tab.HOME, 500))
        assertEquals(Move.None, engine.onProbe(Tab.MESSAGES, 600))
        assertFalse(engine.isProbing(700))
    }

    @Test
    fun theRepeatsOfARedirectStopAfterTwoAndAHalfSeconds() {
        val engine = newEngine()
        engine.onMainWindowShown(Tab.REELS, 0)
        assertTrue(engine.isProbing(2_400))
        assertFalse(engine.isProbing(2_500))
        assertEquals(Move.None, engine.onProbe(Tab.REELS, 2_600))
    }

    @Test
    fun aRepeatedRedirectLeavesAnAllowedTabAlone() {
        val engine = newEngine()
        engine.onMainWindowShown(Tab.HOME, 0)
        // The user was quicker than the probe and chose Search.
        assertEquals(Move.None, engine.onProbe(Tab.SEARCH, 200))
        assertFalse(engine.isProbing(300))
        assertEquals(Tab.SEARCH, engine.currentTab)
    }

    @Test
    fun aRepeatedRedirectWaitsWhileABackPressIsBeingToldFromATap() {
        val engine = newEngine()
        engine.onMainWindowShown(Tab.HOME, 0)
        engine.onTabSelected(messages, 100, 100)
        // Back from the Messages root: Home shows with no click, and the engine waits for a click.
        assertEquals(Move.None, engine.onTabSelected(home, 2_000, 2_000))
        assertEquals(Move.None, engine.onProbe(Tab.HOME, 2_100))
    }

    @Test
    fun aTabSelectionClearsTheMemoryOfAnotherWindowSoTheNextOpeningIsALaunch() {
        val engine = newEngine()
        engine.onOtherWindowShown(0)
        engine.onTabSelected(profile, 1_000, 1_000)
        // Left Instagram on the Profile tab, came back after a silence.
        assertEquals(click, engine.onMainWindowShown(Tab.PROFILE, 60_000, quiet = true))
    }

    @Test
    fun aMainWindowThatFollowsAnotherWindowIsNotAnOpeningEvenAfterASilence() {
        val engine = newEngine()
        engine.onOtherWindowShown(0)
        assertEquals(Move.None, engine.onMainWindowShown(Tab.PROFILE, 60_000, quiet = true))
        assertFalse(engine.takeLaunchStarted())
    }

    @Test
    fun homeCanBeConsultedOnceItsRuleIsSwitchedOff() {
        val engine = newEngine()
        engine.rules = homeBlocked.with(Rule.HOME, false)
        engine.onTabSelected(search, 0, 0)
        assertEquals(Move.None, engine.onTabSelected(home, 5_000, 5_000))
        assertEquals(Tab.HOME, engine.currentTab)
        assertEquals(Move.None, engine.onMainWindowShown(Tab.HOME, 9_000))
        // Reels is still sent away.
        assertEquals(click, engine.onTabSelected(reels, 12_000, 12_000))
    }

    @Test
    fun withTheDefaultRulesHomeIsConsultableAndTheFeedIsLimited() {
        val engine = Engine()
        assertTrue(engine.rules.homeLimited)
        engine.onTabSelected(search, 0, 0)
        assertEquals(Move.None, engine.onTabSelected(home, 5_000, 5_000))
        assertEquals(Tab.HOME, engine.currentTab)
        // Reels is still sent away.
        assertEquals(click, engine.onTabSelected(reels, 12_000, 12_000))
    }

    @Test
    fun withTheDefaultRulesInstagramStillOpensOnMessagesWhateverItWasLeftOn() {
        assertEquals(click, Engine().onMainWindowShown(Tab.HOME, 0, quiet = true))
        assertEquals(click, Engine().onMainWindowShown(Tab.SEARCH, 0, quiet = true))
    }

    @Test
    fun aTapOnHomeFromMessagesIsLeftAloneWhenHomeIsConsultable() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onTabSelected(home, 1_000, 1_100))
        assertEquals(1_350L, engine.deadline)
        assertEquals(Move.None, engine.onClicked(home, 1_150))
        assertNull(engine.deadline)
        assertEquals(Move.None, engine.onTick(1_400))
    }

    @Test
    fun backFromTheMessagesRootStillLeavesInstagramWhenHomeIsConsultable() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(messages, 0, 0)
        assertEquals(Move.None, engine.onTabSelected(home, 20_000, 20_100))
        assertEquals(Move.Leave, engine.onTick(20_350))
    }

    @Test
    fun aViewerOpenedFromAConsultableHomeIsWatchedOnce() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        assertEquals(Move.None, engine.onPagerScrolled("clips_viewer_view_pager", 0, 0, -1, true, 1_000))
        assertEquals(Move.Back, engine.onPagerScrolled("clips_viewer_view_pager", 0, 1, 8, true, 3_000))
    }

    @Test
    fun theHomeFeedIsLookedAtOnlyWhileHomeIsConsultableAndLimited() {
        val engine = newEngine()
        // Blocked Home: nothing to watch.
        engine.onTabSelected(home, 0, 0)
        assertFalse(engine.wantsFeedScroll(10_000))
        engine.rules = BlockingRules()
        assertTrue(engine.wantsFeedScroll(10_000))
        engine.rules = BlockingRules().with(Rule.HOME_LIMIT, false)
        assertFalse(engine.wantsFeedScroll(10_000))
        // Another tab shown: nothing to watch either.
        engine.rules = BlockingRules()
        engine.onTabSelected(messages, 11_000, 11_000)
        assertFalse(engine.wantsFeedScroll(12_000))
    }

    @Test
    fun theHomeTabIsRefreshedOnceTheMarkerRisesAboveTheLimit() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_200, 1_000))
        assertEquals(Move.None, engine.onFeedScrolled(1_900, 1_200, 1_400))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(1_100, 1_200, 1_800))
        // Looked at at most every 300 ms, refreshed at most every 2 s (the refresh needs time to bring the feed up).
        assertFalse(engine.wantsFeedScroll(1_900))
        assertTrue(engine.wantsFeedScroll(2_100))
        assertEquals(Move.None, engine.onFeedScrolled(600, 1_200, 2_100))
        assertEquals(Move.None, engine.onFeedScrolled(600, 1_200, 3_700))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(600, 1_200, 3_900))
    }

    @Test
    fun theFeedIsRefreshedOnceItIsPastTheMarkerEvenIfTheMarkerWasLostFromSight() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        // Items 4 to 8 show and the marker comes in at the bottom of the screen: it is no later than item 8.
        assertEquals(Move.None, engine.onFeedMoved(4, 8, 37, 900))
        assertEquals(Move.None, engine.onFeedScrolled(2_050, 1_150, 1_000))
        assertEquals(8, engine.markerBound)
        // A fling carries it off the top before the next look: no marker to see, but the first item
        // showing is soon later than the marker can be.
        assertEquals(Move.None, engine.onFeedMoved(6, 10, 37, 1_100))
        assertEquals(Move.None, engine.onFeedMoved(8, 12, 37, 1_200))
        assertEquals(Move.RefreshFeed, engine.onFeedMoved(9, 13, 37, 1_300))
        // The refresh forgets the bound: the scrolls that follow do not ask for another one.
        assertEquals(-1, engine.markerBound)
        assertEquals(Move.None, engine.onFeedMoved(10, 14, 37, 1_400))
        assertEquals(Move.None, engine.onFeedMoved(2, 6, 37, 1_600))
    }

    @Test
    fun theFeedIsNotRefreshedPastAMarkerThatWasNeverSeen() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        for (first in 0..40) assertEquals(Move.None, engine.onFeedMoved(first, first + 4, 60, 1_000L + first * 100))
        // A marker seen before any index was known teaches nothing either.
        val fresh = newEngine()
        fresh.rules = BlockingRules()
        fresh.onTabSelected(home, 0, 0)
        assertEquals(Move.None, fresh.onFeedScrolled(2_000, 1_150, 1_000))
        assertEquals(-1, fresh.markerBound)
        assertEquals(Move.None, fresh.onFeedMoved(30, 34, 60, 1_100))
    }

    @Test
    fun aMarkerSeenWhileTheFeedIsBeingRefreshedTeachesNothing() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        assertEquals(Move.None, engine.onFeedMoved(6, 10, 37, 900))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(900, 1_150, 1_000))
        // The feed travels up under the refresh and the marker goes by on its way down.
        assertEquals(Move.None, engine.onFeedMoved(4, 9, 37, 1_300))
        assertEquals(Move.None, engine.onFeedScrolled(1_900, 1_150, 1_400))
        assertEquals(-1, engine.markerBound)
        // Once the refresh is over a marker seen counts again.
        assertEquals(Move.None, engine.onFeedMoved(4, 8, 37, 3_100))
        assertEquals(Move.None, engine.onFeedScrolled(1_900, 1_150, 3_200))
        assertEquals(8, engine.markerBound)
    }

    @Test
    fun whatWasLearntAboutTheMarkerIsForgottenWhenTheFeedIsReplacedOrTooOld() {
        val engine = Engine(markerMemoryMs = 10_000)
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        engine.onFeedMoved(4, 8, 37, 900)
        engine.onFeedScrolled(2_050, 1_150, 1_000)
        assertEquals(8, engine.markerBound)
        // The feed was reloaded: a shorter list, so the index no longer means anything.
        assertEquals(Move.None, engine.onFeedMoved(0, 4, 7, 2_000))
        assertEquals(-1, engine.markerBound)
        assertEquals(Move.None, engine.onFeedMoved(9, 13, 37, 2_100))

        // The same, by age: nothing is refreshed on a bound that old.
        engine.onFeedMoved(4, 8, 37, 3_000)
        engine.onFeedScrolled(2_050, 1_150, 3_100)
        assertEquals(8, engine.markerBound)
        assertEquals(Move.None, engine.onFeedMoved(9, 13, 37, 20_000))
        assertEquals(-1, engine.markerBound)
    }

    @Test
    fun theTightestBoundSeenIsKept() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        engine.onFeedMoved(4, 8, 37, 900)
        engine.onFeedScrolled(2_050, 1_150, 1_000)
        // Later looks see more items below the marker: they loosen nothing.
        engine.onFeedMoved(6, 11, 37, 1_300)
        engine.onFeedScrolled(1_500, 1_150, 1_400)
        assertEquals(8, engine.markerBound)
        assertEquals(Move.None, engine.onFeedMoved(8, 12, 37, 1_500))
        assertEquals(Move.RefreshFeed, engine.onFeedMoved(9, 13, 37, 1_600))
    }

    @Test
    fun theFeedIndexesAreWatchedOnlyWhileHomeIsConsultableAndLimited() {
        val engine = newEngine()
        engine.onTabSelected(home, 0, 0)
        assertFalse(engine.wantsFeedMoves())
        engine.rules = BlockingRules()
        assertTrue(engine.wantsFeedMoves())
        engine.rules = BlockingRules().with(Rule.HOME_LIMIT, false)
        assertFalse(engine.wantsFeedMoves())
        engine.rules = BlockingRules()
        engine.onTabSelected(messages, 11_000, 11_000)
        assertFalse(engine.wantsFeedMoves())
    }

    @Test
    fun theRefreshPastTheMarkerIsNotCountedAgainstTheBreaker() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        var at = 1_000L
        repeat(8) {
            engine.onFeedMoved(4, 8, 37, at)
            engine.onFeedScrolled(2_050, 1_150, at + 10)
            assertEquals(Move.RefreshFeed, engine.onFeedMoved(9, 13, 37, at + 20))
            at += 12_000
        }
        assertFalse(engine.isPaused(at))
    }

    @Test
    fun theFeedLimitIsNotCountedAgainstTheBreaker() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        var at = 1_000L
        repeat(8) {
            assertEquals(Move.RefreshFeed, engine.onFeedScrolled(100, 1_200, at))
            at += 12_000
        }
        assertFalse(engine.isPaused(at))
    }

    // ---- Suggestions and Reels in the Home feed (D13)

    private val guarded = BlockingRules().with(Rule.HOME_SUGGESTIONS, true)

    private fun engineOnGuardedHome(rules: BlockingRules = guarded): Engine {
        val engine = Engine()
        engine.rules = rules
        engine.onTabSelected(home, 0, 0)
        return engine
    }

    @Test
    fun theSuggestionsGuardIsOffByDefaultAndTheFeedIsNotLookedAtForIt() {
        val engine = Engine()
        engine.onTabSelected(home, 0, 0)
        assertFalse(engine.looksForSuggestions)
        assertTrue(engine.looksForMarker)
        // Even if the host passed a signal, nothing happens while the rule is off.
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 6_000, FeedSuggestion.REELS_SHELF))
    }

    @Test
    fun aSuggestedPostShowingSendsTheFeedBackToItsTop() {
        val engine = engineOnGuardedHome()
        assertTrue(engine.looksForSuggestions)
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.SUGGESTED_POST))
    }

    @Test
    fun aStripOfReelsInTheFeedSendsItBackToItsTopToo() {
        val engine = engineOnGuardedHome()
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.REELS_SHELF))
    }

    @Test
    fun aFeedWithNoSuggestionInSightIsLeftAlone() {
        val engine = engineOnGuardedHome()
        var at = 1_000L
        repeat(10) {
            assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, at, null))
            at += 400
        }
    }

    @Test
    fun theSuggestionsAreLookedForOnlyOnTheHomeTab() {
        val engine = engineOnGuardedHome()
        engine.onTabSelected(profile, 5_000, 5_000)
        // A « Suivre » button on a profile page proves nothing about the feed.
        assertFalse(engine.wantsFeedScroll(10_000))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 10_000, FeedSuggestion.SUGGESTED_POST))
        engine.onTabSelected(search, 11_000, 11_000)
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 12_000, FeedSuggestion.REELS_SHELF))
    }

    @Test
    fun withHomeBlockedThereIsNoFeedToGuard() {
        val engine = Engine()
        engine.rules = guarded.with(Rule.HOME, true)
        assertFalse(engine.looksForSuggestions)
        assertFalse(engine.looksForMarker)
        engine.onTabSelected(home, 0, 0)
        assertFalse(engine.wantsFeedScroll(10_000))
    }

    @Test
    fun theSuggestionsGuardWorksWithTheLimitAtTheMarkerSwitchedOff() {
        val engine = engineOnGuardedHome(guarded.with(Rule.HOME_LIMIT, false))
        assertFalse(engine.looksForMarker)
        assertTrue(engine.looksForSuggestions)
        assertTrue(engine.wantsFeedScroll(3_000))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.SUGGESTED_POST))
        // The index net is the limit's: it stays quiet without it.
        assertFalse(engine.wantsFeedMoves())
    }

    @Test
    fun whileTheTabIsUnknownASuggestionProvesNothingSoTheGuardAloneDoesNotLook() {
        val engine = engineWithUnknownTab()
        engine.rules = guarded.with(Rule.HOME_LIMIT, false)
        assertFalse(engine.wantsFeedScroll(3_000))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.SUGGESTED_POST))
        assertNull(engine.currentTab)
    }

    @Test
    fun whileTheTabIsUnknownTheLimitStillLooksForTheMarkerAndAsksForNoSuggestionAsProof() {
        val engine = engineWithUnknownTab()
        engine.rules = guarded
        assertTrue(engine.wantsFeedScroll(3_000))
        // Only the marker says that Home is showing; a suggestion seen without it changes nothing.
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.SUGGESTED_POST))
        assertNull(engine.currentTab)
        assertEquals(Move.None, engine.onFeedScrolled(1_900, 1_150, 4_000))
        assertEquals(Tab.HOME, engine.currentTab)
    }

    @Test
    fun theFeedIsLookedAtEvery300MsAndRefreshedAtMostEvery2Seconds() {
        val engine = engineOnGuardedHome()
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 1_000, FeedSuggestion.SUGGESTED_POST))
        assertFalse(engine.wantsFeedScroll(1_200))
        assertTrue(engine.wantsFeedScroll(1_300))
        // The refresh is bringing the feed up: what the next looks see is the old feed on its way out.
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 1_300, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 2_900, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 3_100, FeedSuggestion.REELS_SHELF))
    }

    @Test
    fun aSuggestionSeenWhileTheMarkerIsStillBelowTheLimitRefreshesAtOnce() {
        // Replay of ENG-ACC-01 on the A23 (build 51, t = 35 s): the « Vous êtes à jour » unit stood at 1 212 px
        // on a 2 408 px screen, just under the limit of 1 204 px, and the first suggested post (its header,
        // with a « Suivre » button) was already peeking in under it. The marker alone would have waited
        // for the user to scroll another few pixels.
        val engine = engineOnGuardedHome()
        assertEquals(Move.None, engine.onFeedScrolled(1_212, 1_204, 1_000))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(1_212, 1_204, 3_000, FeedSuggestion.SUGGESTED_POST))
    }

    @Test
    fun theMarkerAndASuggestionSeenTogetherCauseOneRefreshOnly() {
        val engine = engineOnGuardedHome()
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(900, 1_204, 3_000, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.None, engine.onFeedScrolled(900, 1_204, 3_400, FeedSuggestion.SUGGESTED_POST))
    }

    @Test
    fun aRefreshBySuggestionForgetsWhatWasLearntAboutTheMarker() {
        val engine = engineOnGuardedHome()
        engine.onFeedMoved(4, 8, 37, 900)
        engine.onFeedScrolled(2_050, 1_204, 1_000)
        assertEquals(8, engine.markerBound)
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(2_050, 1_204, 3_000, FeedSuggestion.REELS_SHELF))
        assertEquals(-1, engine.markerBound)
    }

    @Test
    fun theRefreshBySuggestionIsNotCountedAgainstTheBreaker() {
        val engine = engineOnGuardedHome()
        var at = 1_000L
        repeat(8) {
            assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_204, at, FeedSuggestion.SUGGESTED_POST))
            at += 12_000
        }
        assertFalse(engine.isPaused(at))
        // And the tabs still answer: a tap on Reels is redirected.
        assertEquals(click, engine.onTabSelected(reels, at + 1_000, at + 1_000))
    }

    @Test
    fun aViewerOpenedAfterARefreshBySuggestionIsStillWatchedOnce() {
        val engine = engineOnGuardedHome()
        engine.onFeedScrolled(null, 1_204, 1_000, FeedSuggestion.SUGGESTED_POST)
        assertEquals(Move.None, engine.onPagerScrolled("clips_viewer_view_pager", 0, 0, -1, true, 3_000))
        assertEquals(Move.Back, engine.onPagerScrolled("clips_viewer_view_pager", 0, 1, 8, true, 5_000))
    }

    // --- Ads in the Home feed: their own rule, off by default ---

    @Test
    fun theAdsGuardIsOffByDefaultAndWatchesOnlyAds() {
        val engine = Engine()
        engine.onTabSelected(home, 0, 0)
        assertFalse(engine.looksForAds)
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.AD))
        val ads = engineOnGuardedHome(BlockingRules().with(Rule.HOME_ADS, true))
        ads.onTabSelected(home, 0, 0)
        assertTrue(ads.looksForAds)
        assertFalse(ads.looksForSuggestions)
        assertEquals(Move.None, ads.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.RefreshFeed, ads.onFeedScrolled(null, 1_150, 6_000, FeedSuggestion.AD))
    }

    @Test
    fun theSuggestionsRuleAloneIgnoresAds() {
        val engine = engineOnGuardedHome()
        assertFalse(engine.watches(FeedSuggestion.AD))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.AD))
    }

    // --- Loop guards of the feed refresh: lingering signal, doubling wait, journal ---

    @Test
    fun aSignalStillThereRightAfterItsRefreshIsIgnoredFor15Seconds() {
        val engine = engineOnGuardedHome()
        val notes = mutableListOf<String>()
        engine.onBreaker = { notes += it }
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 1_000, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 3_100, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 10_000, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 18_000, FeedSuggestion.SUGGESTED_POST))
        // 15 s after it was flagged lingering, it counts again.
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 18_200, FeedSuggestion.SUGGESTED_POST))
        assertEquals("linger SUGGESTED_POST for 15000ms", notes.first())
    }

    @Test
    fun aLingeringSignalThatLeavesAndComesBackIsANewOneAndRefreshes() {
        val engine = engineOnGuardedHome()
        engine.onFeedScrolled(null, 1_150, 1_000, FeedSuggestion.SUGGESTED_POST)
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 3_100, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 4_000, null))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 6_000, FeedSuggestion.SUGGESTED_POST))
    }

    @Test
    fun anotherKindOfSignalIsNeverLingering() {
        val engine = engineOnGuardedHome()
        engine.onFeedScrolled(null, 1_150, 1_000, FeedSuggestion.SUGGESTED_POST)
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 3_100, FeedSuggestion.REELS_SHELF))
    }

    @Test
    fun aSignalSeenLongAfterTheRefreshIsNotLingering() {
        val engine = engineOnGuardedHome()
        engine.onFeedScrolled(null, 1_150, 1_000, FeedSuggestion.SUGGESTED_POST)
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 4_500, FeedSuggestion.SUGGESTED_POST))
    }

    @Test
    fun eachRefreshThatComesTooSoonDoublesTheWaitUpToAMinute() {
        val engine = engineOnGuardedHome()
        val notes = mutableListOf<String>()
        engine.onBreaker = { notes += it }
        var at = 1_000L
        // Alternating kinds so that nothing is taken for a lingering signal.
        val kinds = listOf(FeedSuggestion.REELS_SHELF, FeedSuggestion.SUGGESTED_POST)
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, at, kinds[0]))
        var wait = 2_000L
        for (i in 1..7) {
            // Too early for the current wait: nothing.
            assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, at + wait - 1, kinds[i % 2]))
            at += wait
            assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, at, kinds[i % 2]))
            wait = minOf(wait * 2, 60_000L)
            // Back to a gap of 10 s or more would reset; here the gaps stay under it until 16 s.
            if (wait > 8_000) break
        }
        assertTrue(notes.any { it.startsWith("backoff gap=2000 wait=4000") })
        assertTrue(notes.any { it.startsWith("backoff gap=4000 wait=8000") })
    }

    @Test
    fun aCalmSpellPutsTheWaitBackToTwoSeconds() {
        val engine = engineOnGuardedHome()
        val notes = mutableListOf<String>()
        engine.onBreaker = { notes += it }
        engine.onFeedScrolled(null, 1_150, 1_000, FeedSuggestion.REELS_SHELF)
        engine.onFeedScrolled(null, 1_150, 3_000, FeedSuggestion.SUGGESTED_POST)
        // The wait is 4 s now: 3.9 s later nothing, 4 s later yes (gap < 10 s: wait 8 s).
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 6_900, FeedSuggestion.REELS_SHELF))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 7_000, FeedSuggestion.REELS_SHELF))
        // A refresh 30 s later: the loop is over, the wait goes back to 2 s.
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 37_000, FeedSuggestion.SUGGESTED_POST))
        assertEquals(Move.None, engine.onFeedScrolled(null, 1_150, 38_900, FeedSuggestion.REELS_SHELF))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(null, 1_150, 39_100, FeedSuggestion.REELS_SHELF))
        assertTrue(notes.any { it.startsWith("backoff-reset") })
    }

    @Test
    fun theMarkerRefreshesFollowTheSameDoublingWait() {
        val engine = newEngine()
        engine.rules = BlockingRules()
        engine.onTabSelected(home, 0, 0)
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(900, 1_150, 1_000))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(900, 1_150, 3_100))
        // Wait is 4 s now.
        assertEquals(Move.None, engine.onFeedScrolled(900, 1_150, 6_000))
        assertEquals(Move.RefreshFeed, engine.onFeedScrolled(900, 1_150, 7_200))
    }
}
