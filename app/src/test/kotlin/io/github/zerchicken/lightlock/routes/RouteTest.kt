package io.github.zerchicken.lightlock.routes

import io.github.zerchicken.lightlock.cases.CaseLoader
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {
    private fun route(vararg ids: String) = Route("P99", "t", "p", ids.map { RouteStep(it, "") })

    @Test
    fun parsesRoutesAndSkipsInvalidOnes() {
        val routes = RouteLoader.parse(
            """[{"id":"P01","title":"T","prep":"Prep","steps":[{"case":"DEM-01","hint":"H"},{"case":"","hint":"x"},{"case":"DEM-02"}]},
               {"id":"","title":"no id","steps":[{"case":"A-1"}]},
               {"id":"P02","title":"no steps","steps":[]}]""",
        )
        assertEquals(1, routes.size)
        assertEquals("P01", routes[0].id)
        assertEquals(listOf("DEM-01", "DEM-02"), routes[0].caseIds)
        assertEquals("H", routes[0].steps[0].hint)
        assertEquals("", routes[0].steps[1].hint)
    }

    @Test
    fun shippedRoutesReferenceRealCasesExactlyOnce() {
        val cases = CaseLoader.parse(File("src/main/assets/cases.json").readText(Charsets.UTF_8))
        val routes = RouteLoader.parse(File("src/main/assets/routes.json").readText(Charsets.UTF_8))
        val caseIds = cases.map { it.id }.toSet()
        assertEquals(routes.size, routes.map { it.id }.toSet().size)
        assertTrue(routes.all { it.title.isNotEmpty() && it.steps.isNotEmpty() })
        val used = routes.flatMap { it.caseIds }
        assertTrue("unknown case ids: ${used.filter { it !in caseIds }}", caseIds.containsAll(used))
        assertEquals("a case appears in two routes", used.size, used.toSet().size)
        // Route ids must not collide with case ids: both name session files.
        assertTrue(routes.none { it.id in caseIds })
        assertTrue(used.size >= 80)
    }

    @Test
    fun runStartsOnFirstStepAndWalksToTheEnd() {
        val run = RouteRun(route("A-1", "A-2", "A-3"))
        assertEquals("A-1", run.currentCaseId)
        assertEquals(1, run.reached)
        assertFalse(run.finished)

        assertTrue(run.advance())
        assertEquals("A-2", run.currentCaseId)
        assertEquals(2, run.reached)

        assertTrue(run.advance())
        assertEquals("A-3", run.currentCaseId)
        assertEquals(3, run.reached)
        assertFalse(run.finished)

        assertTrue(run.advance()) // the press after the last step ends the route
        assertTrue(run.finished)
        assertNull(run.currentCaseId)
        assertEquals(3, run.reached)

        assertFalse(run.advance())
        assertEquals(3, run.reached)
    }
}
