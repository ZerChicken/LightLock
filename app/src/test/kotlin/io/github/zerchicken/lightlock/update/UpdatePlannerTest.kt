package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.ApkEntry
import io.github.zerchicken.lightlock.update.core.AppReason
import io.github.zerchicken.lightlock.update.core.FileEntry
import io.github.zerchicken.lightlock.update.core.Installed
import io.github.zerchicken.lightlock.update.core.Manifest
import io.github.zerchicken.lightlock.update.core.Plan
import io.github.zerchicken.lightlock.update.core.UpdatePlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePlannerTest {
    private val apk = ApkEntry("a".repeat(64), 1000)
    private fun file(version: Int, minApp: String = "0.19") = FileEntry(version, minApp, "b".repeat(64), 100)

    private fun manifest(
        appVersion: String = "0.19",
        files: Map<String, FileEntry> = mapOf("config.json" to file(2)),
        serial: Long = 10,
    ) = Manifest(serial, "https://github.com/ZerChicken/LightLock/releases/download/build-$serial/", appVersion, 10, mapOf("normal" to apk, "dev" to apk), files)

    private fun installed(app: String = "0.19", config: Int = 1, rejected: Int = 0, serial: Long = 0, edition: String = "normal") =
        Installed(app, edition, config, rejected, serial)

    @Test
    fun aNewerKnownFileIsFetchedWithoutAsking() {
        val plan = UpdatePlanner.plan(manifest(), installed()) as Plan.Files
        assertEquals(setOf("config.json"), plan.files.keys)
        assertEquals(null, plan.optionalApp)
    }

    @Test
    fun nothingNewMeansUpToDate() {
        assertEquals(Plan.UpToDate(), UpdatePlanner.plan(manifest(), installed(config = 2)))
        assertEquals(Plan.UpToDate(), UpdatePlanner.plan(manifest(), installed(config = 3)))
    }

    @Test
    fun anUnknownFileMeansTheAppNeedsReinstalling() {
        val files = mapOf("config.json" to file(2), "rules-v2.json" to file(1))
        val plan = UpdatePlanner.plan(manifest(appVersion = "0.20", files = files), installed()) as Plan.App
        assertEquals("0.20", plan.version)
        assertEquals(AppReason.UNKNOWN_FILE, plan.reason)
        assertEquals("rules-v2.json", plan.detail)
    }

    @Test
    fun aFileWantingANewerAppMeansTheAppNeedsReinstalling() {
        val files = mapOf("config.json" to file(2, minApp = "0.20"))
        val plan = UpdatePlanner.plan(manifest(appVersion = "0.20", files = files), installed()) as Plan.App
        assertEquals(AppReason.NEEDS_NEWER_APP, plan.reason)
    }

    @Test
    fun whenTheAppMustBeReinstalledNoFileIsAppliedInTheMeantime() {
        val files = mapOf("config.json" to file(2), "x.json" to file(1))
        assertTrue(UpdatePlanner.plan(manifest(appVersion = "0.20", files = files), installed()) is Plan.App)
    }

    @Test
    fun aRequiredAppThatIsNotThereIsBlocked() {
        val files = mapOf("x.json" to file(1))
        // Same app version in the release: there is nothing newer to install.
        assertTrue(UpdatePlanner.plan(manifest(appVersion = "0.19", files = files), installed()) is Plan.Blocked)
        // No APK for this edition.
        val noDev = manifest(appVersion = "0.20", files = files).let { it.copy(apks = it.apks - "dev") }
        assertTrue(UpdatePlanner.plan(noDev, installed(edition = "dev", app = "0.19-dev")) is Plan.Blocked)
    }

    @Test
    fun aNewerAppThatNothingRequiresIsOnlyMentioned() {
        val plan = UpdatePlanner.plan(manifest(appVersion = "0.20"), installed()) as Plan.Files
        assertEquals("0.20", plan.optionalApp)
        assertEquals(Plan.UpToDate("0.20"), UpdatePlanner.plan(manifest(appVersion = "0.20"), installed(config = 2)))
    }

    @Test
    fun theDevEditionIsComparedWithoutItsSuffix() {
        assertEquals(Plan.UpToDate(), UpdatePlanner.plan(manifest(), installed(app = "0.19-dev", config = 2, edition = "dev")))
    }

    @Test
    fun aConfigurationThatWasGivenUpIsNotTakenAgain() {
        assertEquals(Plan.UpToDate(), UpdatePlanner.plan(manifest(), installed(config = 1, rejected = 2)))
        val newer = manifest(files = mapOf("config.json" to file(3)))
        assertTrue(UpdatePlanner.plan(newer, installed(config = 1, rejected = 2)) is Plan.Files)
    }

    @Test
    fun anOlderManifestThanOneSeenIsIgnored() {
        assertEquals(Plan.Stale, UpdatePlanner.plan(manifest(serial = 9), installed(serial = 10)))
        assertTrue(UpdatePlanner.plan(manifest(serial = 10), installed(serial = 10)) is Plan.Files)
    }
}
