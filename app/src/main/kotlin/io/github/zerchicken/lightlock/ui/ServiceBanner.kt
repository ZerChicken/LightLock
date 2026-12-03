package io.github.zerchicken.lightlock.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R

private val ActiveDot = Color(0xFF2E9E5B)

/** One line: a dot and "Service actif". When it is off, a button opens the settings and a hint explains the rest. */
@Composable
fun ServiceBanner(connected: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (connected) ActiveDot else MaterialTheme.colorScheme.error, CircleShape),
            )
            Text(
                text = stringResource(if (connected) R.string.service_active else R.string.service_inactive),
                style = MaterialTheme.typography.bodySmall,
            )
            if (!connected) {
                TextButton(onClick = { openAccessibilitySettings(context) }) {
                    Text(stringResource(R.string.service_enable))
                }
            }
        }
        if (!connected) Muted(text = stringResource(R.string.restricted_hint))
    }
}

private fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}
