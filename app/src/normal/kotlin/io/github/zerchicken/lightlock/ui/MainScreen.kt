package io.github.zerchicken.lightlock.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.zerchicken.lightlock.AppInfo
import io.github.zerchicken.lightlock.AppVersion
import io.github.zerchicken.lightlock.accessibility.LightLockService
import io.github.zerchicken.lightlock.disclosure.DisclosureStore

/**
 * Normal edition home: the blocking, and nothing else. Until the disclosure about the accessibility service
 * has been accepted, the disclosure is the only thing shown; once accepted, a short tutorial explains how to
 * turn the service on.
 */
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val version = remember { AppVersion.short(AppInfo.versionName(context)) }
    val connected by LightLockService.connected.collectAsState()
    var accepted by remember { mutableStateOf(DisclosureStore.isAccepted(context)) }
    // Right after "I agree": the tutorial, until the service is on or the user says "not now".
    var tutorial by rememberSaveable { mutableStateOf(false) }

    Scaffold { padding ->
        if (!accepted) {
            DisclosureScreen(
                onAccept = {
                    DisclosureStore.accept(context)
                    accepted = true
                    tutorial = true
                },
                onDecline = { context.findActivity()?.finish() },
                modifier = Modifier.padding(padding),
            )
        } else if (tutorial && !connected) {
            TutorialScreen(
                onOpenSettings = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                onLater = { tutorial = false },
                modifier = Modifier.padding(padding),
            )
        } else {
            BlockingScreen(version = version, connected = connected, modifier = Modifier.padding(padding))
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
