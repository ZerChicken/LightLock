package io.github.zerchicken.lightlock.auto

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.os.SystemClock
import android.widget.Toast
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.RecorderService
import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.engine.BlockingRules
import io.github.zerchicken.lightlock.export.SessionExport
import io.github.zerchicken.lightlock.recorder.Haptics
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.rules.RulesStore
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
 * The one-button test run of an app (Instagram or YouTube, each with its own routes and its own button): opens
 * the app, plays every scripted route (one session per route, named like the route, e.g. `AUTO-NAV_...jsonl`),
 * then zips the sessions into Downloads. It runs only when the user presses the button. Everything happens on the
 * main thread.
 *
 * A route marked `engine` is an engine test: the blocking engine works for real while the session records
 * (its decisions are written as `eng` lines) and the route's `expect` actions check the outcome. The other
 * routes record Instagram alone, with the engine paused. The user's own rules and master switch are put
 * back when the run ends.
 */
object AutoRun {
    sealed interface State {
        data object Idle : State

        /** [stepNumber] is 0 while the app is opening. */
        data class Running(
            val app: App,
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

    /** What the run changes of the user's settings, and gives back at its end. */
    private class Saved(val rules: BlockingRules, val enabled: Boolean, val appsOff: Set<App>)

    /**
     * Starts the run of [app]. Call it from a button press while LightLock is in front: the app can only
     * be opened from here, not later from the background (the service opens it again after that, which
     * Android may refuse: the run says so). A first route that is an engine test is recording before
     * the app opens, so that its session shows the opening itself.
     */
    fun start(context: Context, app: App, routes: List<AutoRoute>) {
        if (running || Recorder.isRecording || routes.isEmpty()) return
        val appContext = context.applicationContext
        val service = RecorderService.instance
        val launchIntent = appContext.packageManager.getLaunchIntentForPackage(app.packageName)
        val refusal = when {
            service == null -> AutoOutcome.NO_SERVICE
            !service.automation.canPerformGestures() -> AutoOutcome.NO_GESTURES
            launchIntent == null -> AutoOutcome.NO_APP
            else -> null
        }
        if (refusal != null || service == null || launchIntent == null) {
            mutableState.value = State.Finished(emptyReport(app, refusal ?: AutoOutcome.NO_SERVICE, routes))
            return
        }
        val saved = Saved(RulesStore.current, RulesStore.enabled.value, RulesStore.disabledApps.value)
        val first = routes.first()
        service.automation.app = app
        service.setAutoRun(true)
        if (routes.any { it.engine }) {
            RulesStore.setEnabled(true)
            RulesStore.setApp(app, true)
        }
        if (first.engine) {
            // The engine listens from now on, so that the first thing it hears is Instagram opening.
            RulesStore.replace(BlockingRules())
            service.setEngineTest(true)
            if (!Recorder.startAutoRoute(first.toRoute())) {
                restore(service, saved)
                mutableState.value = State.Finished(emptyReport(app, AutoOutcome.NO_SERVICE, routes))
                return
            }
            Recorder.onTrace("rules", describe(RulesStore.current, RulesStore.enabled.value))
        } else {
            // The service must listen before Instagram opens, or the system does not report the active window.
            service.setRecording(true)
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        if (first.engine) Recorder.logAction(ActionRecord(AutoAction.Launch, true, via = "button"))
        mutableState.value = State.Running(app, 0, stepCount(routes), "", 0, actionCount(routes))
        job = scope.launch { play(appContext, app, service, routes, saved) }
    }

    fun cancel() {
        job?.cancel()
    }

    /** Hides the report of the last run. */
    fun dismiss() {
        if (!running) mutableState.value = State.Idle
    }

    private suspend fun play(context: Context, app: App, service: RecorderService, routes: List<AutoRoute>, saved: Saved) {
        val startedAt = SystemClock.uptimeMillis()
        val tally = AutoTally()
        val sessions = ArrayList<String>()
        val stepsTotal = stepCount(routes)
        val actionsTotal = actionCount(routes)
        var stepsPlayed = 0
        var actionsDone = 0
        var outcome = AutoOutcome.COMPLETED
        var lostAt: String? = null
        var engineOn = routes.first().engine
        val wake = acquireWakeLock(context, routes)
        try {
            if (!routes.first().engine) {
                if (!awaitApp(service)) {
                    outcome = AutoOutcome.LAUNCH_TIMEOUT
                    return
                }
                delay(SETTLE_MS)
            }
            routes@ for ((routeIndex, route) in routes.withIndex()) {
                // The first route of an engine run is recording already, with Instagram opening.
                if (routeIndex > 0 || !route.engine) {
                    if (route.engine != engineOn) {
                        service.setEngineTest(route.engine)
                        engineOn = route.engine
                    }
                    if (!Recorder.startAutoRoute(route.toRoute())) {
                        outcome = AutoOutcome.NO_SERVICE
                        break
                    }
                    if (routeIndex > 0 && !ensureApp(service, route.steps.first().caseId, tally)) {
                        outcome = AutoOutcome.LAUNCH_TIMEOUT
                        lostAt = route.steps.first().caseId
                        endSession("auto_abort", sessions)
                        break
                    }
                    delay(ROUTE_SETTLE_MS)
                }
                for ((stepIndex, step) in route.steps.withIndex()) {
                    if (stepIndex > 0) Recorder.nextStep()
                    stepsPlayed++
                    // An engine test may have left Instagram on purpose (Back from Messages): bring it back.
                    if (route.engine && stepIndex > 0 && !ensureApp(service, step.caseId, tally)) {
                        outcome = AutoOutcome.LAUNCH_TIMEOUT
                        lostAt = step.caseId
                        break@routes
                    }
                    actions@ for (action in step.actions) {
                        mutableState.value = State.Running(app, stepsPlayed, stepsTotal, step.caseId, actionsDone, actionsTotal)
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
                            // The engine may have sent the user away: the failure is reported, the next case starts afresh.
                            if (route.engine) break@actions
                            // Leaving the app in the very last case is expected (Back from the root).
                            val last = routeIndex == routes.lastIndex && stepIndex == route.steps.lastIndex
                            if (!last) {
                                outcome = AutoOutcome.APP_LOST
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
                restore(service, saved)
                wake?.let { if (it.isHeld) it.release() }
                val report = finish(context, app, outcome, lostAt, tally, sessions, startedAt, stepsPlayed, stepsTotal)
                mutableState.value = State.Finished(report)
                Haptics.confirm(context, pulses = 3)
                Toast.makeText(context, R.string.auto_toast_done, Toast.LENGTH_LONG).show()
            }
        }
    }

    /** Gives back the user's rules and master switch, and lets the service go back to its own business. */
    private fun restore(service: RecorderService, saved: Saved) {
        service.setEngineTest(false)
        service.setAutoRun(false)
        RulesStore.replace(saved.rules)
        RulesStore.replaceApps(saved.appsOff)
        RulesStore.setEnabled(saved.enabled)
    }

    /**
     * Brings the app to the screen if it is not there. Silent when it already is; an opening is written
     * into the session like any action. False when it did not come.
     */
    private suspend fun ensureApp(service: RecorderService, caseId: String, tally: AutoTally): Boolean {
        val record = playAction(service, AutoAction.Launch) ?: return true
        if (record.via != "already") {
            Recorder.logAction(record)
            tally.add(caseId, record)
        }
        return record.ok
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
                val why = if (ok) null else if (service.automation.appInForeground()) "noSnapshot" else "notInstagram"
                ActionRecord(action, ok, why = why, ms = SystemClock.uptimeMillis() - begin)
            }
            is AutoAction.Rules -> {
                val base = if (action.reset) BlockingRules() else RulesStore.current
                val next = action.changes.fold(base) { rules, (rule, on) -> rules.with(rule, on) }
                RulesStore.replace(next)
                action.master?.let { RulesStore.setEnabled(it) }
                Recorder.onTrace("rules", describe(next, RulesStore.enabled.value))
                ActionRecord(action, true, ms = SystemClock.uptimeMillis() - begin)
            }
            else -> {
                val outcome = service.automation.execute(action)
                ActionRecord(action, outcome.ok, outcome.via, outcome.why, SystemClock.uptimeMillis() - begin)
            }
        }
    }

    /**
     * The rules as the session says them: what differs from the defaults, namely the rules switched off
     * (`off=`) or on (`on=`) against their default, and the groups that are not neutral.
     */
    private fun describe(rules: BlockingRules, master: Boolean): String {
        val off = rules.disabledNames().sorted().joinToString(",").ifEmpty { "-" }
        val on = rules.enabledNames().sorted().joinToString(",").ifEmpty { "-" }
        val modes = rules.modeNames().sorted().joinToString(",").ifEmpty { "-" }
        return "master=${if (master) "on" else "off"} off=$off on=$on modes=$modes"
    }

    private suspend fun awaitApp(service: RecorderService): Boolean {
        val deadline = SystemClock.uptimeMillis() + LAUNCH_TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            if (service.automation.appInForeground()) return true
            delay(POLL_MS)
        }
        return false
    }

    /** A screen can be briefly unreadable during a transition: only a lasting absence counts. */
    private suspend fun confirmLost(service: RecorderService): Boolean {
        repeat(LOST_RECHECKS) {
            delay(1_000)
            if (service.automation.appInForeground()) return false
        }
        return true
    }

    private suspend fun finish(
        context: Context,
        app: App,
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
            withContext(Dispatchers.IO) { zipSessions(context, sessions) }
        }
        return AutoReport(
            outcome = outcome,
            durationMs = SystemClock.uptimeMillis() - startedAt,
            stepsPlayed = stepsPlayed,
            stepsTotal = stepsTotal,
            actionsOk = tally.ok,
            actionsFailed = tally.failed,
            checksOk = tally.checksOk,
            checksFailed = tally.checksFailed,
            failures = tally.failures,
            lostAt = lostAt,
            sessionNames = sessions,
            zip = zip,
            savedToDownloads = saved,
            app = app,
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

    private fun emptyReport(app: App, outcome: AutoOutcome, routes: List<AutoRoute>) = AutoReport(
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
        app = app,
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
