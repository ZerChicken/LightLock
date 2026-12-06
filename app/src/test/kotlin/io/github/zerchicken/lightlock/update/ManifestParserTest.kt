package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.ManifestParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManifestParserTest {
    private val good = Fixtures.text("manifest.json")

    private fun rejected(text: String) = (ManifestParser.parse(text) as ManifestParser.Result.Rejected).reason

    @Test
    fun readsTheFixture() {
        val m = Fixtures.manifest()
        assertEquals(7L, m.serial)
        assertEquals("0.19", m.appVersion)
        assertEquals(7, m.appVersionCode)
        assertEquals(setOf("normal", "dev"), m.apks.keys)
        assertEquals(2, m.files.getValue("config.json").version)
        assertEquals("0.19", m.files.getValue("config.json").minApp)
        assertEquals(500L, m.files.getValue("config.json").size)
    }

    @Test
    fun aFormatFromTheFutureIsToldApart() {
        val result = ManifestParser.parse(good.replace("\"format\":1", "\"format\":2"))
        assertEquals(ManifestParser.Result.UnsupportedFormat(2), result)
    }

    @Test
    fun theBaseMustBeAReleaseFolderOfTheRepository() {
        assertEquals("base", rejected(good.replace("ZerChicken/LightLock", "Someone/Else")))
        assertEquals("base", rejected(good.replace("https://github.com", "http://github.com")))
    }

    @Test
    fun hashesAndSizesAreChecked() {
        assertEquals("sha256 shape", rejected(good.replace("2222222222222222222222222222222222222222222222222222222222222222", "XYZ")))
        assertEquals("size range", rejected(good.replace("\"size\":500", "\"size\":999999999")))
        assertEquals("size range", rejected(good.replace("\"size\":500", "\"size\":0")))
        assertEquals("size range", rejected(good.replace("\"size\":2000", "\"size\":99999999999")))
    }

    @Test
    fun aFileNameCannotLeaveItsFolder() {
        assertEquals("file name", rejected(good.replace("\"config.json\"", "\"../config.json\"")))
        assertEquals("file name", rejected(good.replace("\"config.json\"", "\".hidden\"")))
        assertEquals("file name", rejected(good.replace("\"config.json\"", "\"a/b\"")))
    }

    @Test
    fun versionsAndTypesAreChecked() {
        assertEquals("versionName", rejected(good.replace("\"versionName\":\"0.19\"", "\"versionName\":\"soon\"")))
        assertEquals("serial range", rejected(good.replace("\"serial\":7", "\"serial\":0")))
        assertEquals("serial", rejected(good.replace("\"serial\":7", "\"serial\":\"7\"")))
        assertEquals("file minApp", rejected(good.replace("\"minApp\":\"0.19\"", "\"minApp\":5")))
    }

    @Test
    fun aNameThatIsNotAnEditionIsIgnoredNotTrusted() {
        val m = (ManifestParser.parse(good.replace("\"dev\":{", "\"watch\":{")) as ManifestParser.Result.Ok).manifest
        assertEquals(setOf("normal"), m.apks.keys)
    }

    @Test
    fun unknownKeysAreIgnoredAndUnknownFilesKept() {
        val text = good.replace("\"files\":{", "\"future\":{\"x\":1},\"files\":{\"new.json\":{\"version\":1,\"minApp\":\"0.0\",\"sha256\":\"${"a".repeat(64)}\",\"size\":10},")
        val m = (ManifestParser.parse(text) as ManifestParser.Result.Ok).manifest
        assertEquals(setOf("new.json", "config.json"), m.files.keys)
    }

    @Test
    fun brokenOrHugeInputIsRefused() {
        assertTrue(rejected("{").startsWith("json"))
        assertEquals("not an object", rejected("[]"))
        assertEquals("too big", rejected(" ".repeat(ManifestParser.MAX_BYTES + 1)))
    }
}
