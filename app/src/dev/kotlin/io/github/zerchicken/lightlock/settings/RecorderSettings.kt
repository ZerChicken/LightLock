package io.github.zerchicken.lightlock.settings

/** User-adjustable options. The recorder ones apply when the next session starts. */
data class RecorderSettings(
    /**
     * Whether the blocking engine runs. On by default, like in the normal edition; it is paused while
     * a session records or an automatic test plays, so those recordings show what Instagram does alone.
     */
    val blocking: Boolean = true,
    /** AccessibilityServiceInfo.notificationTimeout: how long the system batches same-type events. */
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    /** Aggregate content-change events per second and source view instead of one line each. */
    val compact: Boolean = false,
    /** Per-session size cap, in megabytes. */
    val maxMb: Int = DEFAULT_MAX_MB,
    /** Report views Android marks as not important for accessibility (more nodes, more noise). */
    val includeNotImportant: Boolean = false,
) {
    val maxBytes: Long get() = maxMb * 1024L * 1024L

    /** Replaces values outside the offered choices (e.g. from an old or edited preferences file). */
    fun normalized(): RecorderSettings = copy(
        timeoutMs = if (timeoutMs in TIMEOUTS_MS) timeoutMs else DEFAULT_TIMEOUT_MS,
        maxMb = if (maxMb in MAX_MB_CHOICES) maxMb else DEFAULT_MAX_MB,
    )

    companion object {
        const val DEFAULT_TIMEOUT_MS = 0L
        const val DEFAULT_MAX_MB = 20
        val TIMEOUTS_MS = listOf(0L, 50L, 100L, 200L)
        val MAX_MB_CHOICES = listOf(5, 10, 20, 50)
    }
}
