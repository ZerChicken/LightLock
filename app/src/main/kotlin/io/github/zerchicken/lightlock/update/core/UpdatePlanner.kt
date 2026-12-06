package io.github.zerchicken.lightlock.update.core

/** What the installed app knows when it reads a manifest. */
data class Installed(
    /** `MAJOR.MINOR`, with `-dev` for the development edition. */
    val appVersion: String,
    /** `normal` or `dev`: which APK of the release is this app's. */
    val edition: String,
    /** The version of the configuration in force (the built-in one is 1). */
    val configVersion: Int,
    /** A downloaded configuration that was given up: it and older ones are not taken again. */
    val rejectedConfigVersion: Int = 0,
    /** The highest manifest serial seen so far. */
    val lastSerial: Long = 0,
)

/** Why the app itself has to be reinstalled. */
enum class AppReason {
    /** The release carries a file this app does not know: it was written for a newer app. */
    UNKNOWN_FILE,

    /** A file says it needs a newer app than this one. */
    NEEDS_NEWER_APP,
}

sealed interface Plan {
    /** Nothing to do. [optionalApp] is a newer app that nothing requires: told, never forced. */
    data class UpToDate(val optionalApp: String? = null) : Plan

    /** Data files to fetch and apply without asking: every one is known and fits this app. */
    data class Files(val files: Map<String, FileEntry>, val optionalApp: String? = null) : Plan

    /** The app has to be reinstalled: the user is asked first. */
    data class App(val version: String, val apk: ApkEntry, val reason: AppReason, val detail: String) : Plan

    /** The release asks for a new app but has none for this edition, or none newer: nothing can be done. */
    data class Blocked(val reason: String) : Plan

    /** An older manifest than one already seen: ignored. */
    object Stale : Plan
}

/**
 * Decides, from a manifest whose signature has been checked, what the app does about it. The rule the user
 * asked for: the release lists the files it ships; if the app knows them all and they fit, they are applied
 * by themselves; if one is unknown (or wants a newer app), the app itself needs reinstalling, and that is
 * never done without a yes.
 */
object UpdatePlanner {
    /** The data files this version of the app knows how to use. */
    val KNOWN_FILES = setOf("config.json")

    fun plan(manifest: Manifest, installed: Installed): Plan {
        if (manifest.serial < installed.lastSerial) return Plan.Stale

        val newerApp = manifest.apks[installed.edition]?.takeIf {
            (Versions.compare(manifest.appVersion, installed.appVersion) ?: 0) > 0
        }

        val unknown = manifest.files.keys.firstOrNull { it !in KNOWN_FILES }
        val tooNew = manifest.files.entries.firstOrNull { (name, entry) ->
            name in KNOWN_FILES && (Versions.compare(installed.appVersion, entry.minApp) ?: 0) < 0
        }
        val reason = when {
            unknown != null -> AppReason.UNKNOWN_FILE to unknown
            tooNew != null -> AppReason.NEEDS_NEWER_APP to tooNew.key
            else -> null
        }
        if (reason != null) {
            return if (newerApp != null) {
                Plan.App(manifest.appVersion, newerApp, reason.first, reason.second)
            } else {
                Plan.Blocked("${reason.first.name.lowercase()}: ${reason.second}")
            }
        }

        val floor = maxOf(installed.configVersion, installed.rejectedConfigVersion)
        val due = manifest.files.filter { (_, entry) -> entry.version > floor }
        val optional = if (newerApp != null) manifest.appVersion else null
        return if (due.isEmpty()) Plan.UpToDate(optional) else Plan.Files(due, optional)
    }
}
