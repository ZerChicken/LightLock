package io.github.zerchicken.lightlock.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R

private enum class PageIcon { LOGO, EYE, ACT, NEVER, CONTROL }

private class Page(val icon: PageIcon, val title: Int, val body: Int)

private val Pages = listOf(
    Page(PageIcon.LOGO, R.string.disclosure_title, R.string.disclosure_intro),
    Page(PageIcon.EYE, R.string.disclosure_sees_title, R.string.disclosure_sees_body),
    Page(PageIcon.ACT, R.string.disclosure_does_title, R.string.disclosure_does_body),
    Page(PageIcon.NEVER, R.string.disclosure_never_title, R.string.disclosure_never_body),
    Page(PageIcon.CONTROL, R.string.disclosure_control_title, R.string.disclosure_control_body),
)

/**
 * The prominent disclosure and consent screen for the accessibility service, shown before anything sends
 * the user to Android's settings. One card in the middle of the screen, one piece of information at a time, in
 * this order: the intro, what is observed, what is done, what is never done, who stays in control. "Next" goes
 * from one to the next; on the last one "I agree" takes its place and "Decline and quit" appears in the
 * space kept for it since the start. Never skipped, never timed out: declining closes the app, accepting
 * leads to the tutorial.
 */
@Composable
fun DisclosureScreen(onAccept: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    var index by rememberSaveable { mutableStateOf(0) }
    val last = index == Pages.lastIndex
    val page = Pages[index]
    BackHandler(enabled = index > 0) { index -= 1 }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IceSlab(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(page.title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                    )
                }
                SnowBlock(index) {
                    PageIconView(page.icon, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp))
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(page.body),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                }
                Dots(count = Pages.size, current = index, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { if (last) onAccept() else index += 1 },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (last) R.string.disclosure_accept else R.string.disclosure_next))
        }
        // The room for "Decline and quit" is there from the first page; the button shows on the last one.
        Box(modifier = Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            if (last) {
                TextButton(onClick = onDecline, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.disclosure_decline))
                }
            }
        }
    }
}

/** What comes after "I agree": three steps to turn the service on, a button that opens the settings. */
@Composable
fun TutorialScreen(onOpenSettings: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IceSlab(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.tutorial_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                    )
                }
                SnowBlock(1) {
                    Step(1, R.string.tutorial_step_1)
                    Step(2, R.string.tutorial_step_2)
                    Step(3, R.string.tutorial_step_3)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.tutorial_open))
        }
        TextButton(onClick = onLater, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Text(stringResource(R.string.tutorial_later))
        }
    }
}

@Composable
private fun Step(number: Int, text: Int) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$number",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Text(text = stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Which page of the disclosure this is: one dot per page, the current one filled. */
@Composable
private fun Dots(count: Int, current: Int, modifier: Modifier = Modifier) {
    val on = MaterialTheme.colorScheme.primary
    val off = MaterialTheme.colorScheme.outlineVariant
    Row(modifier = modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (n in 0 until count) {
            Box(modifier = Modifier.size(8.dp).background(if (n == current) on else off, CircleShape))
        }
    }
}

/** The logo for the intro, then one drawn symbol per page: an eye, a turn back, a crossed circle, a switch. */
@Composable
private fun PageIconView(icon: PageIcon, modifier: Modifier = Modifier) {
    if (icon == PageIcon.LOGO) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_logo),
            contentDescription = null,
            modifier = modifier.size(96.dp).clip(RoundedCornerShape(22.dp)),
        )
        return
    }
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier.size(72.dp)) {
        val w = size.width
        val h = size.height
        val line = Stroke(width = w * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (icon) {
            PageIcon.EYE -> {
                val outline = Path().apply {
                    moveTo(w * 0.06f, h * 0.5f)
                    quadraticTo(w * 0.5f, -h * 0.05f, w * 0.94f, h * 0.5f)
                    quadraticTo(w * 0.5f, h * 1.05f, w * 0.06f, h * 0.5f)
                    close()
                }
                drawPath(outline, color, style = line)
                drawCircle(color, radius = w * 0.14f, center = Offset(w * 0.5f, h * 0.5f))
            }
            PageIcon.ACT -> {
                drawCircle(color, radius = w * 0.46f, center = Offset(w * 0.5f, h * 0.5f), style = line)
                val arrow = Path().apply {
                    moveTo(w * 0.7f, h * 0.5f)
                    lineTo(w * 0.3f, h * 0.5f)
                    moveTo(w * 0.47f, h * 0.33f)
                    lineTo(w * 0.3f, h * 0.5f)
                    lineTo(w * 0.47f, h * 0.67f)
                }
                drawPath(arrow, color, style = line)
            }
            PageIcon.NEVER -> {
                drawCircle(color, radius = w * 0.46f, center = Offset(w * 0.5f, h * 0.5f), style = line)
                drawLine(color, Offset(w * 0.175f, h * 0.175f), Offset(w * 0.825f, h * 0.825f), strokeWidth = line.width, cap = StrokeCap.Round)
            }
            PageIcon.CONTROL -> {
                drawRoundRect(
                    color,
                    topLeft = Offset(w * 0.06f, h * 0.28f),
                    size = Size(w * 0.88f, h * 0.44f),
                    cornerRadius = CornerRadius(h * 0.22f),
                    style = line,
                )
                drawCircle(color, radius = h * 0.13f, center = Offset(w * 0.72f, h * 0.5f))
            }
            PageIcon.LOGO -> Unit
        }
    }
}
