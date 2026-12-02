package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import io.github.zerchicken.lightlock.recorder.Recorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Accessibility service restricted to Instagram (see res/xml/accessibility_service_config.xml).
 * While no session is running it subscribes to no event type at all, so it does no work.
 */
class RecorderService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        applyInfo(recording = false)
        mutableConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || !Recorder.isRecording) return
        val extracted = EventExtractor.extract(event, Recorder.startUptime, SystemClock.uptimeMillis())
        Recorder.onEvent(extracted.line, extracted.typeName, extracted.atMs)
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

    /** Switches between "no events" (idle) and "all events" (recording). */
    fun setRecording(recording: Boolean) = applyInfo(recording)

    private fun applyInfo(recording: Boolean) {
        val info = serviceInfo ?: return
        info.eventTypes = if (recording) AccessibilityEvent.TYPES_ALL_MASK else 0
        info.notificationTimeout = 0L
        serviceInfo = info
    }

    private fun release() {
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
