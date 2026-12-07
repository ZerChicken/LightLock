package io.github.zerchicken.lightlock.recorder

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.RecorderService
import io.github.zerchicken.lightlock.auto.ActionFormat
import io.github.zerchicken.lightlock.auto.ActionRecord
import io.github.zerchicken.lightlock.cases.CaseCatalog
import io.github.zerchicken.lightlock.cases.CaseStore
import io.github.zerchicken.lightlock.routes.Route
import io.github.zerchicken.lightlock.routes.RouteRun
import io.github.zerchicken.lightlock.settings.RecorderSettings
import io.github.zerchicken.lightlock.settings.SettingsStore
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process recorder. Everything here runs on the main thread (service callbacks and UI
 * callbacks both arrive there); only file writes go through [SessionWriter]'s own thread.
 */
object Recorder : RecorderController {
    const val INSTAGRAM_PACKAGE = "com.instagram.android"

    private const val FORMAT_VERSION = 1
    private const val UI_INTERVAL_MS = 500L
    private const val DEFAULT_CASE = "LIBRE"
    private const val MIN_SNAPSHOT_INTERVAL_MS = 1000L

    private lateinit var appContext: Context

    private val mutableState = MutableStateFlow<RecorderState>(RecorderState.Idle)
    val state: StateFlow<RecorderState> = mutableState.asStateFlow()

    private val mutableSummary = MutableStateFlow<SessionSummary?>(null)

    /** Summary of the session that ended last; null until one ends, cleared when the next starts. */
    val lastSummary: StateFlow<SessionSummary?> = mutableSummary.asStateFlow()

    private var writer: SessionWriter? = null
    private var currentCase = ""
    private var events = 0L
    private var markers = 0
    private var snapshots = 0
    private var lastSnapshotAt = 0L
    private var aggregator: ContentChangeAggregator? = null
    private var routeRun: RouteRun? = null

    /** True during an automatic run: no toast and no vibration, nobody is looking at the phone. */
    private var auto = false
    private var lastUiEmit = 0L
    private var lastType: String? = null
    private val typeCounts = LinkedHashMap<String, Int>()
    private val perSecond = HashMap<Int, Int>()

    /** Uptime (ms) at which the running session started; matches AccessibilityEvent.eventTime. */
    var startUptime = 0L
        private set

    val isRecording: Boolean get() = writer != null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    val sessionsDir: File get() = File(appContext.filesDir, "sessions")

    fun listSessions(): List<File> =
        sessionsDir.listFiles { f -> f.extension == "jsonl" }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

    override fun start(caseId: String): Boolean = begin(caseId, null, auto = false)

    /**
     * Starts one session for a whole route: its first case begins now, each Volume-down press (or
     * the "next case" button) begins the following one. See docs/FORMAT.md for the marker lines.
     */
    fun startRoute(route: Route): Boolean = begin(route.id, route, auto = false)

    /** Like [startRoute] for an automatic run: quiet, and the header says `"auto":true`. */
    fun startAutoRoute(route: Route): Boolean = begin(route.id, route, auto = true)

    private fun begin(caseId: String, route: Route?, auto: Boolean): Boolean {
        if (writer != null) return false
        val service = RecorderService.instance ?: return false
        val id = sanitize(caseId)
        val settings = SettingsStore.current
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        sessionsDir.mkdirs()
        val w = try {
            SessionWriter(File(sessionsDir, "${id}_$stamp.jsonl"), settings.maxBytes)
        } catch (e: IOException) {
            return false
        }

        currentCase = id
        events = 0
        markers = 0
        snapshots = 0
        lastSnapshotAt = 0
        mutableSummary.value = null
        lastType = null
        lastUiEmit = 0
        typeCounts.clear()
        perSecond.clear()
        startUptime = SystemClock.uptimeMillis()
        routeRun = route?.let { RouteRun(it) }
        this.auto = auto

        service.setRecording(true)
        w.append(header(id, service, settings, route), forceFlush = true)
        writer = w
        aggregator = if (settings.compact) ContentChangeAggregator { line -> w.append(line) } else null
        routeRun?.let { r ->
            writeStepMarker(w, r, 0)
            if (!auto) toastStep(r)
        }
        mutableState.value = RecorderState.Recording(id, 0, 0, null, progress())
        return true
    }

