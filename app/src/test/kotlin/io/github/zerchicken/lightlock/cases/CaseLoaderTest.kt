package io.github.zerchicken.lightlock.cases

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseLoaderTest {
    @Test
    fun parsesFieldsAndDefaultsMissingOnesToEmpty() {
        val cases = CaseLoader.parse(
            """[{"id":"DEM-01","scenario":"S","expected":"E","priority":"P0","toValidate":"V","category":"C","observed":""},
               {"id":"NAV-01","scenario":"Only scenario"}]""",
        )
        assertEquals(2, cases.size)
        assertEquals(Case("DEM-01", "S", "E", "P0", "V", "C", ""), cases[0])
        assertEquals("", cases[1].priority)
        assertEquals("Only scenario", cases[1].scenario)
    }

    @Test
    fun skipsEntriesWithoutId() {
        val cases = CaseLoader.parse("""[{"scenario":"no id"},{"id":"","scenario":"empty id"},{"id":"A-1"}]""")
        assertEquals(listOf("A-1"), cases.map { it.id })
    }

    @Test
    fun shippedAssetHasAllCasesWithUniqueIds() {
        // Gradle runs unit tests from the module directory.
        val cases = CaseLoader.parse(File("src/main/assets/cases.json").readText(Charsets.UTF_8))
        assertEquals(107, cases.size)
        assertEquals(cases.size, cases.map { it.id }.toSet().size)
        assertTrue(cases.all { it.scenario.isNotEmpty() && it.category.isNotEmpty() && it.priority.isNotEmpty() })
        assertTrue(cases.any { it.id == "REE-03" })
    }
}
