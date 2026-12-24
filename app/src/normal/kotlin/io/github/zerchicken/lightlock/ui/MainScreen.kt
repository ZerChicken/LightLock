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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.zerchicken.lightlock.AppInfo
import io.github.zerchicken.lightlock.AppVersion
import io.github.zerchicken.lightlock.accessibility.LightLockService
import io.github.zerchicken.lightlock.disclosure.DisclosureStore

/**
 * Normal edition home: the blocking, and nothing else. Until the disclosure about the accessibility service
 * has been accepted, the disclosure is the only thing shown.
 */
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val version = remember { AppVersion.short(AppInfo.versionName(context)) }
    val connected by LightLockService.connected.collectAsState()
    var accepted by remember { mutableStateOf(DisclosureStore.isAccepted(context)) }

    Scaffold { padding ->
        if (accepted) {
            BlockingScreen(version = version, connected = connected, modifier = Modifier.padding(padding))
        } else {
            DisclosureScreen(
                onAccept = {
                    DisclosureStore.accept(context)
                    accepted = true
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onDecline = { context.findActivity()?.finish() },
                modifier = Modifier.padding(padding),
            )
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
