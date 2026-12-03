package io.github.zerchicken.lightlock

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVersionTest {
    @Test
    fun shortAddsASingleLeadingV() {
        assertEquals("v0.1", AppVersion.short("0.1"))
        assertEquals("v0.1", AppVersion.short("v0.1"))
        assertEquals("v0.1", AppVersion.short(" V0.1 "))
    }

    @Test
    fun shortIsEmptyWithoutAName() {
        assertEquals("", AppVersion.short(null))
        assertEquals("", AppVersion.short("  "))
    }

    @Test
    fun fullAddsTheBuildNumber() {
        assertEquals("v0.1 · build 11", AppVersion.full("0.1", 11))
        assertEquals("v0.1", AppVersion.full("0.1", 0))
    }
}
