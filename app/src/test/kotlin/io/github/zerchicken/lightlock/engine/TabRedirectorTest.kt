package io.github.zerchicken.lightlock.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class TabRedirectorTest {
    private val home = "com.instagram.android:id/feed_tab"
    private val reels = "com.instagram.android:id/clips_tab"
    private val messages = "com.instagram.android:id/direct_tab"
    private val search = "com.instagram.android:id/search_tab"
    private val profile = "com.instagram.android:id/profile_tab"

    @Test
    fun allowedTabsAreLeftAlone() {
        val rule = TabRedirector()
        assertEquals(TabDecision.Allowed(Tab.MESSAGES), rule.onTabSelected(messages, 0))
        assertEquals(TabDecision.Allowed(Tab.SEARCH), rule.onTabSelected(search, 5_000))
        assertEquals(TabDecision.Allowed(Tab.PROFILE), rule.onTabSelected(profile, 10_000))
    }

    @Test
    fun homeAndReelsSendTheUserToMessages() {
        val rule = TabRedirector()
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(home, 0))
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(reels, 10_000))
    }

    @Test
    fun eachSelectionIsSentTwiceAndActedOnOnce() {
        val rule = TabRedirector()
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(reels, 1_000))
        assertEquals(TabDecision.Duplicate, rule.onTabSelected(reels, 1_003))
        assertEquals(TabDecision.Duplicate, rule.onTabSelected(reels, 1_150))
    }

    @Test
    fun theSameTabAgainLaterIsANewSelection() {
        val rule = TabRedirector()
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(reels, 1_000))
        assertEquals(TabDecision.Allowed(Tab.MESSAGES), rule.onTabSelected(messages, 1_200))
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(reels, 1_500))
    }

    @Test
    fun thingsThatAreNotTabsAreIgnored() {
        val rule = TabRedirector()
        assertEquals(TabDecision.NotATab, rule.onTabSelected(null, 0))
        assertEquals(TabDecision.NotATab, rule.onTabSelected("android:id/text1", 10))
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(home, 20))
    }

    @Test
    fun aLoopAgainstInstagramEndsInAPauseThenResumes() {
        val rule = TabRedirector()
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(home, 0))
        assertEquals(TabDecision.Allowed(Tab.MESSAGES), rule.onTabSelected(messages, 200))
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(home, 600))
        assertEquals(TabDecision.Allowed(Tab.MESSAGES), rule.onTabSelected(messages, 800))
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(home, 1_200))
        assertEquals(TabDecision.Allowed(Tab.MESSAGES), rule.onTabSelected(messages, 1_400))
        assertEquals(TabDecision.Paused, rule.onTabSelected(home, 1_800))
        assertEquals(TabDecision.Paused, rule.onTabSelected(reels, 30_000))
        assertEquals(TabDecision.Redirect(Tab.MESSAGES), rule.onTabSelected(home, 62_000))
    }

    @Test(expected = IllegalArgumentException::class)
    fun theTargetMustBeAnAllowedTab() {
        TabRedirector(target = Tab.HOME)
    }
}
