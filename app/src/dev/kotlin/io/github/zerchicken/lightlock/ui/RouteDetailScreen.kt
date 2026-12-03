package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.cases.Case
import io.github.zerchicken.lightlock.cases.CaseState
import io.github.zerchicken.lightlock.cases.CaseStore
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.recorder.RecorderState
import io.github.zerchicken.lightlock.recorder.SummaryFormat
import io.github.zerchicken.lightlock.routes.Route

@Composable
fun RouteDetailScreen(
    route: Route,
    cases: List<Case>,
    connected: Boolean,
    onBack: () -> Unit,
    onOpenCase: (String) -> Unit,
) {
    val recorderState by Recorder.state.collectAsState()
    val summary by Recorder.lastSummary.collectAsState()
    val states by CaseStore.states.collectAsState()
    val recording = recorderState as? RecorderState.Recording
    val thisRecording = recording != null && recording.caseId == route.id
    val otherRecording = recording != null && !thisRecording
    val progress = if (thisRecording) recording?.route else null
    val finished = summary
    val byId = cases.associateBy { it.id }

    LazyColumn(
        modifier = Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text(stringResource(R.string.back)) } }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "${route.id} · ${route.title}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(text = stringResource(R.string.route_prep_label), style = MaterialTheme.typography.labelLarge)
                Text(text = route.prep, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!connected) ServiceBanner(connected = false)
                Text(text = stringResource(R.string.route_hint), style = MaterialTheme.typography.bodyMedium)
                if (otherRecording) {
                    Text(
                        text = stringResource(R.string.recording_in_progress, recording?.caseId.orEmpty()),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (thisRecording) {
                        Button(onClick = { Recorder.stop() }) { Text(stringResource(R.string.stop)) }
                    } else {
                        Button(
                            enabled = connected && recording == null,
                            onClick = { Recorder.startRoute(route) },
                        ) { Text(stringResource(R.string.start)) }
                    }
                    OutlinedButton(
                        onClick = { Recorder.marker() },
                        enabled = thisRecording && progress?.caseId != null,
                    ) { Text(stringResource(R.string.next_case)) }
                }
                if (recording != null && thisRecording) {
                    Text(
                        text = stringResource(
                            R.string.recording_status,
                            recording.events,
                            recording.bytes / 1024,
                            recording.lastType?.let { SummaryFormat.typeLabel(it) } ?: "-",
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (progress != null) {
            item { CurrentStepCard(progress.index, progress.count, progress.caseId, byId, route) }
        }
        if (!thisRecording && finished != null && finished.caseId == route.id) {
            item { SummaryCard(finished) }
        }

        item { HorizontalDivider() }
        item { Text(text = stringResource(R.string.route_steps_title), style = MaterialTheme.typography.titleSmall) }
        itemsIndexed(route.steps, key = { _, step -> step.caseId }) { index, step ->
            val case = byId[step.caseId]
            val status = (states[step.caseId] ?: CaseState()).status
            val current = progress != null && progress.caseId == step.caseId
            Column(
                modifier = Modifier.fillMaxWidth().clickable { onOpenCase(step.caseId) }.padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = (if (current) "▶ " else "") + "${index + 1}. ${step.caseId} · ${case?.scenario.orEmpty()}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                )
                if (step.hint.isNotEmpty()) {
                    Text(text = step.hint, style = MaterialTheme.typography.bodySmall)
                }
                Text(text = stringResource(status.labelRes()), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun CurrentStepCard(index: Int, count: Int, caseId: String?, byId: Map<String, Case>, route: Route) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (caseId == null) {
                Text(text = stringResource(R.string.route_finished), style = MaterialTheme.typography.titleSmall)
            } else {
                val case = byId[caseId]
                val hint = route.steps.firstOrNull { it.caseId == caseId }?.hint.orEmpty()
                Text(
                    text = stringResource(R.string.route_current_step, index, count, caseId),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(text = case?.scenario.orEmpty(), style = MaterialTheme.typography.bodyMedium)
                if (hint.isNotEmpty()) Text(text = hint, style = MaterialTheme.typography.bodySmall)
                if (!case?.expected.isNullOrEmpty()) {
                    Text(
                        text = stringResource(R.string.route_expected, case?.expected.orEmpty()),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}
