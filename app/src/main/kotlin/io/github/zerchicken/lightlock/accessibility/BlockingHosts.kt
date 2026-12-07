package io.github.zerchicken.lightlock.accessibility

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.rules.RulesStore

/**
 * What a service holds to block: one host per app, and each event goes to the host of the package it comes from.
 * An app whose switch is off hears nothing (the service does not even listen to its package, see [watchedPackages]).
 */
internal class BlockingHosts(
    service: AccessibilityService,
    diagnostics: ((String) -> Unit)? = null,
    trace: EngineTrace? = null,
) {
    private val instagram = EngineHost(service, diagnostics = diagnostics, trace = trace)
    private val youtube = ShortsHost(service, diagnostics = diagnostics, trace = trace)

    fun onEvent(event: AccessibilityEvent) {
        val app = App.fromPackage(event.packageName?.toString()) ?: return
        if (!RulesStore.appEnabled(app)) return
        when (app) {
            App.INSTAGRAM -> instagram.onEvent(event)
            App.YOUTUBE -> youtube.onEvent(event)
        }
    }

    fun stop() {
        instagram.stop()
        youtube.stop()
    }
}

/**
 * The packages a service listens to: those of the apps whose switch is on. When none is, every app is named all
 * the same (an empty list means every package) and the event mask is emptied instead, see [anyAppOn].
 */
internal fun watchedPackages(): Array<String> {
    val on = App.entries.filter { RulesStore.appEnabled(it) }
    return (on.ifEmpty { App.entries }).map { it.packageName }.toTypedArray()
}

/** Whether at least one app is switched on. */
internal fun anyAppOn(): Boolean = App.entries.any { RulesStore.appEnabled(it) }
