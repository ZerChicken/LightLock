package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.AppVersion
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.recorder.DeviceInfo
import io.github.zerchicken.lightlock.recorder.EngineLog
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.settings.RecorderSettings
import io.github.zerchicken.lightlock.settings.SettingsStore

@Composable
fun SettingsScreen(connected: Boolean, recording: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settings by SettingsStore.settings.collectAsState()
    val device = remember { DeviceInfo.collect(context) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { ScreenHeader(title = stringResource(R.string.settings_title)) }
        item { ServiceBanner(connected) }
        item { HorizontalDivider() }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = stringResource(R.string.settings_capture_title), style = MaterialTheme.typography.titleMedium)
                if (recording) Muted(text = stringResource(R.string.settings_locked))
            }
        }
        item {
            ChoiceRow(
                label = stringResource(R.string.timeout_label),
                choices = RecorderSettings.TIMEOUTS_MS,
                selected = settings.timeoutMs,
                text = { stringResource(R.string.timeout_value, it.toInt()) },
                enabled = !recording,
                onSelect = { v -> SettingsStore.update { it.copy(timeoutMs = v) } },
            )
        }
        item {
            SwitchRow(
                label = stringResource(R.string.compact_label),
                hint = stringResource(R.string.compact_hint),
                checked = settings.compact,
                enabled = !recording,
                onChange = { v -> SettingsStore.update { it.copy(compact = v) } },
            )
        }
        item {
            SwitchRow(
                label = stringResource(R.string.non_important_label),
                hint = stringResource(R.string.non_important_hint),
                checked = settings.includeNotImportant,
                enabled = !recording,
                onChange = { v -> SettingsStore.update { it.copy(includeNotImportant = v) } },
            )
        }
        item {
            ChoiceRow(
                label = stringResource(R.string.cap_label),
                choices = RecorderSettings.MAX_MB_CHOICES,
                selected = settings.maxMb,
                text = { stringResource(R.string.cap_value, it) },
                enabled = !recording,
                onSelect = { v -> SettingsStore.update { it.copy(maxMb = v) } },
            )
        }
        item { HorizontalDivider() }
        item { EngineLogCard() }
        item { HorizontalDivider() }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = stringResource(R.string.about_title), style = MaterialTheme.typography.titleMedium)
                Muted(
                    text = stringResource(
                        R.string.about_version,
                        AppVersion.full(device.appVersionName, device.appVersionCode),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Muted(text = stringResource(R.string.device_line, device.manufacturer, device.model, device.release, device.sdk))
                Muted(text = stringResource(R.string.device_display, device.locale, device.dpi, device.fontScale))
                val code = device.instagramCode
                Muted(
                    text = if (code != null) {
                        stringResource(R.string.device_instagram, device.instagramName ?: "?", code)
                    } else {
                        stringResource(R.string.device_instagram_missing)
                    },
                )
                val youtubeCode = device.youtubeCode
                Muted(
                    text = if (youtubeCode != null) {
                        stringResource(R.string.device_youtube, device.youtubeName ?: "?", youtubeCode)
                    } else {
                        stringResource(R.string.device_youtube_missing)
                    },
                )
            }
        }
    }
}

/** The engine's recent decisions, kept in memory: what it did during real use, saved on request as a session. */
@Composable
private fun EngineLogCard() {
    val context = LocalContext.current
    val count by EngineLog.count.collectAsState()
    var saved by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = stringResource(R.string.enginelog_title), style = MaterialTheme.typography.titleMedium)
        Muted(text = stringResource(R.string.enginelog_hint, count))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { saved = EngineLog.saveAsSession(context, Recorder.sessionsDir)?.name.orEmpty() },
                enabled = count > 0,
            ) {
                Text(stringResource(R.string.enginelog_save))
            }
            OutlinedButton(onClick = { EngineLog.clear(); saved = null }, enabled = count > 0) {
                Text(stringResource(R.string.enginelog_clear))
            }
        }
        saved?.let { name ->
            Muted(text = if (name.isEmpty()) stringResource(R.string.enginelog_failed) else stringResource(R.string.enginelog_saved, name))
        }
    }
}

@Composable
private fun <T> ChoiceRow(
    label: String,
    choices: List<T>,
    selected: T,
    text: @Composable (T) -> String,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = label, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in choices) {
                FilterChip(
                    selected = choice == selected,
                    onClick = { onSelect(choice) },
                    enabled = enabled,
                    label = { Text(text(choice)) },
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, hint: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = label, style = MaterialTheme.typography.titleSmall)
            Text(text = hint, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}
