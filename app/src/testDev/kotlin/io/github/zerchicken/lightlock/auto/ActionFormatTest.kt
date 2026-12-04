package io.github.zerchicken.lightlock.auto

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ActionFormatTest {
    private fun parse(line: String) = Json.parseToJsonElement(line).jsonObject

    @Test
    fun clickLineCarriesTargetAndOutcome() {
        val o = parse(ActionFormat.line(1234, ActionRecord(AutoAction.Click("direct_tab"), true, via = "action", ms = 7)))
        assertEquals("a", o["k"]!!.jsonPrimitive.content)
        assertEquals("1234", o["t"]!!.jsonPrimitive.content)
        assertEquals("click", o["do"]!!.jsonPrimitive.content)
        assertEquals("direct_tab", o["id"]!!.jsonPrimitive.content)
        assertEquals(true, o["ok"]!!.jsonPrimitive.boolean)
        assertEquals("action", o["via"]!!.jsonPrimitive.content)
        assertNull(o["why"])
    }

    @Test
    fun failureCarriesTheReason() {
        val o = parse(ActionFormat.line(5, ActionRecord(AutoAction.Click("x"), false, why = "notFound")))
        assertFalse(o["ok"]!!.jsonPrimitive.boolean)
        assertEquals("notFound", o["why"]!!.jsonPrimitive.content)
        assertNull(o["via"])
    }

    @Test
    fun checksAndRulesLines() {
        val expect = parse(
            ActionFormat.line(
                9,
                ActionRecord(AutoAction.Expect(Check.TabIs(io.github.zerchicken.lightlock.engine.Tab.MESSAGES), 3_000), false, why = "got:HOME"),
            ),
        )
        assertEquals("expect", expect["do"]!!.jsonPrimitive.content)
        assertEquals("tab=MESSAGES", expect["exp"]!!.jsonPrimitive.content)
        assertEquals("3000", expect["to"]!!.jsonPrimitive.content)
        assertEquals("got:HOME", expect["why"]!!.jsonPrimitive.content)
        val rules = parse(ActionFormat.line(9, ActionRecord(AutoScripts.action("rules:default,home=off"), true)))
        assertEquals("rules", rules["do"]!!.jsonPrimitive.content)
        assertEquals("default,home=off", rules["rules"]!!.jsonPrimitive.content)
        val launch = parse(ActionFormat.line(9, ActionRecord(AutoAction.Launch, true, via = "intent", ms = 800)))
        assertEquals("launch", launch["do"]!!.jsonPrimitive.content)
        assertEquals("intent", launch["via"]!!.jsonPrimitive.content)
    }

    @Test
    fun tapSwipeAndSetTextLines() {
        val tap = parse(ActionFormat.line(1, ActionRecord(AutoAction.Tap(0.5f, 0.45f), true, via = "tap")))
        assertEquals("0.500", tap["x"]!!.jsonPrimitive.content)
        assertEquals("0.450", tap["y"]!!.jsonPrimitive.content)
        val swipe = parse(ActionFormat.line(1, ActionRecord(AutoAction.Swipe(Direction.LEFT), true)))
        assertEquals("left", swipe["dir"]!!.jsonPrimitive.content)
        val text = parse(ActionFormat.line(1, ActionRecord(AutoAction.SetText("f", "abc"), true)))
        assertEquals("3", text["len"]!!.jsonPrimitive.content)
        assertNull("the typed value is never written", text["value"])
    }
}
