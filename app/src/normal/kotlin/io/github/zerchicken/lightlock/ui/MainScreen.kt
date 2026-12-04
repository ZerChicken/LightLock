package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.AppInfo
import io.github.zerchicken.lightlock.AppVersion
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.LightLockService

/** Normal edition home: the app, its version, whether the service is switched on, what it blocks. */
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val version = remember { AppVersion.short(AppInfo.versionName(context)) }
    val connected by LightLockService.connected.collectAsState()

    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ScreenHeader(title = stringResource(R.string.app_name), note = version)
            ServiceBanner(connected)
            Muted(text = stringResource(R.string.home_intro), style = MaterialTheme.typography.bodyMedium)
            Muted(text = stringResource(R.string.home_active), style = MaterialTheme.typography.bodyMedium)
            Muted(text = stringResource(R.string.home_notice), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
