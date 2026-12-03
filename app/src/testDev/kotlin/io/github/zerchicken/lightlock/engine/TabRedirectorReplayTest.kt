package io.github.zerchicken.lightlock.engine

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plays the tab-selection events of real sessions recorded on the A23 (Instagram 457.0.0.55.73)
 * through the rule and checks what it would have done, case by case. The fixtures come from
 * scripts/extract-fixture.py; run 1 and run 2 are the two automatic passes of 3 December 2026.
 */
class TabRedirectorReplayTest {
    private class Replay(val redirects: List<String>, val allowed: Int, val paused: Int, val targets: Set<Tab>)

    private fun replay(name: String): Replay {
        val file = File("src/testDev/fixtures/a23/$name.jsonl")
        assertTrue("missing fixture ${file.path}", file.isFile)
        val rule = TabRedirector()
        var case = "?"
        val redirects = mutableListOf<String>()
        val targets = mutableSetOf<Tab>()
        var allowed = 0
        var paused = 0
        for (line in file.readLines()) {
            val row = Json.parseToJsonElement(line).jsonObject
            when (row["k"]?.jsonPrimitive?.contentOrNull) {
                "m" -> case = row["case"]?.jsonPrimitive?.contentOrNull ?: "?"
                "e" -> {
                    if (row["type"]?.jsonPrimitive?.contentOrNull != "VIEW_SELECTED") continue
                    val eventTime = row["et"]?.jsonPrimitive?.longOrNull ?: continue
                    when (val decision = rule.onTabSelected(row["src"]?.jsonPrimitive?.contentOrNull, eventTime)) {
                        is TabDecision.Redirect -> {
                            redirects += "$case:${row["src"]?.jsonPrimitive?.contentOrNull}"
                            targets += decision.to
                        }
                        is TabDecision.Allowed -> allowed++
                        TabDecision.Paused -> paused++
                        else -> Unit
                    }
                }
            }
        }
        return Replay(redirects, allowed, paused, targets)
    }

    private fun check(name: String, expected: List<String>, allowed: Int) {
        val result = replay(name)
        assertEquals("$name redirects", expected, result.redirects)
        assertEquals("$name allowed selections", allowed, result.allowed)
        assertEquals("$name pauses", 0, result.paused)
        assertTrue("$name targets ${result.targets}", result.targets.all { it == Tab.MESSAGES })
    }

    @Test
    fun navigationCasesRedirectHomeReelsAndTheSwipeToReels() {
        val expected = listOf("NAV-06:feed_tab", "NAV-07:clips_tab", "NAV-04:clips_tab")
        check("run1-AUTO-NAV", expected, allowed = 5)
        check("run2-AUTO-NAV", expected, allowed = 5)
    }

    @Test
    fun theMessagingTabAloneNeverTriggersAnything() {
        check("run1-AUTO-MSG", emptyList(), allowed = 1)
        check("run2-AUTO-MSG", emptyList(), allowed = 1)
    }

    @Test
    fun searchOnlyRedirectsWhenBackLandsOnHome() {
        // Run 1 pressed Back with the search field active (REC-05, REC-02) and landed on Home.
        check("run1-AUTO-SEARCH", listOf("REC-05:feed_tab", "REC-02:feed_tab"), allowed = 3)
        // Run 2 clicked the field first, so Back only closed the keyboard: nothing to redirect.
        check("run2-AUTO-SEARCH", emptyList(), allowed = 1)
    }

    @Test
    fun rapidTapsAndBackFromMessagesAreEachRedirectedOnce() {
        val expected = listOf("ROB-05:clips_tab", "ROB-05:feed_tab", "SCAN-REELS-TAB:clips_tab", "NAV-03:feed_tab")
        check("run1-AUTO-OTHER", expected, allowed = 6)
        check("run2-AUTO-OTHER", expected, allowed = 6)
    }
}
