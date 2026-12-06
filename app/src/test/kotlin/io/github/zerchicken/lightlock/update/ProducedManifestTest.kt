package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.Hashing
import io.github.zerchicken.lightlock.update.core.ManifestParser
import io.github.zerchicken.lightlock.update.core.SignatureVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `scripts/make-update-manifest.py` writes the manifest, `openssl` signs it: this reads what they produced, as
 * the app does. The files beside it (a config and two stand-in APKs, as .bin because .apk is ignored by git) are what its hashes were made from.
 */
class ProducedManifestTest {
    private fun bytes(name: String) = Fixtures.bytes("generated/$name")

    @Test
    fun theAppReadsAndVerifiesWhatTheScriptAndOpensslProduce() {
        val manifestBytes = bytes("manifest.json")
        assertTrue(SignatureVerifier.verify(manifestBytes, String(bytes("manifest.sig")), Fixtures.text("fixture-public-key.b64")))
        val manifest = (ManifestParser.parse(String(manifestBytes)) as ManifestParser.Result.Ok).manifest
        assertEquals(12L, manifest.serial)
        assertEquals("https://github.com/ZerChicken/LightLock/releases/download/build-12/", manifest.base)
        assertEquals("0.19", manifest.appVersion)
        assertEquals(12, manifest.appVersionCode)
    }

    @Test
    fun theHashesAndSizesAreThoseOfTheFiles() {
        val manifest = (ManifestParser.parse(String(bytes("manifest.json"))) as ManifestParser.Result.Ok).manifest
        val config = bytes("config.json")
        val entry = manifest.files.getValue("config.json")
        assertEquals(Hashing.sha256(config), entry.sha256)
        assertEquals(config.size.toLong(), entry.size)
        assertEquals(1, entry.version)
        assertEquals("0.0", entry.minApp)
        for (edition in listOf("normal", "dev")) {
            val apk = bytes("$edition.bin")
            assertEquals(Hashing.sha256(apk), manifest.apks.getValue(edition).sha256)
            assertEquals(apk.size.toLong(), manifest.apks.getValue(edition).size)
        }
    }

    @Test
    fun theManifestFilesDoNotEndWithANewlineThatTheSignatureDoesNotCover() {
        // The script writes the bytes once and the signature is made from the file as it is.
        assertTrue(bytes("manifest.json").last() == '}'.code.toByte())
    }
}
