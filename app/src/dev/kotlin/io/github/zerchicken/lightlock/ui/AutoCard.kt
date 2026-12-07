package io.github.zerchicken.lightlock.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.RecorderService
import io.github.zerchicken.lightlock.auto.AutoOutcome
import io.github.zerchicken.lightlock.auto.AutoReport
import io.github.zerchicken.lightlock.auto.AutoRoute
import io.github.zerchicken.lightlock.auto.AutoRun
import io.github.zerchicken.lightlock.auto.AutoScripts
import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.export.SessionExport

private const val MAX_FAILURES_SHOWN = 8

/**
 * The one-button run of one app, shown at the top of the app's open menu: start, progress, and the report with
 * the zip. Only one run goes at a time, whichever app it is for.
 */
@Composable
fun AutoCard(
    app: App,
    autoRoutes: List<AutoRoute>,
    connected: Boolean,
    recordingId: String?,
    modifier: Modifier = Modifier,
) {
    val state by AutoRun.state.collectAsState()
    val routes = autoRoutes.filter { it.app == app }
    if (routes.isEmpty()) return
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.auto_title_app, stringResource(app.titleRes())),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            val current = state
            when {
                current is AutoRun.State.Running && current.app == app -> AutoRunning(current)
                current is AutoRun.State.Running -> Muted(text = stringResource(R.string.auto_other_running))
                current is AutoRun.State.Finished && current.report.app == app -> AutoReportView(current.report)
                else -> AutoIdle(app, routes, connected, recordingId)
            }
        }
    }
}

@Composable
private fun AutoIdle(app: App, autoRoutes: List<AutoRoute>, connected: Boolean, recordingId: String?) {
    val context = LocalContext.current
    val canGestures = RecorderService.instance?.automation?.canPerformGestures() == true
    val steps = autoRoutes.flatMap { it.steps }.map { it.caseId }
    val cases = steps.count { !it.startsWith("SCAN-") && !it.startsWith("ENG-") }
    val engineTests = steps.count { it.startsWith("ENG-") }
    val minutes = (AutoScripts.estimatedMs(autoRoutes.flatMap { it.steps }) / 60_000.0).toInt().coerceAtLeast(1)

    Muted(text = stringResource(R.string.auto_meta, cases, engineTests, minutes))
    if (!connected) {
        Muted(text = stringResource(R.string.auto_need_service))
    } else if (!canGestures) {
        Muted(text = stringResource(R.string.auto_need_gestures))
        OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
            Text(stringResource(R.string.open_accessibility_settings))
        }
    }
    Button(
        onClick = { AutoRun.start(context, app, autoRoutes) },
        enabled = connected && canGestures && recordingId == null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.auto_start))
    }
}

@Composable
private fun AutoRunning(running: AutoRun.State.Running) {
    val label = if (running.stepNumber == 0) {
        stringResource(R.string.auto_launching, stringResource(running.app.titleRes()))
    } else {
        stringResource(R.string.auto_progress, running.stepNumber, running.stepCount, running.caseId)
    }
    val fraction = if (running.actionsTotal == 0) 0f else running.actionsDone.toFloat() / running.actionsTotal
    Text(text = label, style = MaterialTheme.typography.bodyLarge)
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
    Text(text = stringResource(R.string.auto_running_hint), style = MaterialTheme.typography.bodySmall)
    OutlinedButton(onClick = { AutoRun.cancel() }) { Text(stringResource(R.string.cancel)) }
}

@Composable
private fun AutoReportView(report: AutoReport) {
    val context = LocalContext.current
    Text(text = stringResource(R.string.auto_done_title), style = MaterialTheme.typography.titleSmall)
    Text(text = outcomeText(report), style = MaterialTheme.typography.bodyMedium)
    if (report.stepsPlayed > 0) {
        Text(
            text = stringResource(
                R.string.auto_result,
                report.actionsOk,
                report.actionsFailed,
                (report.durationMs / 60_000L).toInt(),
            ),
            style = MaterialTheme.typography.labelLarge,
        )
    }
    if (report.checksOk + report.checksFailed > 0) {
        Text(
            text = stringResource(R.string.auto_checks, report.checksOk, report.checksFailed),
            style = MaterialTheme.typography.labelLarge,
        )
    }
    if (report.failures.isNotEmpty()) {
        Text(text = stringResource(R.string.auto_failures_title), style = MaterialTheme.typography.titleSmall)
        for (failure in report.failures.take(MAX_FAILURES_SHOWN)) {
            Text(
                text = stringResource(R.string.auto_failure_row, failure.caseId, failure.action, failure.why),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (report.actionsFailed > MAX_FAILURES_SHOWN) {
            Text(text = stringResource(R.string.auto_failures_more), style = MaterialTheme.typography.bodySmall)
        }
    }
    val zip = report.zip
    if (zip != null) {
        val summary = if (report.savedToDownloads) {
            stringResource(R.string.auto_zip_saved, zip.name)
        } else {
            stringResource(R.string.auto_zip_ready, zip.name)
        }
        Text(text = summary, style = MaterialTheme.typography.bodySmall)
        Button(onClick = { SessionExport.share(context, zip) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.auto_share))
        }
    }
    OutlinedButton(onClick = { AutoRun.dismiss() }) { Text(stringResource(R.string.auto_close)) }
}

@Composable
private fun outcomeText(report: AutoReport): String = when (report.outcome) {
    AutoOutcome.COMPLETED -> stringResource(R.string.auto_outcome_completed)
    AutoOutcome.CANCELLED -> stringResource(R.string.auto_outcome_cancelled)
    AutoOutcome.APP_LOST -> stringResource(R.string.auto_outcome_lost, report.lostAt.orEmpty(), stringResource(report.app.titleRes()))
    AutoOutcome.NO_SERVICE -> stringResource(R.string.auto_outcome_no_service)
    AutoOutcome.NO_GESTURES -> stringResource(R.string.auto_outcome_no_gestures)
    AutoOutcome.NO_APP -> stringResource(R.string.auto_outcome_no_app, stringResource(report.app.titleRes()))
    AutoOutcome.LAUNCH_TIMEOUT ->
        if (report.lostAt != null) {
            stringResource(R.string.auto_outcome_launch_case, report.lostAt, stringResource(report.app.titleRes()))
        } else {
            stringResource(R.string.auto_outcome_launch, stringResource(report.app.titleRes()))
        }
}
