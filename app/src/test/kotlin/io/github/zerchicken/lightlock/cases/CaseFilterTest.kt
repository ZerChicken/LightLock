package io.github.zerchicken.lightlock.cases

import org.junit.Assert.assertEquals
import org.junit.Test

class CaseFilterTest {
    private val cases = listOf(
        Case("DEM-01", "Démarrage à froid", "", "P0", "", "Démarrage", ""),
        Case("REE-03", "Swipe vers le reel suivant", "", "P0", "", "Visionneuse de reels", ""),
        Case("REE-04", "Reel envoyé en DM", "", "P1", "", "Visionneuse de reels", ""),
    )
    private val statuses = mapOf("REE-03" to CaseStatus.OK)
    private val statusOf = { id: String -> statuses[id] ?: CaseStatus.TO_TEST }

    private fun ids(filter: CaseFilter) = cases.filtered(filter, statusOf).map { it.id }

    @Test
    fun emptyFilterKeepsEverything() {
        assertEquals(listOf("DEM-01", "REE-03", "REE-04"), ids(CaseFilter()))
    }

    @Test
    fun filtersByCategoryPriorityAndStatus() {
        assertEquals(listOf("REE-03", "REE-04"), ids(CaseFilter(category = "Visionneuse de reels")))
        assertEquals(listOf("DEM-01", "REE-03"), ids(CaseFilter(priority = "P0")))
        assertEquals(listOf("REE-03"), ids(CaseFilter(status = CaseStatus.OK)))
        assertEquals(listOf("DEM-01", "REE-04"), ids(CaseFilter(status = CaseStatus.TO_TEST)))
    }

    @Test
    fun searchMatchesIdOrScenarioIgnoringCase() {
        assertEquals(listOf("REE-03"), ids(CaseFilter(query = " ree-03 ")))
        assertEquals(listOf("REE-04"), ids(CaseFilter(query = "ENVOYÉ")))
        assertEquals(emptyList<String>(), ids(CaseFilter(query = "zzz")))
    }

    @Test
    fun criteriaCombine() {
        assertEquals(listOf("REE-03"), ids(CaseFilter(category = "Visionneuse de reels", priority = "P0")))
    }
}
