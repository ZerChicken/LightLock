package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Accessibility service of the normal edition, restricted to Instagram (see
 * res/xml/accessibility_service_config.xml). It subscribes to no event: the blocking engine
 * is not written yet, so for now it only lets the app show that it is switched on.
 */
class LightLockService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        mutableConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        mutableConnected.value = false
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        mutableConnected.value = false
        super.onDestroy()
    }

    companion object {
        private val mutableConnected = MutableStateFlow(false)
        val connected: StateFlow<Boolean> = mutableConnected.asStateFlow()
    }
}
