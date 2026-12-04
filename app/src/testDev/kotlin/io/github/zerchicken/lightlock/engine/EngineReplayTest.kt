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
 * Plays the events of real sessions recorded on the A23 (Instagram 457.0.0.55.73) through the engine
 * and checks what it would have asked for, case by case. The fixtures come from
 * scripts/extract-fixture.py; run 1 and run 2 are the two automatic passes of 3 December 2026.
 *
 * The replay is counterfactual: the sessions were recorded without the engine, so its moves did not
 * change what Instagram did afterwards. It checks the decisions, not their effect.
 */
class EngineReplayTest {
    private val mainActivity = "com.instagram.mainactivity.InstagramMainActivity"

    /** The moves the engine asked for, as `case:move`, in order; a move is `click-<tab>`, `back` or `leave`. */
    private fun replay(name: String): List<String> {
        val file = File("src/testDev/fixtures/a23/$name.jsonl")
        assertTrue("missing fixture ${file.path}", file.isFile)
        val engine = Engine()
        var case = "?"
        val moves = mutableListOf<String>()

        fun record(move: Move) {
            when (move) {
                Move.None -> Unit
                Move.Back -> moves += "$case:back"
                Move.Leave -> moves += "$case:leave"
                is Move.ClickTab -> moves += "$case:click-${move.tab.viewId}"
            }
        }

        fun tickUntil(now: Long) {
            while (true) {
                val due = engine.deadline ?: return
                if (due > now) return
                record(engine.onTick(due))
            }
        }

        for (line in file.readLines()) {
            val row = Json.parseToJsonElement(line).jsonObject
            val t = row["t"]?.jsonPrimitive?.longOrNull ?: continue
            when (row["k"]?.jsonPrimitive?.contentOrNull) {
                "m" -> {
                    tickUntil(t)
                    case = row["case"]?.jsonPrimitive?.contentOrNull ?: "?"
                }
                "e" -> {
                    tickUntil(t)
                    val src = row["src"]?.jsonPrimitive?.contentOrNull
                    when (row["type"]?.jsonPrimitive?.contentOrNull) {
                        "VIEW_SELECTED" -> {
                            val eventTime = row["et"]?.jsonPrimitive?.longOrNull ?: continue
                            record(engine.onTabSelected(src, eventTime, t))
                        }
                        "VIEW_CLICKED" -> if (engine.wantsClickSource()) record(engine.onClicked(src, t))
                        "WINDOW_STATE_CHANGED" ->
                            if (row["cls"]?.jsonPrimitive?.contentOrNull == mainActivity) {
                                record(engine.onMainWindowShown(engine.currentTab, t))
                            } else {
                                record(engine.onOtherWindowShown(t))
                            }
                    }
                }
            }
        }
        tickUntil(Long.MAX_VALUE)
        return moves
    }

    private fun check(name: String, expected: List<String>) = assertEquals(name, expected, replay(name))

    @Test
    fun navigationCasesRedirectHomeReelsAndTheSwipeToReels() {
        val expected = listOf("NAV-06:click-direct_tab", "NAV-07:click-direct_tab", "NAV-04:click-direct_tab")
        check("run1-AUTO-NAV", expected)
        check("run2-AUTO-NAV", expected)
    }

    @Test
    fun theMessagingTabAloneNeverTriggersAnything() {
        check("run1-AUTO-MSG", emptyList())
        check("run2-AUTO-MSG", emptyList())
    }

    @Test
    fun searchRedirectsWhenBackLandsOnHomeAndClosesTheExplorerViewer() {
        // Run 1 pressed Back with the search field active (REC-05, REC-02) and landed on Home.
        check("run1-AUTO-SEARCH", listOf("REC-05:click-direct_tab", "REC-02:click-direct_tab", "REE-15:back"))
        // Run 2 clicked the field first, so Back only closed the keyboard: nothing to redirect.
        check("run2-AUTO-SEARCH", listOf("REE-15:back"))
    }

    @Test
    fun rapidTapsAreRedirectedAndBackFromMessagesLeavesInstagram() {
        val expected = listOf(
            "ROB-05:click-direct_tab",
            "ROB-05:click-direct_tab",
            "SCAN-REELS-TAB:click-direct_tab",
            "NAV-03:leave",
        )
        check("run1-AUTO-OTHER", expected)
        check("run2-AUTO-OTHER", expected)
    }
}
