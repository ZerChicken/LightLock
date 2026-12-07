package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.AppVersion
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.RecorderService
import io.github.zerchicken.lightlock.auto.AutoCatalog
import io.github.zerchicken.lightlock.recorder.DeviceInfo
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.recorder.RecorderState

/**
 * Development edition: the blocking first, the test tooling one button away, and each app's automatic test at
 * the very top of the app's open menu.
 */
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val version = remember { AppVersion.short(DeviceInfo.collect(context).appVersionName) }
    val connected by RecorderService.connected.collectAsState()
    val autoRoutes = remember { AutoCatalog.load(context) }
    val recorderState by Recorder.state.collectAsState()
    val recording = recorderState as? RecorderState.Recording
    var tools by rememberSaveable { mutableStateOf(false) }

    if (tools) {
        TestToolsScreen(onClose = { tools = false })
        return
    }
    Scaffold { padding ->
        BlockingScreen(
            version = version,
            connected = connected,
            modifier = Modifier.padding(padding),
            controls = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedButton(onClick = { tools = true }) { Text(stringResource(R.string.open_test_tools)) }
                }
            },
            appTop = { app -> AutoCard(app, autoRoutes, connected, recording?.caseId) },
        )
    }
}
