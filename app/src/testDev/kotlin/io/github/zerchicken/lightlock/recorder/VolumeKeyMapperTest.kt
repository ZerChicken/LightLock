package io.github.zerchicken.lightlock.recorder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeKeyMapperTest {
    private val up = 24
    private val down = 25
    private val actionDown = 0
    private val actionUp = 1

    @Test
    fun volumeDownInInstagramIsAMarkerAndIsSwallowedWithItsRelease() {
        val m = VolumeKeyMapper()
        val press = m.onKey(down, actionDown, 0) { true }
        assertEquals(KeyCommand.MARKER, press.command)
        assertTrue(press.consume)
        val release = m.onKey(down, actionUp, 0) { error("foreground must not be asked on release") }
        assertNull(release.command)
        assertTrue(release.consume)
    }

    @Test
    fun volumeUpInInstagramIsASnapshot() {
        val m = VolumeKeyMapper()
        val press = m.onKey(up, actionDown, 0) { true }
        assertEquals(KeyCommand.SNAPSHOT, press.command)
        assertTrue(press.consume)
    }

    @Test
    fun outsideInstagramNothingIsConsumedNorCommanded() {
        val m = VolumeKeyMapper()
        val press = m.onKey(down, actionDown, 0) { false }
        assertNull(press.command)
        assertFalse(press.consume)
        assertFalse(m.onKey(down, actionUp, 0) { error("unused") }.consume)
    }

    @Test
    fun heldKeyIsSwallowedButCommandsOnlyOnce() {
        val m = VolumeKeyMapper()
        assertEquals(KeyCommand.MARKER, m.onKey(down, actionDown, 0) { true }.command)
        val repeat = m.onKey(down, actionDown, 1) { error("unused") }
        assertNull(repeat.command)
        assertTrue(repeat.consume)
    }

    @Test
    fun repeatOfAPressThatStartedOutsideInstagramIsNotSwallowed() {
        val m = VolumeKeyMapper()
        m.onKey(down, actionDown, 0) { false }
        assertFalse(m.onKey(down, actionDown, 1) { error("unused") }.consume)
    }

    @Test
    fun otherKeysAreIgnoredWithoutAskingForeground() {
        val m = VolumeKeyMapper()
        val decision = m.onKey(4, actionDown, 0) { error("unused") }
        assertFalse(decision.consume)
        assertNull(decision.command)
    }

    @Test
    fun resetForgetsSwallowedKeys() {
        val m = VolumeKeyMapper()
        m.onKey(down, actionDown, 0) { true }
        m.reset()
        assertFalse(m.onKey(down, actionUp, 0) { error("unused") }.consume)
    }
}
