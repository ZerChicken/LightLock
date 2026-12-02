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

sealed interface RecorderState {
    data object Idle : RecorderState

    data class Recording(
        val caseId: String,
        val events: Long,
        val bytes: Long,
        val lastType: String?,
    ) : RecorderState
}
