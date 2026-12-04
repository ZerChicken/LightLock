package io.github.zerchicken.lightlock.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class RecorderSettingsTest {
    @Test
    fun defaultsMatchTheSpecification() {
        val s = RecorderSettings()
        assertEquals(true, s.blocking)
        assertEquals(0L, s.timeoutMs)
        assertEquals(false, s.compact)
        assertEquals(false, s.includeNotImportant)
        assertEquals(20L * 1024 * 1024, s.maxBytes)
    }

    @Test
    fun blockingStaysOffOnlyWhenSwitchedOff() {
        assertEquals(false, RecorderSettings(blocking = false).normalized().blocking)
        assertEquals(true, RecorderSettings().normalized().blocking)
    }

    @Test
    fun valuesOutsideTheChoicesFallBackToDefaults() {
        val s = RecorderSettings(timeoutMs = 75, maxMb = 7).normalized()
        assertEquals(RecorderSettings.DEFAULT_TIMEOUT_MS, s.timeoutMs)
        assertEquals(RecorderSettings.DEFAULT_MAX_MB, s.maxMb)
    }

    @Test
    fun offeredChoicesAreKept() {
        val s = RecorderSettings(timeoutMs = 200, maxMb = 50, compact = true).normalized()
        assertEquals(200L, s.timeoutMs)
        assertEquals(50, s.maxMb)
        assertEquals(true, s.compact)
    }
}
