package io.github.zerchicken.lightlock.config

import io.github.zerchicken.lightlock.engine.EngineConfig
import io.github.zerchicken.lightlock.engine.Rule
import io.github.zerchicken.lightlock.engine.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ConfigParserTest {
    private fun builtIn(): String {
        // Gradle runs unit tests from the module directory; the offline harness does the same.
        val file = listOf("src/main/assets/config.json", "app/src/main/assets/config.json").map(::File).first { it.exists() }
        return file.readText()
    }

    private fun ok(text: String, app: String = "0.19", download: Boolean = false): EngineConfig =
        (ConfigParser.parse(text, app, download) as ConfigParser.Result.Ok).config

    private fun rejected(text: String): String =
        (ConfigParser.parse(text, "0.19") as ConfigParser.Result.Rejected).reason

    /**
     * The built-in file is the source of truth, the defaults in code only a fallback: the file may change
     * without the code. What it must do is say everything, so that nothing silently falls back to the code.
     */
    @Test
    fun theBuiltInFileParsesAndSaysEverything() {
        val text = builtIn()
        val config = ok(text)
        assertFalse(config.fromDownload)
        val root = MiniJson.parse(text) as Map<*, *>
        val views = root["views"] as Map<*, *>
        assertEquals(Tab.entries.map { it.name }.toSet(), (views["tabs"] as Map<*, *>).keys)
        assertEquals(ConfigParser.VIEW_KEYS, views.keys - "tabs")
        assertEquals(ConfigParser.TIMING_KEYS, (root["timings"] as Map<*, *>).keys)
        assertEquals(ConfigParser.HOST_KEYS, (root["host"] as Map<*, *>).keys)
        assertEquals(Rule.entries.map { it.name }.toSet(), (root["rules"] as Map<*, *>).keys)
    }

    /** Today the file and the code agree; the engine's tests run on the code's values. */
    @Test
    fun theBuiltInFileHasTheValuesTheEngineTestsRunOn() {
        assertEquals(EngineConfig(), ok(builtIn()))
    }

    @Test
    fun anEmptyObjectKeepsEveryDefault() {
        assertEquals(EngineConfig(version = 1), ok("{}"))
    }

    @Test
    fun aDownloadIsMarkedAsOne() {
        assertTrue(ok("{}", download = true).fromDownload)
        assertFalse(ok("{}").fromDownload)
    }

    @Test
    fun aViewIdCanChange() {
        val config = ok("""{"version": 2, "views": {"tabs": {"MESSAGES": "inbox_tab"}}}""")
        assertEquals(2, config.version)
        assertEquals("inbox_tab", config.views.tabs.getValue(Tab.MESSAGES))
        assertEquals("feed_tab", config.views.tabs.getValue(Tab.HOME))
        assertEquals("com.instagram.android:id/inbox_tab", config.views.tabResources[Tab.MESSAGES.ordinal])
    }

    @Test
    fun aRuleDefaultCanChange() {
        val config = ok("""{"rules": {"HOME": true, "REELS": false, "NOT_A_RULE": false}}""")
        assertEquals(true, config.ruleDefaults[Rule.HOME])
        assertEquals(false, config.ruleDefaults[Rule.REELS])
        assertEquals(true, config.ruleDefaults[Rule.LAUNCH])
    }

    @Test
    fun unknownKeysAreIgnored() {
        assertEquals(EngineConfig(), ok("""{"later": {"x": 1}, "timings": {"someNewThing": 5}}"""))
    }

    @Test
    fun aTimingOutOfRangeRefusesTheFile() {
        assertEquals("feedCheckMs range", rejected("""{"timings": {"feedCheckMs": 20}}"""))
        assertEquals("verifyMs range", rejected("""{"timings": {"verifyMs": 600000}}"""))
    }

    @Test
    fun theBreakerCannotBeSwitchedOff() {
        assertEquals("breakerMaxActions range", rejected("""{"timings": {"breakerMaxActions": 1000}}"""))
        assertEquals("breakerPauseMs range", rejected("""{"timings": {"breakerPauseMs": 0}}"""))
        assertEquals("breakerWindowMs range", rejected("""{"timings": {"breakerWindowMs": 1}}"""))
    }

    @Test
    fun nothingPollsFasterThanEveryHundredMilliseconds() {
        assertEquals("feedCheckMs range", rejected("""{"timings": {"feedCheckMs": 99}}"""))
        assertTrue(ok("""{"timings": {"feedCheckMs": 100}}""").timings.feedCheckMs == 100L)
    }

    @Test
    fun aWrongTypeRefusesTheFile() {
        assertEquals("version type", rejected("""{"version": "2"}"""))
        assertEquals("timings type", rejected("""{"timings": []}"""))
        assertEquals("rule HOME type", rejected("""{"rules": {"HOME": "no"}}"""))
        assertEquals("feedCheckMs type", rejected("""{"timings": {"feedCheckMs": 300.5}}"""))
    }

    @Test
    fun aViewIdMustLookLikeOne() {
        assertEquals("searchField shape", rejected("""{"views": {"searchField": "a/b"}}"""))
        assertEquals("searchField shape", rejected("""{"views": {"searchField": "com.instagram.android:id/x"}}"""))
        assertEquals("explorerCells shape", rejected("""{"views": {"explorerCells": ["ok", ""]}}"""))
    }

    @Test
    fun theTabsMustStayDistinctAndListsBounded() {
        assertEquals("tabs not distinct", rejected("""{"views": {"tabs": {"HOME": "direct_tab"}}}"""))
        assertEquals("explorerCells size", rejected("""{"views": {"explorerCells": []}}"""))
        assertEquals("feedMarkers size", rejected("""{"views": {"feedMarkers": ["a","b","c","d","e"]}}"""))
        assertEquals("focusDelaysMs size", rejected("""{"host": {"focusDelaysMs": []}}"""))
        assertEquals("focusDelaysMs range", rejected("""{"host": {"focusDelaysMs": [10]}}"""))
    }

    @Test
    fun aFileThatWantsANewerAppIsNotAConfigurationUpdate() {
        val result = ConfigParser.parse("""{"minApp": "0.20"}""", "0.19")
        assertEquals(ConfigParser.Result.NeedsNewerApp("0.20"), result)
        assertTrue(ConfigParser.parse("""{"minApp": "0.19"}""", "0.19-dev") is ConfigParser.Result.Ok)
        assertEquals("minApp", rejected("""{"minApp": "soon"}"""))
    }

    @Test
    fun brokenOrHugeFilesAreRefused() {
        assertTrue(rejected("{").startsWith("json"))
        assertEquals("not an object", rejected("[]"))
        assertEquals("too big", rejected(" ".repeat(ConfigParser.MAX_BYTES + 1)))
    }
}
