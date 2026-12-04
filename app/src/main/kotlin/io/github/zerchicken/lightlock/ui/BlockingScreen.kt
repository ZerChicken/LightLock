package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R

/**
 * Home of both editions: whether the service is on, then what LightLock does to Instagram, what it
 * leaves alone and what it does not cover yet. [controls] is the place for edition-specific buttons.
 */
@Composable
fun BlockingScreen(
    version: String,
    connected: Boolean,
    modifier: Modifier = Modifier,
    controls: @Composable () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(title = stringResource(R.string.app_name), note = version)
        ServiceBanner(connected)
        controls()
        HorizontalDivider()
        Section(stringResource(R.string.rules_title)) {
            Rule(R.string.rule_tabs_title, R.string.rule_tabs_detail)
            Rule(R.string.rule_one_title, R.string.rule_one_detail)
            Rule(R.string.rule_explorer_title, R.string.rule_explorer_detail)
            Rule(R.string.rule_back_title, R.string.rule_back_detail)
        }
        Section(stringResource(R.string.rules_free_title)) {
            Muted(text = stringResource(R.string.rules_free_detail), style = MaterialTheme.typography.bodyMedium)
        }
        Section(stringResource(R.string.rules_todo_title)) {
            Muted(text = stringResource(R.string.rules_todo_detail), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun Rule(title: Int, detail: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = stringResource(title), style = MaterialTheme.typography.titleSmall)
        Muted(text = stringResource(detail), style = MaterialTheme.typography.bodyMedium)
    }
}