    override fun stop() = finish("user")

    /** Ends the running session with a given reason (`auto`, `auto_abort`, `auto_cancel`). */
    fun stopWith(reason: String) = finish(reason)

    override fun marker() = onMarker(SystemClock.uptimeMillis())

    /** [eventUptime] is when the user acted (a key event's own time), not when we got to handle it. */
    fun onMarker(eventUptime: Long) {
        val w = writer ?: return
        val r = routeRun
        if (r != null) {
            // In a route a "marker" means: the next case starts now (or, after the last one, the end).
            if (!r.advance()) return
            writeStepMarker(w, r, eventUptime - startUptime)
            if (!auto) {
                toastStep(r)
                Haptics.confirm(appContext, pulses = if (r.finished) 3 else 1)
            }
            mutableState.value = RecorderState.Recording(currentCase, events, w.bytesWritten, lastType, progress())
            return
        }
        markers++
        val t = eventUptime - startUptime
        w.append(JsonObj().str("k", "m").long("t", t).int("n", markers).toString(), forceFlush = true)
        if (!auto) Haptics.confirm(appContext, pulses = 1)
    }

    /** Automatic run: the next case of the route starts now (the last call writes the `done` marker). */
    fun nextStep() = onMarker(SystemClock.uptimeMillis())

    override fun snapshot() {
        takeSnapshot(force = false)
    }

    /**
     * Captures the Instagram screen into the session. Returns false when nothing was captured
     * (no session, Instagram not in front, or less than a second since the last snapshot unless [force]).
     */
    fun takeSnapshot(force: Boolean): Boolean {
        val w = writer ?: return false
        val now = SystemClock.uptimeMillis()
        if (!force && now - lastSnapshotAt < MIN_SNAPSHOT_INTERVAL_MS) return false
        val result = RecorderService.instance?.captureSnapshot(startUptime) ?: return false
        lastSnapshotAt = now
        snapshots++
        w.append(result.line, forceFlush = true)
        if (!auto) Haptics.confirm(appContext, pulses = 2)
        return true
    }

    /**
     * Writes an `eng` line: a decision of the blocking engine's host during an engine test (what it saw, what
     * it asked for, how a click ended). Codes only, never anything Instagram shows.
     */
    fun onTrace(what: String, detail: String) {
        val w = writer ?: return
        val line = JsonObj().str("k", "eng").long("t", SystemClock.uptimeMillis() - startUptime)
            .str("w", what).str("d", detail).toString()
        w.append(line)
    }

    /** Writes the `a` line for a scripted action of an automatic run. */
    fun logAction(record: ActionRecord) {
        val w = writer ?: return
        w.append(ActionFormat.line(SystemClock.uptimeMillis() - startUptime, record), forceFlush = true)
    }

    /**
     * Called by the service for each event while recording. [line] is already serialized, or null
     * when compact mode folds this content-change event into [aggregateId]'s per-second count.
     */
    fun onEvent(line: String?, typeName: String, atMs: Long, aggregateId: String? = null) {
        val w = writer ?: return
        if (line != null) w.append(line) else aggregator?.add(atMs, aggregateId)
        events++
        typeCounts[typeName] = (typeCounts[typeName] ?: 0) + 1
        val second = (atMs / 1000).toInt()
        perSecond[second] = (perSecond[second] ?: 0) + 1
        lastType = typeName
        val now = SystemClock.uptimeMillis()
        if (now - lastUiEmit >= UI_INTERVAL_MS) {
            lastUiEmit = now
            mutableState.value = RecorderState.Recording(currentCase, events, w.bytesWritten, lastType, progress())
        }
    }

    private fun progress(): RouteProgress? =
        routeRun?.let { RouteProgress(it.reached, it.route.steps.size, it.currentCaseId) }

