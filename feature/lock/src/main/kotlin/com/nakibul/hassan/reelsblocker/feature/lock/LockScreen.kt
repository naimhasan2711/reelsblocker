package com.nakibul.hassan.reelsblocker.feature.lock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.component.IconBadge
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProgressRing
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsTopBar
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ValueStepper
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glassSource
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.component.rememberGlassState
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.ui.PinEntry
import com.nakibul.hassan.reelsblocker.core.ui.PinPromptDialog
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import com.nakibul.hassan.reelsblocker.core.ui.readableDuration
import java.time.Duration

@Composable
fun LockRoute(
    onBack: () -> Unit,
    viewModel: LockViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LockScreen(state = state, onEvent = viewModel::onEvent, onBack = onBack)
}

@Composable
fun LockScreen(
    state: LockUiState,
    onEvent: (LockEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    state.setup?.let {
        PinSetupScreen(it, onEvent, modifier)
        return
    }
    val snackbar = remember { SnackbarHostState() }
    val messageText = state.message?.let { messageText(it) }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            onEvent(LockEvent.MessageShown)
        }
    }
    val glass = rememberGlassState()
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ReelsTopBar(
                stringResource(R.string.feature_lock_title),
                stringResource(UiR.string.core_ui_back),
                onBack,
                glass = glass
            )
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .glassSource(glass)
                    .verticalScroll(rememberScrollState())
                    .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
                    .padding(horizontal = ReelsTokens.spacing.lg, vertical = ReelsTokens.spacing.sm)
                    .readableWidth(),
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
        ) {
            CommitmentCard(state, onEvent)
            PinCard(state, onEvent)
            EmergencyCard(state, onEvent)
        }
    }
    if (state.confirmCommitment) ConfirmCommitmentDialog(state.commitmentChoice, onEvent)
    PinPromptDialog(state.pinPrompt, onSubmit = {
        onEvent(LockEvent.SubmitPin(it))
    }, onDismiss = { onEvent(LockEvent.DismissPin) })
}

@Composable
private fun messageText(message: LockMessage): String =
    when (message) {
        LockMessage.PinSaved -> stringResource(R.string.feature_lock_msg_pin_saved)
        LockMessage.PinRemoved -> stringResource(R.string.feature_lock_msg_pin_removed)
        LockMessage.CommitmentStarted -> stringResource(R.string.feature_lock_msg_commitment)
        LockMessage.CommitmentActive -> stringResource(UiR.string.core_ui_commitment_active)
    }

@Composable
private fun CardHeader(
    icon: Int,
    title: String,
    body: String
) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
        IconBadge(icon = icon, container = colors.primaryContainer, content = colors.onPrimaryContainer)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xxs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun CommitmentCard(
    state: LockUiState,
    onEvent: (LockEvent) -> Unit
) {
    val remaining = state.commitmentRemaining
    ReelsCard(selected = remaining != null) {
        if (remaining != null) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
            ) {
                ProgressRing(
                    progress = 1f,
                    color = MaterialTheme.colorScheme.primary,
                    size =
                        ReelsSizes.heroRing * RING_SCALE
                ) {
                    IconBadge(
                        icon = ReelsIcons.Lock,
                        container = MaterialTheme.colorScheme.primaryContainer,
                        content = MaterialTheme.colorScheme.onPrimaryContainer,
                        size = ReelsSizes.badgeLarge
                    )
                }
                Text(
                    stringResource(R.string.feature_lock_commit_active, readableDuration(remaining)),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
                Text(
                    stringResource(R.string.feature_lock_commit_active_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            return@ReelsCard
        }
        CardHeader(
            ReelsIcons.Lock,
            stringResource(R.string.feature_lock_commit_title),
            stringResource(R.string.feature_lock_commit_body)
        )
        FlowRow(
            modifier = Modifier.padding(vertical = ReelsTokens.spacing.md),
            horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
        ) {
            COMMITMENT_CHOICES.forEach { choice ->
                FilterChip(
                    selected = state.commitmentChoice == choice,
                    onClick = { onEvent(LockEvent.ChooseCommitment(choice)) },
                    label = { Text(readableDuration(choice)) },
                    colors =
                        FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                )
            }
        }
        Button(onClick = { onEvent(LockEvent.ConfirmCommitment(true)) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.feature_lock_commit_start, readableDuration(state.commitmentChoice)))
        }
    }
}

@Composable
private fun PinCard(
    state: LockUiState,
    onEvent: (LockEvent) -> Unit
) {
    ReelsCard {
        CardHeader(
            ReelsIcons.Key,
            stringResource(R.string.feature_lock_pin_title),
            stringResource(if (state.pinSet) R.string.feature_lock_pin_on else R.string.feature_lock_pin_off)
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = ReelsTokens.spacing.md),
            horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
        ) {
            if (state.pinSet && LocalDensity.current.fontScale > STACK_FONT_SCALE) {
                // Large text: full-width buttons stacked, so neither label wraps.
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)) {
                    Button(onClick = { onEvent(LockEvent.StartPinSetup) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.feature_lock_pin_change))
                    }
                    OutlinedButton(onClick = { onEvent(LockEvent.RemovePin) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.feature_lock_pin_remove))
                    }
                }
            } else if (state.pinSet) {
                OutlinedButton(onClick = { onEvent(LockEvent.RemovePin) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_lock_pin_remove))
                }
                Button(onClick = { onEvent(LockEvent.StartPinSetup) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.feature_lock_pin_change))
                }
            } else {
                Button(onClick = { onEvent(LockEvent.StartPinSetup) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.feature_lock_pin_set))
                }
            }
        }
    }
}

