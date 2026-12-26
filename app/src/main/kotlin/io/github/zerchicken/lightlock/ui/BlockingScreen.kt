package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R
import io.github.zerchicken.lightlock.engine.App
import io.github.zerchicken.lightlock.engine.Group
import io.github.zerchicken.lightlock.engine.GroupMode
import io.github.zerchicken.lightlock.engine.Rule
import io.github.zerchicken.lightlock.rules.RulesStore

/** The name of the app as the screens say it. */
fun App.titleRes(): Int = when (this) {
    App.INSTAGRAM -> R.string.app_instagram
    App.YOUTUBE -> R.string.app_youtube
}

/**
 * Home of both editions: the master switch, whether the service is on, then one menu per app, closed at first
 * (« Voir plus » opens it, « Voir moins » closes it). A menu holds the app's rules in groups; an app is added by
 * adding a section here. [controls] is the place for edition-specific buttons, and [appTop] what goes at the very
 * top of an app's open menu (the development edition puts the app's test there).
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
    appTop: @Composable (App) -> Unit = {},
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
        AppSection(App.INSTAGRAM, appTop) {
            GroupBlock(Group.MESSAGES, R.string.group_messages, 0) { enabled ->
                RuleRow(Rule.LAUNCH, R.string.rule_launch_title, enabled)
                RuleRow(Rule.BACK_EXIT, R.string.rule_back_title, enabled)
            }
            GroupBlock(Group.HOME, R.string.group_home, 1) { enabled ->
                val rules by RulesStore.rules.collectAsState()
                RuleRow(Rule.HOME, R.string.rule_home_title, enabled)
                // The limit means something only while Home can be consulted.
                RuleRow(Rule.HOME_LIMIT, R.string.rule_home_limit_title, enabled && !rules.ownSwitch(Rule.HOME), indent = true)
                RuleRow(Rule.HOME_SUGGESTIONS, R.string.rule_home_suggestions_title, enabled && !rules.ownSwitch(Rule.HOME), indent = true)
                RuleRow(Rule.HOME_ADS, R.string.rule_home_ads_title, enabled && !rules.ownSwitch(Rule.HOME), indent = true)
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
        AppSection(App.YOUTUBE, appTop) {
            GroupBlock(Group.SHORTS, R.string.group_shorts, 1) { enabled ->
                RuleRow(Rule.SHORTS_TAB, R.string.rule_shorts_tab_title, enabled)
                RuleRow(Rule.ONE_SHORT, R.string.rule_one_short_title, enabled)
            }
        }
    }
}

/**
 * One app: its name with its own switch and « Voir plus » / « Voir moins », and, when open, [top] (extras of the
 * edition) then its groups. The switch greys the groups out and stops the service listening to the app.
 */
@Composable
private fun AppSection(app: App, top: @Composable (App) -> Unit, groups: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(app.name) { mutableStateOf(false) }
    val master by RulesStore.enabled.collectAsState()
    val off by RulesStore.disabledApps.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // The whole header opens and closes the menu; only the switch keeps its own tap.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { open = !open },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(app.titleRes()),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .weight(1f)
                        .alpha(if (master) 1f else 0.4f),
                )
                Text(
                    text = stringResource(if (open) R.string.section_less else R.string.section_more),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Chevron(up = open, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = app !in off,
                    enabled = master,
                    onCheckedChange = { RulesStore.setApp(app, it) },
                )
            }
            // Closed: three dots say that there is a sub-section below.
            if (!open) MoreDots(modifier = Modifier.align(Alignment.CenterHorizontally))
        }
        if (open) {
            top(app)
            groups()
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
                onCheckedChange = { RulesStore.setEnabled(it) },
            )
        }
    }
}

/**
 * A group: its title and three-position switch, then its rules. [content] is told whether the rules'
 * own switches can be used, that is whether LightLock and the group's app are on and the group is in the
 * neutral position.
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
    val off by RulesStore.disabledApps.collectAsState()
    val usable = master && group.app !in off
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
            ModeSwitch(mode = mode, enabled = usable, onMode = { RulesStore.setMode(group, it) })
        }
        content(usable && mode == GroupMode.CUSTOM)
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

/** How far the sides of the mode switch lean: it is a parallelogram with a point at the bottom left and one at the top right. */
private val ModeSlant = 10.dp
private val ModeColumnWidth = 54.dp

/**
 * Three positions in one slanted band: none of the rules, each as its own switch says, all of them
 * (the middle one is a bar, with a spoken name for screen readers). The chosen position is filled.
 */
@Composable
private fun ModeSwitch(mode: GroupMode, enabled: Boolean, onMode: (GroupMode) -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    val fill = MaterialTheme.colorScheme.primary
    val position = GroupMode.entries.indexOf(mode)
    Row(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.4f)
            .drawBehind { drawModeBand(position, fill, outline) }
            .padding(horizontal = ModeSlant / 2),
    ) {
        ModeOption(GroupMode.OFF, R.string.mode_off, null, mode, enabled, onMode)
        ModeOption(GroupMode.CUSTOM, R.string.mode_custom, R.string.mode_custom_description, mode, enabled, onMode)
        ModeOption(GroupMode.ON, R.string.mode_on, null, mode, enabled, onMode)
    }
}

/**
 * The band behind the three positions, in the order of [GroupMode.entries]: its outline, the two dividers and the
 * chosen position's fill all lean the same way, so the positions are slanted slices of one parallelogram.
 */
private fun DrawScope.drawModeBand(position: Int, fill: Color, outline: Color) {
    val slant = ModeSlant.toPx()
    val line = 1.dp.toPx()
    val step = (size.width - slant) / GroupMode.entries.size
    fun slice(from: Int, to: Int, inset: Float = 0f) = Path().apply {
        moveTo(from * step + slant, inset)
        lineTo(to * step + slant, inset)
        lineTo(to * step, size.height - inset)
        lineTo(from * step, size.height - inset)
        close()
    }
    for (k in 1 until GroupMode.entries.size) {
        drawLine(outline.copy(alpha = 0.5f), Offset(k * step + slant, 0f), Offset(k * step, size.height), strokeWidth = line)
    }
    drawPath(slice(position, position + 1), fill)
    drawPath(slice(0, GroupMode.entries.size, inset = line / 2), outline, style = Stroke(width = line, join = StrokeJoin.Miter))
}

@Composable
private fun ModeOption(
    value: GroupMode,
    label: Int,
    description: Int?,
    current: GroupMode,
    enabled: Boolean,
    onMode: (GroupMode) -> Unit,
) {
    val selected = value == current
    val spoken = description?.let { stringResource(it) }
    Box(
        modifier = Modifier
            .width(ModeColumnWidth)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) { onMode(value) }
            .then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
