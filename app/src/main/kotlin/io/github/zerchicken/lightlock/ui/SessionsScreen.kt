package io.github.zerchicken.lightlock.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.export.SessionExport
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SessionsScreen(sessions: List<File>, onDeleted: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var toDelete by remember { mutableStateOf<File?>(null) }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val savedTemplate = stringResource(R.string.export_saved)
    val failedText = stringResource(R.string.export_failed)

    // Zipping can take a while for big sessions: build the file off the main thread.
    fun export(toDownloads: Boolean) {
        if (working) return
        working = true
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val zip = SessionExport.createZip(context, sessions)
                    if (toDownloads) {
                        if (SessionExport.saveToDownloads(context, zip)) zip else null
                    } else {
                        zip
                    }
                }.getOrNull()
            }
            working = false
            if (result == null) {
                message = failedText
            } else if (toDownloads) {
                message = savedTemplate.format(result.name)
            } else {
                SessionExport.share(context, result)
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text(text = stringResource(R.string.sessions_title), style = MaterialTheme.typography.headlineMedium) }
        if (sessions.isEmpty()) {
            item { Text(stringResource(R.string.sessions_empty)) }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { export(toDownloads = false) }, enabled = !working) {
                            Text(stringResource(R.string.export_all))
                        }
                        if (SessionExport.canSaveToDownloads) {
                            OutlinedButton(onClick = { export(toDownloads = true) }, enabled = !working) {
                                Text(stringResource(R.string.export_downloads))
                            }
                        }
                    }
                    if (working) Text(stringResource(R.string.export_working), style = MaterialTheme.typography.bodySmall)
                    message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
        items(sessions, key = { it.name }) { file ->
            Column {
                Text(text = file.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = stringResource(R.string.session_size, file.length() / 1024),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { shareSession(context, file) }) { Text(stringResource(R.string.share)) }
                    TextButton(onClick = { toDelete = file }) { Text(stringResource(R.string.delete)) }
                }
                HorizontalDivider()
            }
        }
    }

    toDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(file.name) },
            confirmButton = {
                TextButton(
                    onClick = {
                        file.delete()
                        toDelete = null
                        onDeleted()
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

private fun shareSession(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
