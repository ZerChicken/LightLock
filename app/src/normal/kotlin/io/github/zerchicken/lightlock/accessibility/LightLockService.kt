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
 * Accessibility service of the normal edition, restricted to the apps it limits (see
 * res/xml/accessibility_service_config.xml: Instagram and YouTube). It listens to five kinds of event, which it
 * hands to the host of the app they come from (see [BlockingHosts]); outside those apps the system delivers
 * nothing, and an app whose switch is off is dropped from the packages it listens to. While LightLock is switched
 * off (the master switch) it listens to nothing at all.
 */
class LightLockService : AccessibilityService() {
    private var host: BlockingHosts? = null
    private var scope: CoroutineScope? = null
    private var watching: Job? = null
    private var watchingApps: Job? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        this.scope = scope
        ActiveNotice.attach(this)
        watching = scope.launch { RulesStore.enabled.collect { apply() } }
        watchingApps = scope.launch { RulesStore.disabledApps.collect { apply() } }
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

    /**
     * A switch changed (or the service just connected): start or stop listening, listen to the packages of the apps
     * that are on, and show or hide the notice.
     */
    private fun apply() {
        val enabled = RulesStore.enabled.value
        if (enabled && host == null) host = BlockingHosts(this)
        if (!enabled) {
            host?.stop()
            host = null
        }
        serviceInfo?.let {
            it.eventTypes = if (enabled && anyAppOn()) ENGINE_EVENT_TYPES else 0
            it.packageNames = watchedPackages()
            serviceInfo = it
        }
        ActiveNotice.sync()
    }

    private fun release() {
        watching?.cancel()
        watchingApps?.cancel()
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
