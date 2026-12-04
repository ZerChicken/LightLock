package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import io.github.zerchicken.lightlock.notice.ActiveNotice
import io.github.zerchicken.lightlock.rules.RulesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Accessibility service of the normal edition, restricted to Instagram (see
 * res/xml/accessibility_service_config.xml). It listens to five kinds of event, which it hands to
 * the blocking engine (see [EngineHost]); outside Instagram the system delivers nothing. While
 * LightLock is switched off (the master switch) it listens to nothing at all.
 */
class LightLockService : AccessibilityService() {
    private var host: EngineHost? = null
    private var scope: CoroutineScope? = null
    private var watching: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        this.scope = scope
        ActiveNotice.attach(this)
        watching = scope.launch { RulesStore.enabled.collect { apply(it) } }
        mutableConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event != null) host?.onEvent(event)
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

    /** The master switch changed (or the service just connected): start or stop listening, and show or hide the notice. */
    private fun apply(enabled: Boolean) {
        if (enabled && host == null) host = EngineHost(this)
        if (!enabled) {
            host?.stop()
            host = null
        }
        serviceInfo?.let {
            it.eventTypes = if (enabled) ENGINE_EVENT_TYPES else 0
            serviceInfo = it
        }
        ActiveNotice.sync()
    }

    private fun release() {
        watching?.cancel()
        scope?.cancel()
        scope = null
        host?.stop()
        host = null
        ActiveNotice.detach(this)
        mutableConnected.value = false
    }

    companion object {
        private val mutableConnected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = mutableConnected.asStateFlow()
    }
}
