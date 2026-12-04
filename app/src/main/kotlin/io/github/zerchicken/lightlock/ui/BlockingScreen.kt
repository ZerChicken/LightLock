package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.engine.Rule
import io.github.zerchicken.lightlock.notice.ActiveNotice
import io.github.zerchicken.lightlock.rules.RulesStore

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
        MasterRow()
        controls()
        HorizontalDivider()
        Section(stringResource(R.string.rules_title)) {
            RuleRow(Rule.LAUNCH, R.string.rule_launch_title, R.string.rule_launch_detail)
            RuleRow(Rule.HOME, R.string.rule_home_title, R.string.rule_home_detail)
            RuleRow(Rule.REELS, R.string.rule_reels_title, R.string.rule_reels_detail)
            RuleRow(Rule.ONE_REEL, R.string.rule_one_title, R.string.rule_one_detail)
            RuleRow(Rule.EXPLORER, R.string.rule_explorer_title, R.string.rule_explorer_detail)
            RuleRow(Rule.SEARCH_FIELD, R.string.rule_search_title, R.string.rule_search_detail)
            RuleRow(Rule.SEARCH_BACK, R.string.rule_search_back_title, R.string.rule_search_back_detail)
            RuleRow(Rule.BACK_EXIT, R.string.rule_back_title, R.string.rule_back_detail)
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

/** The parent switch: while it is off LightLock does nothing to Instagram, whatever the rules say. */
@Composable
private fun MasterRow() {
    val enabled by RulesStore.enabled.collectAsState()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.master_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Muted(
                text = stringResource(if (enabled) R.string.master_on else R.string.master_off),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Switch(
            checked = enabled,
            onCheckedChange = {
                RulesStore.setEnabled(it)
                ActiveNotice.sync()
            },
        )
    }
}

/** One rule with its switch: every rule is on until the user turns it off; all are idle while LightLock is off. */
@Composable
private fun RuleRow(rule: Rule, title: Int, detail: Int) {
    val rules by RulesStore.rules.collectAsState()
    val enabled by RulesStore.enabled.collectAsState()
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = stringResource(title), style = MaterialTheme.typography.titleSmall)
            Muted(text = stringResource(detail), style = MaterialTheme.typography.bodyMedium)
        }
        Switch(checked = rules.isOn(rule), enabled = enabled, onCheckedChange = { RulesStore.set(rule, it) })
    }
}
