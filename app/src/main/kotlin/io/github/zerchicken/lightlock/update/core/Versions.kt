package io.github.zerchicken.lightlock.update.core

/** App versions are `MAJOR.MINOR` (0.18, 1.2); the `-dev` suffix of the development edition does not count. */
object Versions {
    /** The two numbers of a version, or null if it is not of that form. */
    fun parse(version: String): Pair<Int, Int>? {
        val core = version.removeSuffix("-dev")
        val parts = core.split('.')
        if (parts.size != 2) return null
        val major = parts[0].toIntOrNull() ?: return null
        val minor = parts[1].toIntOrNull() ?: return null
        if (major < 0 || minor < 0 || major > 9_999 || minor > 9_999) return null
        return major to minor
    }

    /** Negative if [a] is older than [b], zero if equal, positive if newer; null if either is malformed. */
    fun compare(a: String, b: String): Int? {
        val x = parse(a) ?: return null
        val y = parse(b) ?: return null
        return if (x.first != y.first) x.first.compareTo(y.first) else x.second.compareTo(y.second)
    }
}
