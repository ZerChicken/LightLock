package io.github.zerchicken.lightlock.auto

import io.github.zerchicken.lightlock.cases.CaseLoader
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AutoScriptsTest {
    private fun bad(spec: String) {
        try {
            AutoScripts.action(spec)
            fail("accepted: $spec")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }

    @Test
    fun parsesEveryKindOfAction() {
        assertEquals(AutoAction.ToMain, AutoScripts.action("toMain"))
        assertEquals(AutoAction.Back, AutoScripts.action("back"))
        assertEquals(AutoAction.Snapshot, AutoScripts.action("snapshot"))
        assertEquals(AutoAction.Click("direct_tab"), AutoScripts.action("click:direct_tab"))
        assertEquals(AutoAction.Click("android:id/list"), AutoScripts.action("click:android:id/list"))
        assertEquals(AutoAction.Wait(1500), AutoScripts.action("wait:1500"))
        assertEquals(AutoAction.Tap(0.5f, 0.45f), AutoScripts.action("tap:0.5,0.45"))
        assertEquals(AutoAction.Swipe(Direction.UP), AutoScripts.action("swipe:up"))
        assertEquals(AutoAction.SetText("action_bar_search_edit_text", "a"), AutoScripts.action("setText:action_bar_search_edit_text=a"))
        assertEquals(AutoAction.SetText("f", ""), AutoScripts.action("setText:f="))
    }

    @Test
    fun rejectsMalformedActions() {
        bad("")
        bad("fly")
        bad("click:")
        bad("wait")
        bad("wait:0")
        bad("wait:60000")
        bad("wait:abc")
        bad("tap:0.5")
        bad("tap:1.5,0.2")
        bad("tap:a,b")
        bad("swipe:diagonal")
        bad("setText:id")
        bad("setText:=x")
        bad("setText:id=" + "x".repeat(41))
    }

    @Test
    fun parsesRoutesAndBuildsAMarkedRoute() {
        val routes = AutoScripts.parse(
            """[{"id":"AUTO-X","title":"T","steps":[
                {"case":"NAV-06","actions":["toMain","click:feed_tab","snapshot"]},
                {"case":"NAV-07","actions":["toMain"]}]}]""",
        )
        assertEquals(1, routes.size)
        assertEquals(listOf("NAV-06", "NAV-07"), routes[0].toRoute().caseIds)
        assertEquals("AUTO-X", routes[0].toRoute().id)
        assertEquals(3, routes[0].steps[0].actions.size)
    }

    @Test
    fun rejectsRoutesWithoutStepsOrActions() {
        for (json in listOf(
            """[{"id":"A","steps":[]}]""",
            """[{"id":"A","steps":[{"case":"X-1","actions":[]}]}]""",
            """[{"id":"","steps":[{"case":"X-1","actions":["back"]}]}]""",
            """[{"id":"A","steps":[{"case":"","actions":["back"]}]}]""",
        )) {
            try {
                AutoScripts.parse(json)
                fail("accepted: $json")
            } catch (expected: IllegalArgumentException) {
                // ok
            }
        }
    }

    @Test
    fun shippedScriptsAreValidAndSafe() {
        val routes = AutoScripts.parse(File("src/main/assets/auto.json").readText(Charsets.UTF_8))
        val caseIds = CaseLoader.parse(File("src/main/assets/cases.json").readText(Charsets.UTF_8)).map { it.id }.toSet()
        assertEquals(routes.size, routes.map { it.id }.toSet().size)
        assertTrue("auto route ids must not collide with case ids", routes.none { it.id in caseIds })

        val steps = routes.flatMap { it.steps }
        val real = steps.map { it.caseId }.filter { !it.startsWith("SCAN-") }
        assertTrue("unknown case ids: ${real.filter { it !in caseIds }}", caseIds.containsAll(real))
        assertEquals("a case is scripted twice", real.size, real.toSet().size)
        assertEquals("a step id is used twice", steps.size, steps.map { it.caseId }.toSet().size)

        for (step in steps) {
            // Every case starts from a known place and never starts with a destructive action.
            assertEquals("${step.caseId} must start with toMain", AutoAction.ToMain, step.actions.first())
            val waits = step.actions.filterIsInstance<AutoAction.Wait>().sumOf { it.ms }
            assertTrue("${step.caseId} waits too long", waits <= 90_000)
            // Taps and text are the only ways to change anything: texts stay short and neutral.
            step.actions.filterIsInstance<AutoAction.SetText>().forEach { assertTrue(it.value.length <= 5) }
        }
        // Back from the messaging root may leave Instagram, so that case ends the whole run.
        assertEquals("NAV-03", steps.last().caseId)
        val minutes = AutoScripts.estimatedMs(steps) / 60_000.0
        assertTrue("the whole run should stay under 20 minutes, got $minutes", minutes < 20)
    }
}
