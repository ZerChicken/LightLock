package io.github.zerchicken.lightlock.auto

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.RecorderService
import io.github.zerchicken.lightlock.export.SessionExport
import io.github.zerchicken.lightlock.recorder.Haptics
import io.github.zerchicken.lightlock.recorder.Recorder
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The one-button test run: opens Instagram, plays every scripted route (one session per route,
 * named like the route, e.g. `AUTO-NAV_...jsonl`), then zips the sessions into Downloads.
 * It runs only when the user presses the button. Everything happens on the main thread.
 */
object AutoRun {
    sealed interface State {
        data object Idle : State

        /** [stepNumber] is 0 while Instagram is opening. */
        data class Running(
            val stepNumber: Int,
            val stepCount: Int,
            val caseId: String,
            val actionsDone: Int,
            val actionsTotal: Int,
        ) : State

        data class Finished(val report: AutoReport) : State
    }

    private const val LAUNCH_TIMEOUT_MS = 20_000L
    private const val POLL_MS = 400L
    private const val SETTLE_MS = 3_000L
    private const val ROUTE_SETTLE_MS = 1_000L
    private const val LOST_RECHECKS = 3
    private const val WAKE_MARGIN_MS = 5 * 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private val mutableState = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = mutableState.asStateFlow()

    val running: Boolean get() = job?.isActive == true

