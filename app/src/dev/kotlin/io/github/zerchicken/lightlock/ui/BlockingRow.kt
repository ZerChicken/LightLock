package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.RecorderService
import io.github.zerchicken.lightlock.settings.SettingsStore

/** The blocking switch, on by default, and what it is doing right now. */
@Composable
fun BlockingRow(connected: Boolean, modifier: Modifier = Modifier) {
    val settings by SettingsStore.settings.collectAsState()
    val running by RecorderService.blocking.collectAsState()
    val status = when {
        !settings.blocking -> R.string.blocking_off
        running -> R.string.blocking_on
        connected -> R.string.blocking_paused
        else -> R.string.blocking_waiting
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.blocking_label),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Muted(text = stringResource(status))
        }
        Switch(
            checked = settings.blocking,
            onCheckedChange = { on ->
                SettingsStore.update { it.copy(blocking = on) }
                RecorderService.instance?.refresh()
            },
        )
    }
}
