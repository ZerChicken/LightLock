package io.github.zerchicken.lightlock.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.content.FileProvider
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.RecorderService
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.recorder.RecorderState
import java.io.File

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val state by Recorder.state.collectAsState()
    val connected by RecorderService.connected.collectAsState()
    var caseId by rememberSaveable { mutableStateOf("LIBRE") }
    var sessions by remember { mutableStateOf(Recorder.listSessions()) }
    val recording = state as? RecorderState.Recording

    // The session file is closed before the state flips back to Idle, so the list is complete.
    LaunchedEffect(recording != null) { sessions = Recorder.listSessions() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(
                        if (connected) R.string.service_active else R.string.service_inactive,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                if (!connected) {
                    Text(
                        text = stringResource(R.string.restricted_hint),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(onClick = { openAccessibilitySettings(context) }) {
                        Text(stringResource(R.string.open_accessibility_settings))
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = caseId,
                onValueChange = { caseId = it.take(40) },
                enabled = recording == null,
                singleLine = true,
                label = { Text(stringResource(R.string.case_id_label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (recording == null) {
                    Button(onClick = { Recorder.start(caseId) }, enabled = connected) {
                        Text(stringResource(R.string.start))
                    }
                } else {
                    Button(onClick = { Recorder.stop() }) {
                        Text(stringResource(R.string.stop))
                    }
                }
                OutlinedButton(onClick = { Recorder.marker() }, enabled = recording != null) {
                    Text(stringResource(R.string.marker))
                }
            }
        }
        if (recording != null) {
            item {
                Text(
                    text = stringResource(
                        R.string.recording_status,
                        recording.events,
                        recording.bytes / 1024,
                        recording.lastType ?: "-",
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        item {
            HorizontalDivider()
            Text(
                text = stringResource(R.string.sessions_title),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (sessions.isEmpty()) {
            item { Text(stringResource(R.string.sessions_empty)) }
        }
        items(sessions, key = { it.name }) { file ->
            SessionRow(
                file = file,
                onShare = { shareSession(context, file) },
                onDelete = {
                    file.delete()
                    sessions = Recorder.listSessions()
                },
            )
        }
    }
}

@Composable
private fun SessionRow(file: File, onShare: () -> Unit, onDelete: () -> Unit) {
    Column {
        Text(text = file.name, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = stringResource(R.string.session_size, file.length() / 1024),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onShare) { Text(stringResource(R.string.share)) }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete)) }
        }
    }
}

private fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}

private fun shareSession(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
