package io.github.zerchicken.lightlock.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabTest {
    @Test
    fun readsTheBareAndTheQualifiedViewId() {
        assertEquals(Tab.MESSAGES, Tab.fromViewId("direct_tab"))
        assertEquals(Tab.MESSAGES, Tab.fromViewId("com.instagram.android:id/direct_tab"))
        assertEquals(Tab.HOME, Tab.fromViewId("com.instagram.android:id/feed_tab"))
        assertEquals(Tab.REELS, Tab.fromViewId("clips_tab"))
        assertEquals(Tab.SEARCH, Tab.fromViewId("search_tab"))
        assertEquals(Tab.PROFILE, Tab.fromViewId("profile_tab"))
    }

    @Test
    fun ignoresAnythingThatIsNotATab() {
        assertNull(Tab.fromViewId(null))
        assertNull(Tab.fromViewId(""))
        assertNull(Tab.fromViewId("android:id/text1"))
        assertNull(Tab.fromViewId("com.other.app:id/direct_tab_extra"))
        assertNull(Tab.fromViewId("action_bar_search_edit_text"))
    }

    @Test
    fun onlyMessagesSearchAndProfileAreAllowed() {
        assertEquals(setOf(Tab.MESSAGES, Tab.SEARCH, Tab.PROFILE), Tab.entries.filter { it.allowed }.toSet())
        assertFalse(Tab.HOME.allowed)
        assertFalse(Tab.REELS.allowed)
        assertTrue(Tab.MESSAGES.allowed)
    }
}
