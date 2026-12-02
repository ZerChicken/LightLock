package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.cases.Case
import io.github.zerchicken.lightlock.cases.CaseStatus
import io.github.zerchicken.lightlock.cases.CaseStore
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.recorder.RecorderState
import io.github.zerchicken.lightlock.recorder.SessionSummary
import io.github.zerchicken.lightlock.recorder.SummaryFormat
import kotlinx.coroutines.delay

@Composable
fun CaseDetailScreen(case: Case, connected: Boolean, onBack: () -> Unit) {
    val recorderState by Recorder.state.collectAsState()
    val summary by Recorder.lastSummary.collectAsState()
    val states by CaseStore.states.collectAsState()
    val recording = recorderState as? RecorderState.Recording
    val thisRecording = recording != null && recording.caseId == case.id
    val otherRecording = recording != null && !thisRecording
    val saved = states[case.id]
    val finished = summary

    var note by rememberSaveable(case.id) { mutableStateOf(saved?.note.orEmpty()) }
    LaunchedEffect(case.id, note) {
        delay(NOTE_SAVE_DELAY_MS)
        if (note != CaseStore.stateOf(case.id).note) CaseStore.update(case.id) { it.copy(note = note) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { TextButton(onClick = onBack) { Text(stringResource(R.string.back)) } }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = case.id, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (case.priority.isNotEmpty()) {
                        Text(text = case.priority, style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (case.category.isNotEmpty()) {
                    Text(text = case.category, style = MaterialTheme.typography.labelLarge)
                }
                Text(text = case.scenario, style = MaterialTheme.typography.titleMedium)
            }
        }
        if (case.expected.isNotEmpty()) item { Field(R.string.expected_label, case.expected) }
        if (case.toValidate.isNotEmpty()) item { Field(R.string.to_validate_label, case.toValidate) }
        if (case.observed.isNotEmpty()) item { Field(R.string.observed_label, case.observed) }

        item { HorizontalDivider() }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!connected) ServiceBanner(connected = false)
                Text(text = stringResource(R.string.record_hint), style = MaterialTheme.typography.bodyMedium)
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
                            onClick = {
                                if (Recorder.start(case.id)) {
                                    CaseStore.update(case.id) {
                                        if (it.status == CaseStatus.TO_TEST) it.copy(status = CaseStatus.IN_PROGRESS) else it
                                    }
                                }
                            },
                        ) { Text(stringResource(R.string.start)) }
                    }
                    OutlinedButton(onClick = { Recorder.marker() }, enabled = thisRecording) {
                        Text(stringResource(R.string.marker))
                    }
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
        if (!thisRecording && finished != null && finished.caseId == case.id) {
            item { SummaryCard(finished) }
        }

        item { HorizontalDivider() }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.status_label), style = MaterialTheme.typography.titleSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CaseStatus.entries) { s ->
                        FilterChip(
                            selected = (saved?.status ?: CaseStatus.TO_TEST) == s,
                            onClick = { CaseStore.update(case.id) { it.copy(status = s) } },
                            label = { Text(stringResource(s.labelRes())) },
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(MAX_NOTE_CHARS) },
                    label = { Text(stringResource(R.string.note_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                )
            }
        }
    }
}

@Composable
private fun Field(labelRes: Int, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = stringResource(labelRes), style = MaterialTheme.typography.labelLarge)
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SummaryCard(summary: SessionSummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = stringResource(R.string.summary_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.summary_duration, SummaryFormat.duration(summary.durationMs)))
            Text(
                stringResource(
                    R.string.summary_events,
                    summary.events,
                    summary.averagePerSecond,
                    summary.peakPerSecond,
                ),
            )
            Text(stringResource(R.string.summary_markers, summary.markers, summary.snapshots))
            if (summary.dropped > 0) Text(stringResource(R.string.summary_dropped, summary.dropped))
            for ((type, count) in summary.typesByCount) {
                Text(
                    text = "$count × ${SummaryFormat.typeLabel(type)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                text = stringResource(R.string.summary_file, summary.fileName),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private const val NOTE_SAVE_DELAY_MS = 500L
private const val MAX_NOTE_CHARS = 2000
