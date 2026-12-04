package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Accessibility service of the normal edition, restricted to Instagram (see
 * res/xml/accessibility_service_config.xml). It listens to three kinds of event, which it hands to
 * the blocking engine (see [EngineHost]); outside Instagram the system delivers nothing.
 */
class LightLockService : AccessibilityService() {
    private var host: EngineHost? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        host = EngineHost(this)
        mutableConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null) host?.onEvent(event)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        stopEngine()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        stopEngine()
        super.onDestroy()
    }

    private fun stopEngine() {
        host?.stop()
        host = null
        mutableConnected.value = false
    }

    companion object {
        private val mutableConnected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = mutableConnected.asStateFlow()
    }
}
