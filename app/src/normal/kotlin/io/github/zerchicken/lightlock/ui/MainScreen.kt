package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.zerchicken.lightlock.AppInfo
import io.github.zerchicken.lightlock.AppVersion
import io.github.zerchicken.lightlock.accessibility.LightLockService

/** Normal edition home: the blocking, and nothing else. */
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val version = remember { AppVersion.short(AppInfo.versionName(context)) }
    val connected by LightLockService.connected.collectAsState()

    Scaffold { padding ->
        BlockingScreen(version = version, connected = connected, modifier = Modifier.padding(padding))
    }
}
