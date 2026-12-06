package io.github.zerchicken.lightlock.update.core

import io.github.zerchicken.lightlock.config.MiniJson

/** An APK of the release, found next to the manifest under its edition's file name. */
data class ApkEntry(val sha256: String, val size: Long)

/** A data file of the release (the configuration, today), found next to the manifest under its own name. */
data class FileEntry(val version: Int, val minApp: String, val sha256: String, val size: Long)

/**
 * What a release says about itself, signed as a whole (see [SignatureVerifier]). Nothing in it is trusted
 * before the signature has been checked, and what it names is trusted only after the hash it carries has
 * been checked against the downloaded bytes.
 *
 * [serial] only grows from one release to the next, so an old manifest, validly signed, cannot be replayed
 * to bring an old configuration back. [base] is the folder of the release's files: a file or an APK is at
 * `base + name`.
 */
data class Manifest(
    val serial: Long,
    val base: String,
    val appVersion: String,
    val appVersionCode: Int,
    val apks: Map<String, ApkEntry>,
    val files: Map<String, FileEntry>,
)

object ManifestParser {
    const val FORMAT = 1
    const val MAX_BYTES = 32 * 1024

    /** The largest APK that will be downloaded, and the largest data file. */
    const val MAX_APK_BYTES = 40L * 1024 * 1024
    const val MAX_FILE_BYTES = 64L * 1024

    sealed interface Result {
        data class Ok(val manifest: Manifest) : Result
        data class Rejected(val reason: String) : Result

        /** Signed, but written in a format this app does not read. */
        data class UnsupportedFormat(val format: Long) : Result
    }

    private class Bad(val why: String) : Exception(why)

    private val SHA256 = Regex("[0-9a-f]{64}")
    private val FILE_NAME = Regex("[A-Za-z0-9._-]{1,64}")
    val EDITIONS = setOf("normal", "dev")

    fun parse(text: String): Result {
        if (text.length > MAX_BYTES) return Result.Rejected("too big")
        return try {
            val root = MiniJson.parse(text) as? Map<*, *> ?: throw Bad("not an object")
            val format = root["format"] as? Long ?: throw Bad("format")
            if (format != FORMAT.toLong()) return Result.UnsupportedFormat(format)
            val serial = root["serial"] as? Long ?: throw Bad("serial")
            if (serial !in 1L..(1L shl 40)) throw Bad("serial range")
            val base = root["base"] as? String ?: throw Bad("base")
            if (!Hosts.isReleaseBase(base)) throw Bad("base")
            val app = root["app"] as? Map<*, *> ?: throw Bad("app")
            val appVersion = app["versionName"] as? String ?: throw Bad("versionName")
            if (Versions.parse(appVersion) == null) throw Bad("versionName")
            val code = app["versionCode"] as? Long ?: throw Bad("versionCode")
            if (code !in 1L..1_000_000_000L) throw Bad("versionCode range")
            Result.Ok(
                Manifest(
                    serial = serial,
                    base = base,
                    appVersion = appVersion,
                    appVersionCode = code.toInt(),
                    apks = apks(app["apks"] as? Map<*, *> ?: throw Bad("apks")),
                    files = files(root["files"] as? Map<*, *> ?: throw Bad("files")),
                ),
            )
        } catch (e: Bad) {
            Result.Rejected(e.why)
        } catch (e: MiniJson.JsonException) {
            Result.Rejected("json: ${e.message}")
        }
    }

    private fun apks(o: Map<*, *>): Map<String, ApkEntry> {
        val result = LinkedHashMap<String, ApkEntry>()
        for ((key, value) in o) {
            val edition = key as? String ?: throw Bad("apk key")
            if (edition !in EDITIONS) continue
            val entry = value as? Map<*, *> ?: throw Bad("apk entry")
            result[edition] = ApkEntry(sha(entry), size(entry, MAX_APK_BYTES))
        }
        return result
    }

    private fun files(o: Map<*, *>): Map<String, FileEntry> {
        if (o.size > 16) throw Bad("too many files")
        val result = LinkedHashMap<String, FileEntry>()
        for ((key, value) in o) {
            val name = key as? String ?: throw Bad("file key")
            if (!FILE_NAME.matches(name) || name.startsWith(".")) throw Bad("file name")
            val entry = value as? Map<*, *> ?: throw Bad("file entry")
            val version = entry["version"] as? Long ?: throw Bad("file version")
            if (version !in 1L..1_000_000L) throw Bad("file version range")
            val minApp = entry["minApp"] as? String ?: throw Bad("file minApp")
            if (Versions.parse(minApp) == null) throw Bad("file minApp")
            result[name] = FileEntry(version.toInt(), minApp, sha(entry), size(entry, MAX_FILE_BYTES))
        }
        return result
    }

    private fun sha(entry: Map<*, *>): String {
        val s = entry["sha256"] as? String ?: throw Bad("sha256")
        if (!SHA256.matches(s)) throw Bad("sha256 shape")
        return s
    }

    private fun size(entry: Map<*, *>, max: Long): Long {
        val n = entry["size"] as? Long ?: throw Bad("size")
        if (n !in 1L..max) throw Bad("size range")
        return n
    }
}
