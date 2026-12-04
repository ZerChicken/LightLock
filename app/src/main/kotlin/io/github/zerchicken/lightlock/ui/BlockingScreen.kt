package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.engine.Group
import io.github.zerchicken.lightlock.engine.GroupMode
import io.github.zerchicken.lightlock.engine.Rule
import io.github.zerchicken.lightlock.notice.ActiveNotice
import io.github.zerchicken.lightlock.rules.RulesStore

/**
 * Home of both editions: the master switch, whether the service is on, then the rules in four groups.
 * [controls] is the place for edition-specific buttons.
 *
 * A group has a three-position switch of its own: all rules off, each rule as its own switch says
 * (the neutral position), all rules on. Off or on, the group's switches are greyed out and keep the
 * position they had, so the neutral position finds them as the user left them.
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
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        MasterHeader(version)
        ServiceBanner(connected)
        controls()
        GroupBlock(Group.MESSAGES, R.string.group_messages, 0) { enabled ->
            RuleRow(Rule.LAUNCH, R.string.rule_launch_title, enabled)
            RuleRow(Rule.BACK_EXIT, R.string.rule_back_title, enabled)
        }
        GroupBlock(Group.HOME, R.string.group_home, 1) { enabled ->
            val rules by RulesStore.rules.collectAsState()
            RuleRow(Rule.HOME, R.string.rule_home_title, enabled)
            // The limit means something only while Home can be consulted.
            RuleRow(Rule.HOME_LIMIT, R.string.rule_home_limit_title, enabled && !rules.ownSwitch(Rule.HOME), indent = true)
        }
        GroupBlock(Group.REELS, R.string.group_reels, 2) { enabled ->
            RuleRow(Rule.REELS, R.string.rule_reels_title, enabled)
            RuleRow(Rule.ONE_REEL, R.string.rule_one_title, enabled)
            RuleRow(Rule.EXPLORER, R.string.rule_explorer_title, enabled)
        }
        GroupBlock(Group.SEARCH, R.string.group_search, 3) { enabled ->
            RuleRow(Rule.SEARCH_FIELD, R.string.rule_search_title, enabled)
            RuleRow(Rule.SEARCH_BACK, R.string.rule_search_back_title, enabled)
        }
    }
}

/** The title with the parent switch: while it is off LightLock does nothing to Instagram, whatever the rules say. */
@Composable
private fun MasterHeader(version: String) {
    val enabled by RulesStore.enabled.collectAsState()
    IceSlab {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                // The pale tiles need the strong text color; the usual grey note would be too faint here.
                Text(
                    text = version,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.alpha(0.75f),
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
}

/**
 * A group: its title and three-position switch, then its rules. [content] is told whether the rules'
 * own switches can be used, that is whether LightLock is on and the group is in the neutral position.
 */
@Composable
private fun GroupBlock(
    group: Group,
    title: Int,
    shape: Int,
    content: @Composable ColumnScope.(rulesEnabled: Boolean) -> Unit,
) {
    val rules by RulesStore.rules.collectAsState()
    val master by RulesStore.enabled.collectAsState()
    val mode = rules.mode(group)
    SnowBlock(shape) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            ModeSwitch(mode = mode, enabled = master, onMode = { RulesStore.setMode(group, it) })
        }
        content(master && mode == GroupMode.CUSTOM)
    }
}

/** One rule and its switch, greyed out when it cannot be used; the switch shows its own position, never the group's. */
@Composable
private fun RuleRow(rule: Rule, title: Int, enabled: Boolean, indent: Boolean = false) {
    val rules by RulesStore.rules.collectAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = if (indent) 16.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else 0.4f),
        )
        Switch(
            checked = rules.ownSwitch(rule),
            enabled = enabled,
            onCheckedChange = { RulesStore.set(rule, it) },
        )
    }
}

/** Three positions in one pill: none of the rules, each as its own switch says, all of them. */
@Composable
private fun ModeSwitch(mode: GroupMode, enabled: Boolean, onMode: (GroupMode) -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape),
    ) {
        ModeOption(GroupMode.OFF, R.string.mode_off, mode, enabled, onMode)
        ModeOption(GroupMode.CUSTOM, R.string.mode_custom, mode, enabled, onMode)
        ModeOption(GroupMode.ON, R.string.mode_on, mode, enabled, onMode)
    }
}

@Composable
private fun ModeOption(
    value: GroupMode,
    label: Int,
    current: GroupMode,
    enabled: Boolean,
    onMode: (GroupMode) -> Unit,
) {
    val selected = value == current
    Box(
        modifier = Modifier
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) { onMode(value) }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
