package io.github.zerchicken.lightlock.engine

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plays the events of real sessions recorded on the A23 (Instagram 457.0.0.55.73) through the engine
 * and checks what it would have asked for, case by case. The fixtures come from
 * scripts/extract-fixture.py; run 1 and run 2 are the two automatic passes of 3 December 2026, run 3
 * holds the manual routes P04 and P05 of 4 December, run 4 the engine's search route of the automatic
 * test of 4 December (build 28).
 *
 * The replay is counterfactual: the sessions were recorded without the engine, so its moves did not
 * change what Instagram did afterwards. It checks the decisions, not their effect.
 */
class EngineReplayTest {
    private val mainActivity = "com.instagram.mainactivity.InstagramMainActivity"
    private val QUIET_MS = 5_000L
    private val RECORDER_ECHO_MS = 11_000L

    /** The moves the engine asked for, as `case:move`, in order; a move is `click-<tab>`, `focus-search`, `back` or `leave`. */
    private fun replay(name: String, from: Long = 0): List<String> {
        val file = File("src/testDev/fixtures/a23/$name.jsonl")
        assertTrue("missing fixture ${file.path}", file.isFile)
        // The recordings were made with Home blocked, which is no longer the default.
        val engine = Engine().also { it.rules = BlockingRules().with(Rule.HOME, true) }
        var case = "?"
        val moves = mutableListOf<String>()
        // After a Back that closes the viewer no event of that viewer follows, unlike in the recording.
        var viewerClosed = false

        fun record(move: Move) {
            when (move) {
                Move.None -> Unit
                Move.Back -> moves += "$case:back"
                Move.Leave -> moves += "$case:leave"
                is Move.ClickTab -> moves += "$case:click-${move.tab.viewId}"
                Move.FocusSearch -> moves += "$case:focus-search"
                Move.RefreshFeed -> moves += "$case:feed-refresh"
            }
        }

        // Instagram sends nothing while it is in the background: a main window that is the first event
        // after a long silence is a launch. The first event of a recording counts as one.
        var lastEventAt: Long? = null
        fun quietBefore(now: Long): Boolean = lastEventAt?.let { now - it >= QUIET_MS } ?: true
        // The recorder re-announces Instagram's window a few seconds after each marker: its own doing,
        // which the normal edition has not. Such events, when they would count as a launch, are left out.
        var lastMarkerAt: Long? = null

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
            if (t < from && row["k"]?.jsonPrimitive?.contentOrNull != "m") continue
            when (row["k"]?.jsonPrimitive?.contentOrNull) {
                "m" -> {
                    tickUntil(t)
                    lastMarkerAt = t
                    case = row["case"]?.jsonPrimitive?.contentOrNull ?: "?"
                }
                "e" -> {
                    tickUntil(t)
                    val marker = lastMarkerAt
                    if (row["type"]?.jsonPrimitive?.contentOrNull == "WINDOW_STATE_CHANGED" && quietBefore(t) &&
                        lastEventAt != null && marker != null && t - marker in 1..RECORDER_ECHO_MS
                    ) {
                        continue
                    }
                    val quiet = quietBefore(t)
                    lastEventAt = t
                    val src = row["src"]?.jsonPrimitive?.contentOrNull
                    when (row["type"]?.jsonPrimitive?.contentOrNull) {
                        "VIEW_SELECTED" -> {
                            val eventTime = row["et"]?.jsonPrimitive?.longOrNull ?: continue
                            record(engine.onTabSelected(src, eventTime, t))
                        }
                        "VIEW_SCROLLED" -> {
                            val itemCount = row["ic"]?.jsonPrimitive?.intOrNull ?: -1
                            if (viewerClosed && itemCount >= 2) continue
                            val move = engine.onPagerScrolled(
                                viewId = src,
                                fromIndex = row["fi"]?.jsonPrimitive?.intOrNull ?: -1,
                                toIndex = row["ti"]?.jsonPrimitive?.intOrNull ?: -1,
                                itemCount = itemCount,
                                visible = row["v"]?.jsonPrimitive?.booleanOrNull ?: false,
                                now = t,
                            )
                            viewerClosed = move == Move.Back || (viewerClosed && itemCount >= 2)
                            record(move)
                        }
                        "VIEW_CLICKED" -> {
                            // As the host: no clicks of a list or of a text field.
                            val cls = row["cls"]?.jsonPrimitive?.contentOrNull.orEmpty()
                            if (!cls.endsWith("RecyclerView") && !cls.endsWith("EditText") && engine.wantsClickSource(t)) {
                                record(engine.onClicked(src, t))
                            }
                        }
                        "WINDOW_STATE_CHANGED" ->
                            if (row["cls"]?.jsonPrimitive?.contentOrNull == mainActivity) {
                                record(engine.onMainWindowShown(engine.currentTab, t, quiet = quiet))
                            } else {
                                record(engine.onOtherWindowShown(t, quiet = quiet))
                            }
                    }
                }
            }
        }
        tickUntil(Long.MAX_VALUE)
        return moves
    }

    /** Compares the moves other than the search-field clicks, which only the search test is about. */
    private fun check(name: String, expected: List<String>) =
        assertEquals(name, expected, replay(name).filterNot { it.endsWith(":focus-search") })

    private fun focuses(name: String) = replay(name).filter { it.endsWith(":focus-search") }

    @Test
    fun navigationCasesRedirectHomeReelsAndTheSwipeToReels() {
        // NAV-08 taps the Home tab again while the recording is still on it (the engine did not redirect
        // it then): a tap on a blocked tab that is showing is answered, here twice.
        val expected = listOf(
            "NAV-06:click-direct_tab",
            "NAV-07:click-direct_tab",
            "NAV-08:click-direct_tab",
            "NAV-08:click-direct_tab",
            "NAV-04:click-direct_tab",
        )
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
    fun theSearchFieldIsClickedOnEveryArrivalAndEveryTapOnTheSearchTab() {
        // The script taps the Search tab at the start of each case: REC-01 arrives on it, the next
        // cases find it already active (a tap that changes no selection, REC-07), REC-07 arrives
        // again then taps it a second time, and REE-15 gets one more click when the main window comes
        // back after the Explorer viewer was closed.
        val expected = listOf(
            "REC-01:focus-search",
            "REC-06:focus-search",
            "REC-03:focus-search",
            "REC-05:focus-search",
            "REC-07:focus-search",
            "REC-07:focus-search",
            "REC-02:focus-search",
            "REE-15:focus-search",
            "REE-15:focus-search",
        )
        assertEquals(expected, focuses("run1-AUTO-SEARCH"))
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

    private fun backs(name: String, from: Long = 0) = replay(name, from).filter { it.endsWith(":back") }

    @Test
    fun aReelFromAMessageIsClosedWhenTheUserGoesOnToAnotherOne() {
        // REE-07 and REE-05 scroll to the second reel, REE-09 comes back to a viewer left on it; the
        // last one is the Explorer's reel (MSG-10 tapped a grid cell). The first reel of each viewer
        // (REE-01, REE-13, MSG-08) and everything done inside it (comments, share, mute) is left alone.
        val expected = listOf("REE-07:back", "REE-09:back", "REE-05:back", "MSG-10:back")
        assertEquals(expected, backs("run3-P04"))
    }

    @Test
    fun theLongVideoOfAnExplorerTapIsClosedEvenWhenTheClickLostItsSource() {
        // ENG-REE-15 on the A23 in the engine run of 4 December (run 4): the tap on the grid reached the
        // service as a click with no source, and the long-video window opened 11 ms later. The engine
        // of that run let it be; it now closes it, once (a second event of the window follows).
        assertEquals(listOf("ENG-REE-15:back"), backs("run4-AUTO-ENG-SEARCH"))
    }

    @Test
    fun profilesAndStoriesAreLeftAlone() {
        // From the second marker on: the session starts on the Reels tab, which the tab rule handles.
        // The reel opened from a profile thumbnail (REE-14) shows its first page only, and the story
        // viewer (a different screen) never reaches the pager rule.
        assertEquals(emptyList<String>(), backs("run3-P05", from = 14_000))
        assertEquals(listOf("PRO-09:click-direct_tab"), replay("run3-P05", from = 14_000))
    }
}
