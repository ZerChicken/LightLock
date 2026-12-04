package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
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
import io.github.zerchicken.lightlock.auto.AutoRoute
import io.github.zerchicken.lightlock.cases.CaseState
import io.github.zerchicken.lightlock.cases.CaseStatus
import io.github.zerchicken.lightlock.cases.CaseStore
import io.github.zerchicken.lightlock.routes.Route
import io.github.zerchicken.lightlock.settings.SettingsStore

/** Home: the service state, the one-button automatic run, then the manual routes. */
@Composable
fun RoutesScreen(
    routes: List<Route>,
    autoRoutes: List<AutoRoute>,
    sessionCounts: Map<String, Int>,
    connected: Boolean,
    recordingId: String?,
    version: String,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val states by CaseStore.states.collectAsState()

    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
        item {
            Column(modifier = Modifier.padding(bottom = 16.dp)) {
                ScreenHeader(title = stringResource(R.string.app_name), note = version)
                ServiceBanner(connected, Modifier.padding(top = 4.dp))
            }
        }
        item { BlockingRow(connected, Modifier.padding(bottom = 16.dp)) }
        item { AutoCard(autoRoutes, connected, recordingId, Modifier.padding(bottom = 20.dp)) }
        item {
            Muted(
                text = stringResource(R.string.routes_manual),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        items(routes, key = { it.id }) { route ->
            val done = route.caseIds.count { (states[it] ?: CaseState()).status == CaseStatus.OK }
            Column(modifier = Modifier.fillMaxWidth().clickable { onOpen(route.id) }.padding(top = 10.dp)) {
                Text(
                    text = "${route.id} · ${route.title}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val sessionCount = sessionCounts[route.id] ?: 0
                val meta = stringResource(R.string.route_row_meta, route.steps.size, done) +
                    if (sessionCount > 0) stringResource(R.string.route_row_sessions, sessionCount) else ""
                Muted(text = if (recordingId == route.id) stringResource(R.string.route_recording_now) else meta)
                HorizontalDivider(modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

/** The blocking switch, on by default, and what it is doing right now. */
@Composable
private fun BlockingRow(connected: Boolean, modifier: Modifier = Modifier) {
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
