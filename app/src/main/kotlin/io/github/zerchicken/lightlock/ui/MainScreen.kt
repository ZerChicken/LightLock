package io.github.zerchicken.lightlock.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.accessibility.RecorderService
import io.github.zerchicken.lightlock.cases.CaseCatalog
import io.github.zerchicken.lightlock.cases.SessionNames
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.recorder.RecorderState

private const val TAB_CASES = 0
private const val TAB_SESSIONS = 1
private const val TAB_SETTINGS = 2

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val cases = remember { CaseCatalog.load(context) }
    val connected by RecorderService.connected.collectAsState()
    val recorderState by Recorder.state.collectAsState()
    val recording = recorderState as? RecorderState.Recording

    var tab by rememberSaveable { mutableStateOf(TAB_CASES) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var sessions by remember { mutableStateOf(Recorder.listSessions()) }

    // The session file is closed before the state flips back to Idle, so the list is complete.
    LaunchedEffect(recording != null) { sessions = Recorder.listSessions() }
    val sessionCounts = remember(sessions) { SessionNames.countByCase(sessions.map { it.name }) }

    val openCase = openId?.let { id -> cases.firstOrNull { it.id == id } }
    BackHandler(enabled = openCase != null) { openId = null }

    if (openCase != null) {
        CaseDetailScreen(case = openCase, connected = connected, onBack = { openId = null })
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == TAB_CASES,
                    onClick = { tab = TAB_CASES },
                    icon = {},
                    label = { Text(stringResource(R.string.tab_cases)) },
                    alwaysShowLabel = true,
                )
                NavigationBarItem(
                    selected = tab == TAB_SESSIONS,
                    onClick = { tab = TAB_SESSIONS },
                    icon = {},
                    label = { Text(stringResource(R.string.tab_sessions)) },
                    alwaysShowLabel = true,
                )
                NavigationBarItem(
                    selected = tab == TAB_SETTINGS,
                    onClick = { tab = TAB_SETTINGS },
                    icon = {},
                    label = { Text(stringResource(R.string.tab_settings)) },
                    alwaysShowLabel = true,
                )
            }
        },
    ) { padding ->
        val content = Modifier.padding(padding)
        when (tab) {
            TAB_SESSIONS -> SessionsScreen(
                sessions = sessions,
                onDeleted = { sessions = Recorder.listSessions() },
                modifier = content,
            )
            TAB_SETTINGS -> SettingsScreen(
                connected = connected,
                recording = recording != null,
                modifier = content,
            )
            else -> CasesScreen(
                cases = cases,
                sessionCounts = sessionCounts,
                connected = connected,
                recordingCaseId = recording?.caseId,
                onOpen = { openId = it },
                modifier = content,
            )
        }
    }
}
