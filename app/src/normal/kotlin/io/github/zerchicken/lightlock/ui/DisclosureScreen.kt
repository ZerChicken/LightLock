package io.github.zerchicken.lightlock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.zerchicken.lightlock.R

/**
 * The prominent disclosure and consent screen for the accessibility service, shown before anything sends
 * the user to Android's settings. It says, in this order: what is observed, what is done, what is never
 * done, who stays in control, then what is going to happen. The two buttons are the only ways out: accepting
 * opens the accessibility settings, declining closes the app. Never skipped, never timed out.
 */
@Composable
fun DisclosureScreen(onAccept: () -> Unit, onDecline: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IceSlab(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.disclosure_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.disclosure_intro),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            DisclosureBlock(0, R.string.disclosure_sees_title, R.string.disclosure_sees_body)
            DisclosureBlock(1, R.string.disclosure_does_title, R.string.disclosure_does_body)
            DisclosureBlock(2, R.string.disclosure_never_title, R.string.disclosure_never_body)
            DisclosureBlock(3, R.string.disclosure_control_title, R.string.disclosure_control_body)
            SnowBlock(0) {
                Text(
                    text = stringResource(R.string.disclosure_next_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Step(1, R.string.disclosure_step_1)
                Step(2, R.string.disclosure_step_2)
                Step(3, R.string.disclosure_step_3)
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = onAccept, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.disclosure_accept))
        }
        TextButton(onClick = onDecline, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.disclosure_decline))
        }
    }
}

@Composable
private fun DisclosureBlock(shape: Int, title: Int, body: Int) {
    SnowBlock(shape) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Text(text = stringResource(body), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Step(number: Int, text: Int) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(text = "$number.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(text = stringResource(text), style = MaterialTheme.typography.bodyMedium)
    }
}
