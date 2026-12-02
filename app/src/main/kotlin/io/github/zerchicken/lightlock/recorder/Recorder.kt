package io.github.zerchicken.lightlock.recorder

import android.content.Context
import android.os.SystemClock
import io.github.zerchicken.lightlock.accessibility.RecorderService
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

    override fun start(caseId: String): Boolean {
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

        service.setRecording(true)
        w.append(header(id, service, settings), forceFlush = true)
        writer = w
        aggregator = if (settings.compact) ContentChangeAggregator { line -> w.append(line) } else null
        mutableState.value = RecorderState.Recording(id, 0, 0, null)
        return true
    }

    override fun stop() = finish("user")

    override fun marker() = onMarker(SystemClock.uptimeMillis())

    /** [eventUptime] is when the user acted (a key event's own time), not when we got to handle it. */
    fun onMarker(eventUptime: Long) {
        val w = writer ?: return
        markers++
        val t = eventUptime - startUptime
        w.append(JsonObj().str("k", "m").long("t", t).int("n", markers).toString(), forceFlush = true)
        Haptics.confirm(appContext, pulses = 1)
    }

    override fun snapshot() {
        val w = writer ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastSnapshotAt < MIN_SNAPSHOT_INTERVAL_MS) return
        val result = RecorderService.instance?.captureSnapshot(startUptime) ?: return
        lastSnapshotAt = now
        snapshots++
        w.append(result.line, forceFlush = true)
        Haptics.confirm(appContext, pulses = 2)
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
            mutableState.value = RecorderState.Recording(currentCase, events, w.bytesWritten, lastType)
        }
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
        )
        mutableState.value = RecorderState.Idle
    }

    private fun sanitize(raw: String): String =
        raw.trim()
            .uppercase(Locale.ROOT)
            .replace(Regex("[^A-Z0-9_-]"), "-")
            .take(40)
            .ifEmpty { DEFAULT_CASE }

    private fun header(caseId: String, service: RecorderService, settings: RecorderSettings): String {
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
        device.instagramCode?.let { code -> o.str("igName", device.instagramName).long("igCode", code) }
        service.serviceInfo?.let { info ->
            o.int("evMask", info.eventTypes)
                .long("timeoutMs", info.notificationTimeout)
                .int("flags", info.flags)
        }
        return o.bool("compact", settings.compact).int("capMb", settings.maxMb).toString()
    }
}
