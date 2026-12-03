package io.github.zerchicken.lightlock.cases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CaseStateCodecTest {
    @Test
    fun roundTripKeepsStatusAndNote() {
        val states = mapOf(
            "DEM-01" to CaseState(CaseStatus.OK, "Marche, délai ~300 ms"),
            "NAV-02" to CaseState(CaseStatus.TO_FIX, ""),
        )
        assertEquals(states, CaseStateCodec.decode(CaseStateCodec.encode(states)))
    }

    @Test
    fun noteWithQuotesAndNewlinesSurvives() {
        val states = mapOf("A-1" to CaseState(CaseStatus.DECISION, "dit \"non\"\nligne 2 \\ fin"))
        assertEquals(states, CaseStateCodec.decode(CaseStateCodec.encode(states)))
    }

    @Test
    fun defaultStatesAreNotWritten() {
        val text = CaseStateCodec.encode(mapOf("A-1" to CaseState(), "B-2" to CaseState(CaseStatus.OK)))
        assertFalse(text.contains("A-1"))
        assertEquals(setOf("B-2"), CaseStateCodec.decode(text).keys)
    }

    @Test
    fun unreadableContentGivesEmptyMap() {
        assertEquals(emptyMap<String, CaseState>(), CaseStateCodec.decode("not json"))
        assertEquals(emptyMap<String, CaseState>(), CaseStateCodec.decode("[1,2]"))
        assertEquals(emptyMap<String, CaseState>(), CaseStateCodec.decode(""))
    }

    @Test
    fun unknownStatusKeyFallsBackToToTest() {
        assertEquals(CaseStatus.TO_TEST, CaseStateCodec.decode("""{"A-1":{"s":"???","n":"x"}}""")["A-1"]?.status)
    }
}
