package io.github.zerchicken.lightlock.recorder

/** What the user sees after stopping a session. Built from counters kept by [Recorder]. */
data class SessionSummary(
    val caseId: String,
    val fileName: String,
    val durationMs: Long,
    val events: Long,
    val markers: Int,
    val snapshots: Int,
    val dropped: Long,
    val types: Map<String, Int>,
    /** Events received during each second of the session, index 0 = first second. */
    val perSecond: List<Int>,
    /** For a route session: steps started and total steps; 0 and 0 for a single-case session. */
    val stepsReached: Int = 0,
    val stepsTotal: Int = 0,
) {
    val averagePerSecond: Double
        get() = if (durationMs <= 0) 0.0 else events * 1000.0 / durationMs

    val peakPerSecond: Int get() = perSecond.maxOrNull() ?: 0

    /** Types ordered from the most to the least frequent. */
    val typesByCount: List<Pair<String, Int>>
        get() = types.entries.sortedByDescending { it.value }.map { it.key to it.value }
}
