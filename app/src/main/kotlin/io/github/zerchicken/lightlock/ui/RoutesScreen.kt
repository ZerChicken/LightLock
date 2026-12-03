package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.auto.AutoRoute
import io.github.zerchicken.lightlock.cases.CaseState
import io.github.zerchicken.lightlock.cases.CaseStatus
import io.github.zerchicken.lightlock.cases.CaseStore
import io.github.zerchicken.lightlock.routes.Route

/** The ordered chains of related cases; this is the main way to run the tests. */
@Composable
fun RoutesScreen(
    routes: List<Route>,
    autoRoutes: List<AutoRoute>,
    sessionCounts: Map<String, Int>,
    connected: Boolean,
    recordingId: String?,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val states by CaseStore.states.collectAsState()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text(text = stringResource(R.string.routes_title), style = MaterialTheme.typography.headlineMedium)
                Text(text = stringResource(R.string.routes_intro), style = MaterialTheme.typography.bodySmall)
                ServiceBanner(connected, Modifier.padding(top = 8.dp))
            }
        }
        item { AutoCard(autoRoutes, connected, recordingId) }
        items(routes, key = { it.id }) { route ->
            val done = route.caseIds.count { (states[it] ?: CaseState()).status == CaseStatus.OK }
            Card(modifier = Modifier.fillMaxWidth().clickable { onOpen(route.id) }) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "${route.id} · ${route.title}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = stringResource(
                            R.string.route_row_meta,
                            route.steps.size,
                            done,
                            sessionCounts[route.id] ?: 0,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (recordingId == route.id) {
                        Text(
                            text = stringResource(R.string.route_recording_now),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}
