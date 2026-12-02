package io.github.zerchicken.lightlock.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R

/** Service state line; when the service is off, explains how to enable it and links to the settings. */
@Composable
fun ServiceBanner(connected: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(if (connected) R.string.service_active else R.string.service_inactive),
            style = MaterialTheme.typography.titleSmall,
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

private fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}
