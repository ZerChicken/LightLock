package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.update.UpdateState
import io.github.zerchicken.lightlock.update.Updates
import java.util.Locale

/**
 * The line under the service banner that says where the updates stand. Nothing at rest; it can be touched
 * only when an app update is waiting for a yes.
 */
@Composable
fun UpdateStatus(modifier: Modifier = Modifier) {
    val state by Updates.state.collectAsState()
    val text = when (val s = state) {
        UpdateState.Idle -> return
        UpdateState.Disabled -> stringResource(R.string.update_disabled)
        UpdateState.Checking -> stringResource(R.string.update_checking)
        is UpdateState.Current ->
            if (s.optionalApp != null) stringResource(R.string.update_app_optional, s.optionalApp)
            else stringResource(R.string.update_current, s.version)
        is UpdateState.ConfigUpdated -> stringResource(R.string.update_config_updated, s.version)
        is UpdateState.GivenUp -> stringResource(R.string.update_given_up, s.version)
        is UpdateState.AppAvailable ->
            stringResource(if (s.required) R.string.update_app_required else R.string.update_app_optional, s.version)
        UpdateState.Downloading -> stringResource(R.string.update_downloading)
        UpdateState.NeedsInstallPermission -> stringResource(R.string.update_needs_permission)
        UpdateState.Installing -> stringResource(R.string.update_installing)
        UpdateState.NothingPublished -> stringResource(R.string.update_nothing_published)
        is UpdateState.Failed -> stringResource(R.string.update_failed, s.code)
    }
    val touchable = state is UpdateState.AppAvailable || (state as? UpdateState.Current)?.optionalApp != null
    Muted(
        text = text,
        modifier = if (touchable) modifier.clickable { Updates.openDialog() } else modifier,
    )
}

/** Asks before an app update is downloaded and installed: this is the one thing that never happens by itself. */
@Composable
fun UpdateDialog() {
    val open by Updates.dialogOpen.collectAsState()
    val offer by Updates.offer.collectAsState()
    val context = LocalContext.current
    val current = offer
    if (!open || current == null) return
    val megabytes = String.format(Locale.getDefault(), "%.1f", current.sizeBytes / 1_048_576.0)
    AlertDialog(
        onDismissRequest = { Updates.dismissDialog() },
        title = { Text(stringResource(R.string.update_dialog_title)) },
        text = {
            Text(
                stringResource(
                    if (current.required) R.string.update_dialog_required else R.string.update_dialog_optional,
                    current.version,
                    megabytes,
                ),
            )
        },
        confirmButton = { TextButton(onClick = { Updates.installOffered(context) }) { Text(stringResource(R.string.update_install)) } },
        dismissButton = { TextButton(onClick = { Updates.dismissDialog() }) { Text(stringResource(R.string.update_later)) } },
    )
}

/** The switch that turns the checks off: nothing then goes to GitHub at all. */
@Composable
fun UpdateSwitchRow(modifier: Modifier = Modifier) {
    val enabled by Updates.enabled.collectAsState()
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.update_switch),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = enabled, onCheckedChange = { Updates.setEnabled(it) })
    }
}