    /**
     * Starts the run. Call it from a button press while LightLock is in front: Instagram can only
     * be opened from here, not later from the background.
     */
    fun start(context: Context, routes: List<AutoRoute>) {
        if (running || Recorder.isRecording || routes.isEmpty()) return
        val app = context.applicationContext
        val service = RecorderService.instance
        val instagram = app.packageManager.getLaunchIntentForPackage(Recorder.INSTAGRAM_PACKAGE)
        val refusal = when {
            service == null -> AutoOutcome.NO_SERVICE
            !service.automation.canPerformGestures() -> AutoOutcome.NO_GESTURES
            instagram == null -> AutoOutcome.NO_INSTAGRAM
            else -> null
        }
        if (refusal != null || service == null || instagram == null) {
            mutableState.value = State.Finished(emptyReport(refusal ?: AutoOutcome.NO_SERVICE, routes))
            return
        }
        // The service must listen before Instagram opens, or the system does not report the active window.
        service.setAutoRun(true)
        service.setRecording(true)
        instagram.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(instagram)
        mutableState.value = State.Running(0, stepCount(routes), "", 0, actionCount(routes))
        job = scope.launch { play(app, service, routes) }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Hides the report of the last run. */
    fun dismiss() {
        if (!running) mutableState.value = State.Idle
    }

    private suspend fun play(app: Context, service: RecorderService, routes: List<AutoRoute>) {
        val startedAt = SystemClock.uptimeMillis()
        val tally = AutoTally()
        val sessions = ArrayList<String>()
        val stepsTotal = stepCount(routes)
        val actionsTotal = actionCount(routes)
        var stepsPlayed = 0
        var actionsDone = 0
        var outcome = AutoOutcome.COMPLETED
        var lostAt: String? = null
        val wake = acquireWakeLock(app, routes)
        try {
            if (!awaitInstagram(service)) {
                outcome = AutoOutcome.LAUNCH_TIMEOUT
                return
            }
            delay(SETTLE_MS)
            routes@ for ((routeIndex, route) in routes.withIndex()) {
                if (!Recorder.startAutoRoute(route.toRoute())) {
                    outcome = AutoOutcome.NO_SERVICE
                    break
                }
                delay(ROUTE_SETTLE_MS)
                for ((stepIndex, step) in route.steps.withIndex()) {
                    if (stepIndex > 0) Recorder.nextStep()
                    stepsPlayed++
                    for (action in step.actions) {
                        mutableState.value = State.Running(stepsPlayed, stepsTotal, step.caseId, actionsDone, actionsTotal)
                        if (!Recorder.isRecording) {
                            outcome = AutoOutcome.NO_SERVICE
                            break@routes
                        }
                        val record = playAction(service, action)
                        actionsDone++
                        if (record == null) continue
                        Recorder.logAction(record)
                        tally.add(step.caseId, record)
                        if (record.why == "notInstagram" && confirmLost(service)) {
                            // Leaving Instagram in the very last case is expected (Back from the root).
                            val last = routeIndex == routes.lastIndex && stepIndex == route.steps.lastIndex
                            if (!last) {
                                outcome = AutoOutcome.INSTAGRAM_LOST
                                lostAt = step.caseId
                            }
                            break@routes
                        }
                    }
                }
                Recorder.nextStep()
                endSession("auto", sessions)
            }
        } catch (e: CancellationException) {
            outcome = AutoOutcome.CANCELLED
            throw e
        } finally {
            withContext(NonCancellable) {
                val reason = when (outcome) {
                    AutoOutcome.COMPLETED -> "auto"
                    AutoOutcome.CANCELLED -> "auto_cancel"
                    else -> "auto_abort"
                }
                endSession(reason, sessions)
                service.setAutoRun(false)
                wake?.let { if (it.isHeld) it.release() }
                val report = finish(app, outcome, lostAt, tally, sessions, startedAt, stepsPlayed, stepsTotal)
                mutableState.value = State.Finished(report)
                Haptics.confirm(app, pulses = 3)
                Toast.makeText(app, R.string.auto_toast_done, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Ends the running session, if any, and remembers its file name. */
    private fun endSession(reason: String, sessions: MutableList<String>) {
        if (!Recorder.isRecording) return
        Recorder.stopWith(reason)
        Recorder.lastSummary.value?.fileName?.let { sessions.add(it) }
    }

    /** Plays one scripted action; waits are not logged (the action times show them). */
    private suspend fun playAction(service: RecorderService, action: AutoAction): ActionRecord? {
        val begin = SystemClock.uptimeMillis()
        return when (action) {
            is AutoAction.Wait -> {
                delay(action.ms)
                null
            }
            AutoAction.Snapshot -> {
                val ok = Recorder.takeSnapshot(force = true)
                val why = if (ok) null else if (service.automation.instagramInForeground()) "noSnapshot" else "notInstagram"
                ActionRecord(action, ok, why = why, ms = SystemClock.uptimeMillis() - begin)
            }
            else -> {
                val outcome = service.automation.execute(action)
                ActionRecord(action, outcome.ok, outcome.via, outcome.why, SystemClock.uptimeMillis() - begin)
            }
        }
    }

    private suspend fun awaitInstagram(service: RecorderService): Boolean {
        val deadline = SystemClock.uptimeMillis() + LAUNCH_TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            if (service.automation.instagramInForeground()) return true
            delay(POLL_MS)
        }
        return false
    }

    /** A screen can be briefly unreadable during a transition: only a lasting absence counts. */
    private suspend fun confirmLost(service: RecorderService): Boolean {
        repeat(LOST_RECHECKS) {
            delay(1_000)
            if (service.automation.instagramInForeground()) return false
        }
        return true
    }

    private suspend fun finish(
        app: Context,
        outcome: AutoOutcome,
        lostAt: String?,
        tally: AutoTally,
        sessions: List<String>,
        startedAt: Long,
        stepsPlayed: Int,
        stepsTotal: Int,
    ): AutoReport {
        val (zip, saved) = if (sessions.isEmpty()) {
            Pair<File?, Boolean>(null, false)
        } else {
            withContext(Dispatchers.IO) { zipSessions(app, sessions) }
        }
        return AutoReport(
            outcome = outcome,
            durationMs = SystemClock.uptimeMillis() - startedAt,
            stepsPlayed = stepsPlayed,
            stepsTotal = stepsTotal,
            actionsOk = tally.ok,
            actionsFailed = tally.failed,
            failures = tally.failures,
            lostAt = lostAt,
            sessionNames = sessions,
            zip = zip,
            savedToDownloads = saved,
        )
    }

    /** Zips the run's sessions and copies the archive to Downloads. Call off the main thread. */
    private fun zipSessions(app: Context, sessions: List<String>): Pair<File?, Boolean> {
        return try {
            val zip = SessionExport.createZip(app, sessions.map { File(Recorder.sessionsDir, it) })
            Pair<File?, Boolean>(zip, SessionExport.saveToDownloads(app, zip))
        } catch (e: IOException) {
            Pair<File?, Boolean>(null, false)
        }
    }

    private fun emptyReport(outcome: AutoOutcome, routes: List<AutoRoute>) = AutoReport(
        outcome = outcome,
        durationMs = 0,
        stepsPlayed = 0,
        stepsTotal = stepCount(routes),
        actionsOk = 0,
        actionsFailed = 0,
        failures = emptyList(),
        lostAt = null,
        sessionNames = emptyList(),
        zip = null,
        savedToDownloads = false,
    )

    /** Keeps the screen on while nobody touches the phone. Released when the run ends. */
    @Suppress("DEPRECATION")
    private fun acquireWakeLock(app: Context, routes: List<AutoRoute>): PowerManager.WakeLock? {
        val ms = AutoScripts.estimatedMs(routes.flatMap { it.steps }) + WAKE_MARGIN_MS
        return try {
            app.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ON_AFTER_RELEASE, "LightLock:auto")
                ?.also { it.acquire(ms) }
        } catch (e: SecurityException) {
            null
        }
    }

    fun stepCount(routes: List<AutoRoute>): Int = routes.sumOf { it.steps.size }

    fun actionCount(routes: List<AutoRoute>): Int = routes.sumOf { route -> route.steps.sumOf { it.actions.size } }
}
