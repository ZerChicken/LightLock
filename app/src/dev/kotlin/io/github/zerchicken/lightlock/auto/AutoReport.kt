package io.github.zerchicken.lightlock.auto

import java.io.File

enum class AutoOutcome { COMPLETED, CANCELLED, INSTAGRAM_LOST, NO_SERVICE, NO_GESTURES, NO_INSTAGRAM, LAUNCH_TIMEOUT }

/** One scripted action that did not work. */
data class AutoFailure(val caseId: String, val action: String, val why: String)

/** Counts the actions of a run and keeps the first failures for the report. */
class AutoTally(private val maxFailures: Int = MAX_FAILURES) {
    var ok = 0
        private set
    var failed = 0
        private set

    /** The engine tests' checks (`expect` actions) that held, and those that did not. */
    var checksOk = 0
        private set
    var checksFailed = 0
        private set
    private val kept = ArrayList<AutoFailure>()
    val failures: List<AutoFailure> get() = kept

    fun add(caseId: String, record: ActionRecord) {
        if (record.action is AutoAction.Expect) {
            if (record.ok) checksOk++ else checksFailed++
        }
        if (record.ok) {
            ok++
            return
        }
        failed++
        if (kept.size < maxFailures) kept.add(AutoFailure(caseId, record.action.label, record.why ?: "?"))
    }

    companion object {
        const val MAX_FAILURES = 40
    }
}

/** What the user sees when a run is over. */
data class AutoReport(
    val outcome: AutoOutcome,
    val durationMs: Long,
    val stepsPlayed: Int,
    val stepsTotal: Int,
    val actionsOk: Int,
    val actionsFailed: Int,
    val checksOk: Int = 0,
    val checksFailed: Int = 0,
    val failures: List<AutoFailure>,
    /** Case being played when Instagram left the screen (outcome INSTAGRAM_LOST). */
    val lostAt: String?,
    val sessionNames: List<String>,
    val zip: File?,
    val savedToDownloads: Boolean,
)
