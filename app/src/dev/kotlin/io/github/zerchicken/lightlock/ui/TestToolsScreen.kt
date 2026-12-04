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
import io.github.zerchicken.lightlock.auto.AutoCatalog
import io.github.zerchicken.lightlock.auto.AutoRun
import io.github.zerchicken.lightlock.cases.CaseCatalog
import io.github.zerchicken.lightlock.cases.SessionNames
import io.github.zerchicken.lightlock.recorder.Recorder
import io.github.zerchicken.lightlock.recorder.RecorderState
import io.github.zerchicken.lightlock.routes.RouteCatalog

private const val TAB_ROUTES = 0
private const val TAB_CASES = 1
private const val TAB_SESSIONS = 2
private const val TAB_SETTINGS = 3

/** The recorder, set aside: routes, cases, sessions and its settings. [onClose] goes back to the blocking home. */
@Composable
fun TestToolsScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val cases = remember { CaseCatalog.load(context) }
    val routes = remember { RouteCatalog.load(context) }
    val autoRoutes = remember { AutoCatalog.load(context) }
    val autoState by AutoRun.state.collectAsState()
    val connected by RecorderService.connected.collectAsState()
    val recorderState by Recorder.state.collectAsState()
    val recording = recorderState as? RecorderState.Recording

    var tab by rememberSaveable { mutableStateOf(TAB_ROUTES) }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var openRouteId by rememberSaveable { mutableStateOf<String?>(null) }
    var sessions by remember { mutableStateOf(Recorder.listSessions()) }

    // The session file is closed before the state flips back to Idle, so the list is complete.
    val autoFinished = autoState is AutoRun.State.Finished
    LaunchedEffect(recording != null, autoFinished) { sessions = Recorder.listSessions() }
    val sessionCounts = remember(sessions) {
        val chains = routes.associate { it.id to it.caseIds } +
            autoRoutes.associate { route -> route.id to route.steps.map { it.caseId } }
        SessionNames.countByCase(sessions.map { it.name }, chains)
    }

    val openCase = openId?.let { id -> cases.firstOrNull { it.id == id } }
    val openRoute = openRouteId?.let { id -> routes.firstOrNull { it.id == id } }
    BackHandler {
        when {
            openCase != null -> openId = null
            openRoute != null -> openRouteId = null
            else -> onClose()
        }
    }

    // A case opened from a route goes back to the route; the route goes back to the list.
    if (openCase != null) {
        CaseDetailScreen(case = openCase, connected = connected, onBack = { openId = null })
        return
    }
    if (openRoute != null) {
        RouteDetailScreen(
            route = openRoute,
            cases = cases,
            connected = connected,
            onBack = { openRouteId = null },
            onOpenCase = { openId = it },
        )
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = false,
                    onClick = onClose,
                    icon = {},
                    label = { Text(stringResource(R.string.tab_blocking)) },
                    alwaysShowLabel = true,
                )
                NavigationBarItem(
                    selected = tab == TAB_ROUTES,
                    onClick = { tab = TAB_ROUTES },
                    icon = {},
                    label = { Text(stringResource(R.string.tab_routes)) },
                    alwaysShowLabel = true,
                )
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
            TAB_CASES -> CasesScreen(
                cases = cases,
                sessionCounts = sessionCounts,
                recordingCaseId = recording?.caseId,
                onOpen = { id ->
                    if (routes.any { it.id == id }) {
                        openRouteId = id
                    } else {
                        openId = id
                    }
                },
                modifier = content,
            )
            TAB_SETTINGS -> SettingsScreen(
                connected = connected,
                recording = recording != null,
                modifier = content,
            )
            else -> RoutesScreen(
                routes = routes,
                autoRoutes = autoRoutes,
                sessionCounts = sessionCounts,
                connected = connected,
                recordingId = recording?.caseId,
                onOpen = { openRouteId = it },
                modifier = content,
            )
        }
    }
}
