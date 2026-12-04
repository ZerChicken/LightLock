package io.github.zerchicken.lightlock.auto

import io.github.zerchicken.lightlock.cases.CaseLoader
import io.github.zerchicken.lightlock.engine.Rule
import io.github.zerchicken.lightlock.engine.Tab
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
    fun parsesTheEngineTestActions() {
        assertEquals(AutoAction.Await, AutoScripts.action("await"))
        assertEquals(AutoAction.Launch, AutoScripts.action("launch"))
        assertEquals(AutoAction.Home, AutoScripts.action("home"))
        assertEquals(AutoAction.Kill, AutoScripts.action("kill"))
        assertEquals(
            AutoAction.Expect(Check.TabIs(Tab.MESSAGES), 9_000),
            AutoScripts.action("expect:tab=MESSAGES@9000"),
        )
        assertEquals(AutoAction.Expect(Check.TabIs(Tab.HOME), AutoScripts.DEFAULT_EXPECT_MS), AutoScripts.action("expect:tab=home"))
        assertEquals(AutoAction.Expect(Check.Out, 4_000), AutoScripts.action("expect:out@4000"))
        assertEquals(AutoAction.Expect(Check.Focused("f"), 3_000), AutoScripts.action("expect:focus=f"))
        assertEquals(AutoAction.Expect(Check.ViewGone("clips_viewer_view_pager"), 2_000), AutoScripts.action("expect:noview=clips_viewer_view_pager@2000"))
        assertEquals("expect tab=MESSAGES", AutoScripts.action("expect:tab=MESSAGES").label)
        assertEquals("click", AutoScripts.action("click:x").label)
    }

    @Test
    fun parsesRulesActions() {
        val reset = AutoScripts.action("rules:default") as AutoAction.Rules
        assertTrue(reset.reset)
        assertTrue(reset.changes.isEmpty())
        val set = AutoScripts.action("rules:default,home=off,HOME_LIMIT=on,master=off") as AutoAction.Rules
        assertTrue(set.reset)
        assertEquals(listOf(Rule.HOME to false, Rule.HOME_LIMIT to true), set.changes)
        assertEquals(false, set.master)
        assertEquals("default,home=off,HOME_LIMIT=on,master=off", set.spec)
        assertEquals(true, (AutoScripts.action("rules:master=on") as AutoAction.Rules).master)
    }

    @Test
    fun rejectsMalformedEngineTestActions() {
        bad("expect")
        bad("expect:tab=NOWHERE")
        bad("expect:view=")
        bad("expect:colour=red")
        bad("expect:out@0")
        bad("expect:out@99999")
        bad("rules:")
        bad("rules:default,unknown=on")
        bad("rules:home")
        bad("rules:home=maybe")
    }

    @Test
    fun loopsAreWrittenOut() {
        val routes = AutoScripts.parse(
            """[{"id":"AUTO-L","engine":true,"steps":[
                {"case":"ENG-X","actions":["toMain","loop:3","swipe:up","wait:100","end","snapshot"]}]}]""",
        )
        assertTrue(routes[0].engine)
        assertEquals(
            listOf("toMain") + List(3) { listOf("swipe", "wait") }.flatten() + "snapshot",
            routes[0].steps[0].actions.map { it.kind },
        )
        for (json in listOf(
            """[{"id":"A","steps":[{"case":"X","actions":["loop:2","back"]}]}]""",
            """[{"id":"A","steps":[{"case":"X","actions":["end"]}]}]""",
            """[{"id":"A","steps":[{"case":"X","actions":["loop:0","back","end"]}]}]""",
            """[{"id":"A","steps":[{"case":"X","actions":["loop:2","loop:2","back","end","end"]}]}]""",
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
        val routes = AutoScripts.parse(File("src/dev/assets/auto.json").readText(Charsets.UTF_8))
        val caseIds = CaseLoader.parse(File("src/dev/assets/cases.json").readText(Charsets.UTF_8)).map { it.id }.toSet()
        assertEquals(routes.size, routes.map { it.id }.toSet().size)
        assertTrue("auto route ids must not collide with case ids", routes.none { it.id in caseIds })

        val steps = routes.flatMap { it.steps }
        // Steps of the table's cases, steps of the engine tests (ENG-<case>, or ENG-<name> for what has no case)
        // and discovery steps (SCAN-<name>): only the first kind is a case of the table.
        val real = steps.map { it.caseId }.filter { !it.startsWith("SCAN-") && !it.startsWith("ENG-") }
        assertTrue("unknown case ids: ${real.filter { it !in caseIds }}", caseIds.containsAll(real))
        assertEquals("a case is scripted twice", real.size, real.toSet().size)
        assertEquals("a step id is used twice", steps.size, steps.map { it.caseId }.toSet().size)
        val engineSteps = routes.filter { it.engine }.flatMap { it.steps }.map { it.caseId }
        assertTrue("engine steps must be called ENG-...", engineSteps.all { it.startsWith("ENG-") })
        val caseLike = Regex("[A-Z]{3}-\\d{2}")
        for (id in engineSteps) {
            val case = id.removePrefix("ENG-")
            assertTrue("$id tests a case that does not exist", !caseLike.matches(case) || case in caseIds)
        }

        for (route in routes) {
            for (step in route.steps) {
                // Every case starts from a known place; an engine test may start by opening Instagram or setting rules.
                val first = step.actions.first()
                val ok = first == AutoAction.ToMain || (route.engine && (first == AutoAction.Await || first is AutoAction.Rules))
                assertTrue("${step.caseId} must start with toMain", ok)
                val waits = step.actions.filterIsInstance<AutoAction.Wait>().sumOf { it.ms }
                assertTrue("${step.caseId} waits too long", waits <= 90_000)
                // Taps and text are the only ways to change anything: texts stay short and neutral.
                step.actions.filterIsInstance<AutoAction.SetText>().forEach { assertTrue(it.value.length <= 5) }
            }
        }
        // The engine tests come first (the run opens Instagram into the first one), then the observation routes.
        assertTrue(routes.first().engine)
        assertEquals(routes.filter { it.engine }, routes.takeWhile { it.engine })
        // Every route that sets the rules gives them back before its end, as the shipped engine tests do.
        for (route in routes.filter { it.engine }) {
            val rules = route.steps.flatMap { it.actions }.filterIsInstance<AutoAction.Rules>()
            if (rules.any { !it.reset || it.changes.isNotEmpty() || it.master != null }) {
                val last = rules.last()
                assertTrue("${route.id} must end with rules:default", last.reset && last.changes.isEmpty() && last.master != false)
            }
        }
        // Back from the messaging root may leave Instagram, so that case ends the whole run.
        assertEquals("NAV-03", steps.last().caseId)
        val minutes = AutoScripts.estimatedMs(steps) / 60_000.0
        assertTrue("the whole run should stay under 20 minutes, got $minutes", minutes < 20)
    }
}
