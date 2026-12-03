package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import io.github.zerchicken.lightlock.recorder.KeyCommand
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.recorder.VolumeKeyMapper
import io.github.zerchicken.lightlock.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Accessibility service restricted to Instagram (see res/xml/accessibility_service_config.xml).
 * While no session is running it subscribes to no event type and filters no key, so it does no work.
 */
class RecorderService : AccessibilityService() {
    private val keys = VolumeKeyMapper()
    private val handler = Handler(Looper.getMainLooper())

    /** Plays scripted actions for the automatic test run; unused otherwise. */
    val automation: AutoExecutor by lazy { AutoExecutor(this) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        applyInfo(recording = false)
        mutableConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !Recorder.isRecording) return
        val extracted = EventExtractor.extract(
            event,
            Recorder.startUptime,
            SystemClock.uptimeMillis(),
            compact = SettingsStore.current.compact,
        )
        Recorder.onEvent(extracted.line, extracted.typeName, extracted.atMs, extracted.sourceId)
    }

    /**
     * Volume down = marker, Volume up = snapshot, only while recording and only when Instagram is in
     * the foreground. The system gives a service about half a second to answer, so the snapshot
     * itself (slow: one IPC call per node) is posted and never run inside this callback.
     */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!Recorder.isRecording) return false
        val decision = keys.onKey(event.keyCode, event.action, event.repeatCount) { instagramInForeground() }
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

    /** Switches between "idle" (no events, no key filter) and "recording" (all events, key filter). */
    fun setRecording(recording: Boolean) = applyInfo(recording)

    /** Captures the active window if it belongs to Instagram; null otherwise. */
    fun captureSnapshot(startUptime: Long): SnapshotCapture.Result? {
        val root = rootInActiveWindow ?: return null
        return try {
            if (root.packageName?.toString() == Recorder.INSTAGRAM_PACKAGE) {
                SnapshotCapture.capture(root, startUptime)
            } else {
                null
            }
        } finally {
            NodeSupport.recycle(root)
        }
    }

    private fun instagramInForeground(): Boolean {
        val root = rootInActiveWindow ?: return false
        val inForeground = root.packageName?.toString() == Recorder.INSTAGRAM_PACKAGE
        NodeSupport.recycle(root)
        return inForeground
    }

    private fun applyInfo(recording: Boolean) {
        val info = serviceInfo ?: return
        info.eventTypes = if (recording) AccessibilityEvent.TYPES_ALL_MASK else 0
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
        handler.removeCallbacksAndMessages(null)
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
