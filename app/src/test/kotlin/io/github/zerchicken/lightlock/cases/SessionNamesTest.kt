package io.github.zerchicken.lightlock.cases

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionNamesTest {
    @Test
    fun extractsCaseId() {
        assertEquals("DEM-01", SessionNames.caseIdOf("DEM-01_20261202-205208.jsonl"))
        assertEquals("MY_CASE", SessionNames.caseIdOf("MY_CASE_20261202-205208.jsonl"))
    }

    @Test
    fun countsSessionsPerCaseAndIgnoresOtherFiles() {
        val counts = SessionNames.countByCase(
            listOf(
                "DEM-01_20261202-205208.jsonl",
                "DEM-01_20261202-210000.jsonl",
                "LIBRE_20261202-205208.jsonl",
                "notes.txt",
            ),
        )
        assertEquals(mapOf("DEM-01" to 2, "LIBRE" to 1), counts)
    }
}
