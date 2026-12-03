package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.cases.Case
import io.github.zerchicken.lightlock.cases.CaseFilter
import io.github.zerchicken.lightlock.cases.CaseState
import io.github.zerchicken.lightlock.cases.CaseStatus
import io.github.zerchicken.lightlock.cases.CaseStore
import io.github.zerchicken.lightlock.cases.filtered

@Composable
fun CasesScreen(
    cases: List<Case>,
    sessionCounts: Map<String, Int>,
    recordingCaseId: String?,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val states by CaseStore.states.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var priority by rememberSaveable { mutableStateOf<String?>(null) }
    var statusKey by rememberSaveable { mutableStateOf<String?>(null) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    val activeFilters = listOfNotNull(category, priority, statusKey).size

    val categories = remember(cases) { cases.map { it.category }.filter { it.isNotEmpty() }.distinct() }
    val priorities = remember(cases) { cases.map { it.priority }.filter { it.isNotEmpty() }.distinct().sorted() }
    val filter = CaseFilter(category, priority, statusKey?.let { CaseStatus.fromKey(it) }, query)
    val shown = remember(cases, states, category, priority, statusKey, query) {
        cases.filtered(filter) { id -> (states[id] ?: CaseState()).status }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item { ScreenHeader(title = stringResource(R.string.tab_cases), note = stringResource(R.string.cases_count, shown.size, cases.size)) }
        if (recordingCaseId != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clickable { onOpen(recordingCaseId) },
                ) {
                    Text(
                        text = stringResource(R.string.recording_in_progress, recordingCaseId),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
        item {
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_label)) },
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { filtersOpen = !filtersOpen }) {
                    Text(
                        if (activeFilters == 0) {
                            stringResource(R.string.filters)
                        } else {
                            stringResource(R.string.filters_active, activeFilters)
                        },
                    )
                }
            }
        }
        if (filtersOpen) {
            item { ChipRow(stringResource(R.string.filter_category), categories, category) { category = it } }
            item { ChipRow(stringResource(R.string.filter_priority), priorities, priority) { priority = it } }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Muted(text = stringResource(R.string.filter_status))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = statusKey == null,
                                onClick = { statusKey = null },
                                label = { Text(stringResource(R.string.filter_all)) },
                            )
                        }
                        items(CaseStatus.entries) { s ->
                            FilterChip(
                                selected = statusKey == s.key,
                                onClick = { statusKey = s.key },
                                label = { Text(stringResource(s.labelRes())) },
                            )
                        }
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item { Text(stringResource(R.string.cases_empty)) }
        }
        items(shown, key = { it.id }) { case ->
            CaseRow(
                case = case,
                status = (states[case.id] ?: CaseState()).status,
                sessions = sessionCounts[case.id] ?: 0,
                onClick = { onOpen(case.id) },
            )
        }
    }
}

@Composable
private fun ChipRow(
    label: String,
    values: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Muted(text = label)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selected == null,
                    onClick = { onSelect(null) },
                    label = { Text(stringResource(R.string.filter_all)) },
                )
            }
            items(values) { value ->
                FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(value) })
            }
        }
    }
}

@Composable
private fun CaseRow(case: Case, status: CaseStatus, sessions: Int, onClick: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp)) {
        Row {
            Text(text = case.id, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            if (case.priority.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                Text(text = case.priority, style = MaterialTheme.typography.labelLarge)
            }
        }
        Text(
            text = case.scenario,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Muted(text = stringResource(R.string.case_row_meta, stringResource(status.labelRes()), sessions))
        HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
    }
}