@Composable
private fun EmergencyCard(
    state: LockUiState,
    onEvent: (LockEvent) -> Unit
) {
    ReelsCard {
        CardHeader(
            ReelsIcons.LockOpen,
            stringResource(R.string.feature_lock_emergency_title),
            stringResource(R.string.feature_lock_emergency_body)
        )
        ValueStepper(
            value =
                if (state.emergencyUnlocks == 0) {
                    stringResource(R.string.feature_lock_emergency_none)
                } else {
                    pluralStringResource(
                        R.plurals.feature_lock_emergency_value,
                        state.emergencyUnlocks,
                        state.emergencyUnlocks
                    )
                },
            decreaseLabel = stringResource(R.string.feature_lock_decrease),
            increaseLabel = stringResource(R.string.feature_lock_increase),
            onDecrease = { onEvent(LockEvent.ChangeEmergencyUnlocks(-1)) },
            onIncrease = { onEvent(LockEvent.ChangeEmergencyUnlocks(1)) },
            modifier = Modifier.padding(top = ReelsTokens.spacing.md)
        )
    }
}

@Composable
private fun ConfirmCommitmentDialog(
    duration: Duration,
    onEvent: (LockEvent) -> Unit
) {
    AlertDialog(
        onDismissRequest = { onEvent(LockEvent.ConfirmCommitment(false)) },
        icon = {
            IconBadge(
                ReelsIcons.Lock,
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer
            )
        },
        title = {
            Text(
                stringResource(R.string.feature_lock_commit_confirm_title, readableDuration(duration)),
                textAlign = TextAlign.Center
            )
        },
        text = { Text(stringResource(R.string.feature_lock_commit_confirm_body)) },
        confirmButton = {
            Button(onClick = {
                onEvent(LockEvent.StartCommitment)
            }) { Text(stringResource(R.string.feature_lock_commit_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = {
                onEvent(LockEvent.ConfirmCommitment(false))
            }) { Text(stringResource(UiR.string.core_ui_cancel)) }
        }
    )
}

/** Full-screen PIN setup: enter, then confirm. Digits live only in this composable. */
@Composable
private fun PinSetupScreen(
    setup: PinSetup,
    onEvent: (LockEvent) -> Unit,
    modifier: Modifier
) {
    var pin by rememberSaveable(setup.confirming, setup.mismatch) { mutableStateOf("") }
    BackHandler { onEvent(LockEvent.CancelSetup) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ReelsTopBar(
                title = stringResource(R.string.feature_lock_setup_title),
                backLabel = stringResource(UiR.string.core_ui_cancel),
                onBack = { onEvent(LockEvent.CancelSetup) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).fillMaxSize().padding(ReelsTokens.spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.lg, Alignment.CenterVertically)
        ) {
            Text(
                stringResource(
                    if (setup.confirming) R.string.feature_lock_setup_confirm else R.string.feature_lock_setup_title
                ),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            PinEntry(
                pin = pin,
                error = null,
                body =
                    if (setup.mismatch) {
                        stringResource(R.string.feature_lock_setup_mismatch)
                    } else {
                        stringResource(R.string.feature_lock_setup_body)
                    },
                onChange = { pin = it },
                onConfirm = { onEvent(LockEvent.PinEntered(pin)) }
            )
        }
    }
}

private const val RING_SCALE = 0.6f
private const val STACK_FONT_SCALE = 1.3f

@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LockPreview() {
    ReelsTheme { LockScreen(LockUiState(pinSet = true), onEvent = {}, onBack = {}) }
}

@Preview(name = "Committed", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun LockCommittedPreview() {
    ReelsTheme { LockScreen(LockUiState(commitmentRemaining = Duration.ofHours(52)), onEvent = {}, onBack = {}) }
}
