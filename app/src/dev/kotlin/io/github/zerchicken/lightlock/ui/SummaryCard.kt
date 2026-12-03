package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.recorder.SessionSummary
import io.github.zerchicken.lightlock.recorder.SummaryFormat

/** What a session recorded: duration, event counts and rates, markers, snapshots, file name. */
@Composable
fun SummaryCard(summary: SessionSummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = stringResource(R.string.summary_title), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.summary_duration, SummaryFormat.duration(summary.durationMs)))
            if (summary.stepsTotal > 0) {
                Text(stringResource(R.string.summary_steps, summary.stepsReached, summary.stepsTotal))
            }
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
