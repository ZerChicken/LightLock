package io.github.zerchicken.lightlock

/** How the app's version is written on screen. The version itself is `versionName` in app/build.gradle.kts. */
object AppVersion {
    /** "0.1" gives "v0.1"; a missing or blank name gives "". */
    fun short(versionName: String?): String {
        val name = versionName.orEmpty().trim().removePrefix("v").removePrefix("V")
        return if (name.isEmpty()) "" else "v$name"
    }

    /** "v0.1 · build 11"; the build number is the CI run number (1 for a local build). */
    fun full(versionName: String?, buildNumber: Long): String {
        val short = short(versionName)
        return if (buildNumber <= 0) short else "$short · build $buildNumber"
    }
}
