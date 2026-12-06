package io.github.zerchicken.lightlock.update

import io.github.zerchicken.lightlock.update.core.Manifest
import io.github.zerchicken.lightlock.update.core.ManifestParser
import java.io.File

/** Files under `src/test/resources/update`, read from disk: Gradle runs unit tests from the module directory. */
object Fixtures {
    fun bytes(name: String): ByteArray {
        val file = listOf("src/test/resources/update/$name", "app/src/test/resources/update/$name").map(::File).first { it.exists() }
        return file.readBytes()
    }

    fun text(name: String): String = String(bytes(name), Charsets.UTF_8)

    fun manifest(): Manifest = (ManifestParser.parse(text("manifest.json")) as ManifestParser.Result.Ok).manifest
}
