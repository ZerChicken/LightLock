package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.recorder.EngineLog
import io.github.zerchicken.lightlock.recorder.KeyCommand
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.recorder.VolumeKeyMapper
import io.github.zerchicken.lightlock.notice.ActiveNotice
import io.github.zerchicken.lightlock.rules.RulesStore
import io.github.zerchicken.lightlock.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Accessibility service restricted to Instagram and YouTube (see res/xml/accessibility_service_config.xml).
 *
 * Three states, which exclude one another:
 * - recording (a session or an automatic test): every event type, key filter on, no blocking, so the
 *   recording shows what Instagram does on its own (except in an engine test, see [setEngineTest]);
 * - blocking (the default, while the master switch is on, see [RulesStore.enabled]): the five event
 *   types the engines need, no key filter, the packages of the apps that are on, same engines as the normal edition;
 * - neither: no event type, no key filter, no work at all.
 */
class RecorderService : AccessibilityService() {
    private val keys = VolumeKeyMapper()
    private val handler = Handler(Looper.getMainLooper())
    private var host: BlockingHosts? = null
    private var recording = false
    private var autoRun = false
    private var engineTest = false
    private var scope: CoroutineScope? = null

    /** Plays scripted actions for the automatic test run; unused otherwise. */
    val automation: AutoExecutor by lazy { AutoExecutor(this) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        recording = false
        autoRun = false
        engineTest = false
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        this.scope = scope
        ActiveNotice.attach(this)
        // The master switch: refresh() applies it now and at every change.
        scope.launch { RulesStore.enabled.collect { refresh() } }
        scope.launch { RulesStore.disabledApps.collect { refresh() } }
        mutableConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!Recorder.isRecording) {
            host?.onEvent(event)
            return
        }
        val extracted = EventExtractor.extract(
            event,
            Recorder.startUptime,
            SystemClock.uptimeMillis(),
            compact = SettingsStore.current.compact,
        )
        Recorder.onEvent(extracted.line, extracted.typeName, extracted.atMs, extracted.sourceId)
        // An engine test records everything and blocks at the same time; the engine hears only its five
        // types, as it does in the normal edition (it takes the time of the last event it heard as silence).
        if (event.eventType and ENGINE_EVENT_TYPES != 0) host?.onEvent(event)
    }

    /**
     * Volume down = marker, Volume up = snapshot, only while recording and only when an app that LightLock
     * limits is in the foreground. The system gives a service about half a second to answer, so the snapshot
     * itself (slow: one IPC call per node) is posted and never run inside this callback.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!Recorder.isRecording) return false
        val decision = keys.onKey(event.keyCode, event.action, event.repeatCount) { limitedAppInForeground() }
        when (decision.command) {
            KeyCommand.MARKER -> Recorder.onMarker(event.eventTime)
            KeyCommand.SNAPSHOT -> handler.post { Recorder.snapshot() }
            null -> Unit
        }
        return decision.consume
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        release()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    /** A session starts or ends: "recording" listens to everything and pauses the blocking. */
    fun setRecording(recording: Boolean) {
        this.recording = recording
        refresh()
    }

    /** An automatic test run starts or ends; blocking stays paused in the gaps between its sessions. */
    fun setAutoRun(running: Boolean) {
        autoRun = running
        refresh()
    }

    /**
     * An engine test of the automatic run starts or ends: the blocking engine works while the session
     * records every event, and its decisions go into the session (see [Recorder.onTrace]). The host lives as
     * long as the test, so that what it takes for silence is the real thing: Instagram being out of sight.
     */
    fun setEngineTest(on: Boolean) {
        engineTest = on
        refresh()
    }

    /** Applies the master switch and the recorder state; runs at every change of either. */
    fun refresh() {
        val blocking = RulesStore.enabled.value && !recording && !autoRun
        val engine = blocking || engineTest
        if (engine && host == null) {
            host = BlockingHosts(this, diagnostics = ::announce, trace = EngineTrace { what, detail -> traceToSession(what, detail) })
        }
        if (!engine) {
            host?.stop()
            host = null
        }
        applyInfo(recording, engine)
        ActiveNotice.sync()
    }

    /** Every decision of the engine goes into the engine log, and into the session if one is recording. */
    private fun traceToSession(what: String, detail: String) {
        EngineLog.add(what, detail)
        Recorder.onTrace(what, detail)
    }

    /** Development edition only: says on screen why a rule could not do its job (a short code, no text). */
    private fun announce(code: String) {
        Toast.makeText(this, getString(R.string.diagnostic_notice, code), Toast.LENGTH_LONG).show()
    }

    /** Captures the active window if it belongs to one of the apps LightLock limits; null otherwise. */
    fun captureSnapshot(startUptime: Long): SnapshotCapture.Result? {
        val root = rootInActiveWindow ?: return null
        return try {
            if (App.fromPackage(root.packageName?.toString()) != null) {
                SnapshotCapture.capture(root, startUptime)
            } else {
                null
            }
        } finally {
            NodeSupport.recycle(root)
        }
    }

    private fun limitedAppInForeground(): Boolean {
        val root = rootInActiveWindow ?: return false
        val inForeground = App.fromPackage(root.packageName?.toString()) != null
        NodeSupport.recycle(root)
        return inForeground
    }

    private fun applyInfo(recording: Boolean, engine: Boolean) {
        val info = serviceInfo ?: return
        info.eventTypes = when {
            recording -> AccessibilityEvent.TYPES_ALL_MASK
            engine && anyAppOn() -> ENGINE_EVENT_TYPES
            else -> 0
        }
        // A session records every app it can be started for; blocking listens to the apps that are on.
        info.packageNames = if (recording || autoRun) App.entries.map { it.packageName }.toTypedArray() else watchedPackages()
        val settings = SettingsStore.current
        info.notificationTimeout = if (recording) settings.timeoutMs else 0L
        var flags = info.flags
        flags = setFlag(flags, AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS, recording)
        flags = setFlag(
            flags,
            AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS,
            recording && settings.includeNotImportant,
        )
        info.flags = flags
        keys.reset()
        serviceInfo = info
    }

    private fun setFlag(flags: Int, flag: Int, on: Boolean): Int = if (on) flags or flag else flags and flag.inv()

    private fun release() {
        scope?.cancel()
        scope = null
        ActiveNotice.detach(this)
        handler.removeCallbacksAndMessages(null)
        host?.stop()
        host = null
        if (instance === this) {
            instance = null
            mutableConnected.value = false
            Recorder.onServiceLost()
        }
    }

    companion object {
        @Volatile
        var instance: RecorderService? = null
            private set

        private val mutableConnected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = mutableConnected.asStateFlow()
    }
}
