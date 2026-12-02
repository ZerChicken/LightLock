package io.github.zerchicken.lightlock.recorder

/**
 * Narrow control surface of the recorder. The UI only talks to this interface, so the
 * accessibility service can later move to its own process without touching the screens.
 */
interface RecorderController {
    /** Starts a session for [caseId]. Returns false if the service is not connected or a session is running. */
    fun start(caseId: String): Boolean

    fun stop()

    /** Writes a numbered marker line into the running session. */
    fun marker()

    /**
     * Captures the structure of the Instagram screen currently shown into the running session.
     * Does nothing if Instagram is not in the foreground. Costly (see SnapshotCapture): explicit use only.
     */
    fun snapshot()
}

/**
 * Position in a route being recorded. [index] is the number of steps started (1-based, so "step 3
 * of 17" is index 3); [caseId] is the case being played, or null once the last step is over.
 */
data class RouteProgress(val index: Int, val count: Int, val caseId: String?)

sealed interface RecorderState {
    data object Idle : RecorderState

    /** [caseId] is the case id, or the route id when a route is being recorded. */
    data class Recording(
        val caseId: String,
        val events: Long,
        val bytes: Long,
        val lastType: String?,
        val route: RouteProgress? = null,
    ) : RecorderState
}
