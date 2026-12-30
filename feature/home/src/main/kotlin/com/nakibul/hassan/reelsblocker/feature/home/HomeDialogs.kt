package com.nakibul.hassan.reelsblocker.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.nakibul.hassan.reelsblocker.core.designsystem.component.HoldToConfirmButton
import com.nakibul.hassan.reelsblocker.core.designsystem.component.IconBadge
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.ui.GlassAlertDialog
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import kotlinx.coroutines.delay

// Home dialogs: emergency unlock and the accessibility disclosure.

/**
 * Emergency unlock friction (F23): a 10-second wait, then typing a short sentence. Enough to
 * interrupt an impulse, never a trap: the budget and commitment rules are enforced by the domain.
 */
@Composable
internal fun EmergencyUnlockDialog(
    waitSeconds: Int,
    onEvent: (HomeEvent) -> Unit
) {
    val phrase = stringResource(R.string.feature_home_emergency_phrase)
    var typed by rememberSaveable { mutableStateOf("") }
    var wait by rememberSaveable { mutableIntStateOf(waitSeconds) }
    LaunchedEffect(Unit) {
        while (wait > 0) {
            delay(ONE_SECOND_MS)
            wait--
        }
    }
    val matches = typed.trim().equals(phrase, ignoreCase = true)
    GlassAlertDialog(
        onDismissRequest = { onEvent(HomeEvent.ShowEmergency(false)) },
        icon = {
            IconBadge(
                ReelsIcons.LockOpen,
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer
            )
        },
        title = { Text(stringResource(R.string.feature_home_emergency_title), textAlign = TextAlign.Center) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
                Text(stringResource(R.string.feature_home_emergency_body, phrase))
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    enabled = wait == 0,
                    singleLine = true,
                    // Without a label TalkBack only said "edit box".
                    label = { Text(stringResource(R.string.feature_home_emergency_field)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            // Held, not tapped (ADR-075): one more moment to change your mind.
            HoldToConfirmButton(
                text =
                    if (wait > 0) {
                        stringResource(R.string.feature_home_emergency_wait, wait)
                    } else {
                        stringResource(R.string.feature_home_emergency_confirm)
                    },
                onConfirm = { onEvent(HomeEvent.ConfirmEmergency) },
                enabled = wait == 0 && matches
            )
        },
        dismissButton = {
            TextButton(onClick = {
                onEvent(HomeEvent.ShowEmergency(false))
            }) { Text(stringResource(UiR.string.core_ui_cancel)) }
        }
    )
}

/** Prominent disclosure required by Play before sending users to Accessibility settings (brief §4.3). */
@Composable
internal fun DisclosureDialog(onEvent: (HomeEvent) -> Unit) {
    val colors = MaterialTheme.colorScheme
    GlassAlertDialog(
        onDismissRequest = { onEvent(HomeEvent.DisclosureDismissed) },
        icon = {
            IconBadge(
                icon = ReelsIcons.Shield,
                container = colors.primaryContainer,
                content = colors.onPrimaryContainer
            )
        },
        title = { Text(stringResource(R.string.feature_home_disclosure_title), textAlign = TextAlign.Center) },
        text = { Text(stringResource(R.string.feature_home_disclosure_body)) },
        confirmButton = {
            Button(onClick = { onEvent(HomeEvent.DisclosureAccepted) }) {
                Text(stringResource(R.string.feature_home_disclosure_agree))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(HomeEvent.DisclosureDismissed) }) {
                Text(stringResource(R.string.feature_home_disclosure_not_now))
            }
        }
    )
}
