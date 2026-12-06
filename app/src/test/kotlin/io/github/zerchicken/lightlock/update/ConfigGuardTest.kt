package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.ConfigGuard
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigGuardTest {
    @Test
    fun theBuiltInConfigurationIsNeverGivenUp() {
        val guard = ConfigGuard()
        repeat(10) { assertFalse(guard.onTrip(it * 1_000L, fromDownload = false)) }
    }

    @Test
    fun aDownloadedOneIsGivenUpAfterThreeTripsCloseTogether() {
        val guard = ConfigGuard()
        assertFalse(guard.onTrip(0, true))
        assertFalse(guard.onTrip(20_000, true))
        assertTrue(guard.onTrip(40_000, true))
    }

    @Test
    fun tripsFarApartDoNotCount() {
        val guard = ConfigGuard()
        assertFalse(guard.onTrip(0, true))
        assertFalse(guard.onTrip(11 * 60_000L, true))
        assertFalse(guard.onTrip(22 * 60_000L, true))
        assertFalse(guard.onTrip(33 * 60_000L, true))
    }

    @Test
    fun countingStartsOverAfterAGiveUpOrANewConfiguration() {
        val guard = ConfigGuard()
        guard.onTrip(0, true)
        guard.onTrip(1_000, true)
        assertTrue(guard.onTrip(2_000, true))
        assertFalse(guard.onTrip(3_000, true))
        guard.reset()
        guard.onTrip(4_000, true)
        assertFalse(guard.onTrip(5_000, true))
    }
}