    private fun writeStepMarker(w: SessionWriter, r: RouteRun, t: Long) {
        markers++
        val o = JsonObj().str("k", "m").long("t", t).int("n", markers)
        val caseId = r.currentCaseId
        if (caseId != null) o.str("case", caseId) else o.bool("done", true)
        w.append(o.toString(), forceFlush = true)
    }

    /** The user is in Instagram, not looking at LightLock: a toast says which case comes next. */
    private fun toastStep(r: RouteRun) {
        val caseId = r.currentCaseId
        val text = if (caseId == null) {
            appContext.getString(R.string.route_toast_done)
        } else {
            val scenario = CaseCatalog.load(appContext).firstOrNull { it.id == caseId }?.scenario.orEmpty()
            appContext.getString(R.string.route_toast_step, r.reached, r.route.steps.size, caseId, scenario)
        }
        Toast.makeText(appContext, text, Toast.LENGTH_LONG).show()
    }

    /** Called when the service is disabled or destroyed while a session is running. */
    fun onServiceLost() {
        if (writer != null) finish("service_lost")
    }

    private fun finish(reason: String) {
        val w = writer ?: return
        RecorderService.instance?.setRecording(false)
        val duration = SystemClock.uptimeMillis() - startUptime

        val types = JsonObj()
        for ((name, count) in typeCounts) types.int(name, count)
        val seconds = (perSecond.keys.maxOrNull() ?: -1) + 1
        val histogram = IntArray(seconds) { perSecond[it] ?: 0 }

        val summary = JsonObj()
            .str("k", "end")
            .long("t", duration)
            .str("reason", reason)
            .long("events", events)
            .int("markers", markers)
            .int("snapshots", snapshots)
            .long("dropped", w.dropped)
            .raw("types", types.toString())
            .ints("perSec", histogram)
            .toString()

        aggregator?.flush()
        aggregator = null
        w.close(summary)
        writer = null
        val finishedRun = routeRun
        routeRun = null
        finishedRun?.let { ended ->
            // Discovery steps of an automatic run (SCAN-...) are not cases.
            val known = CaseCatalog.load(appContext).map { it.id }.toSet()
            CaseStore.markStarted(ended.route.caseIds.take(ended.reached).filter { it in known })
        }
        mutableSummary.value = SessionSummary(
            caseId = currentCase,
            fileName = w.file.name,
            durationMs = duration,
            events = events,
            markers = markers,
            snapshots = snapshots,
            dropped = w.dropped,
            types = LinkedHashMap(typeCounts),
            perSecond = histogram.toList(),
            stepsReached = finishedRun?.reached ?: 0,
            stepsTotal = finishedRun?.route?.steps?.size ?: 0,
        )
        mutableState.value = RecorderState.Idle
    }

    private fun sanitize(raw: String): String =
        raw.trim()
            .uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9_-]"), "-")
            .take(40)
            .ifEmpty { DEFAULT_CASE }

    private fun header(caseId: String, service: RecorderService, settings: RecorderSettings, route: Route?): String {
        val device = DeviceInfo.collect(appContext)
        val o = JsonObj()
            .str("k", "hdr")
            .int("fmt", FORMAT_VERSION)
            .str("case", caseId)
            .long("wallMs", System.currentTimeMillis())
            .str("mfr", device.manufacturer)
            .str("model", device.model)
            .int("sdk", device.sdk)
            .str("release", device.release)
            .str("locale", device.locale)
            .int("dpi", device.dpi)
            .raw("fontScale", device.fontScale.toString())
        route?.let { o.str("route", it.id).strings("steps", it.caseIds) }
        if (auto) o.bool("auto", true)
        o.str("app", device.appVersionName).long("appCode", device.appVersionCode)
        device.instagramCode?.let { code -> o.str("igName", device.instagramName).long("igCode", code) }
        device.youtubeCode?.let { code -> o.str("ytName", device.youtubeName).long("ytCode", code) }
        service.serviceInfo?.let { info ->
            o.int("evMask", info.eventTypes)
                .long("timeoutMs", info.notificationTimeout)
                .int("flags", info.flags)
        }
        return o.bool("compact", settings.compact).int("capMb", settings.maxMb).toString()
    }
}
