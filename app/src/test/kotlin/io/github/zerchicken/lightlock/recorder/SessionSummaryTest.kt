package io.github.zerchicken.lightlock.recorder

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionSummaryTest {
    private fun summary(durationMs: Long, events: Long, perSecond: List<Int>, types: Map<String, Int> = emptyMap()) =
        SessionSummary("A-1", "A-1_x.jsonl", durationMs, events, 0, 0, 0, types, perSecond)

    @Test
    fun averageAndPeak() {
        val s = summary(4_000, 20, listOf(2, 10, 6, 2))
        assertEquals(5.0, s.averagePerSecond, 1e-9)
        assertEquals(10, s.peakPerSecond)
    }

    @Test
    fun emptySessionHasZeroRates() {
        val s = summary(0, 0, emptyList())
        assertEquals(0.0, s.averagePerSecond, 0.0)
        assertEquals(0, s.peakPerSecond)
    }

    @Test
    fun typesAreOrderedByCount() {
        val s = summary(1000, 6, listOf(6), mapOf("TYPE_A" to 1, "TYPE_B" to 4, "TYPE_C" to 1))
        assertEquals("TYPE_B", s.typesByCount.first().first)
    }

    @Test
    fun formatsDurationAndTypeLabel() {
        assertEquals("0:00", SummaryFormat.duration(-5))
        assertEquals("1:30", SummaryFormat.duration(90_500))
        assertEquals("62:05", SummaryFormat.duration(3_725_000))
        assertEquals("VIEW_CLICKED", SummaryFormat.typeLabel("TYPE_VIEW_CLICKED"))
    }
}
