package com.nakibul.hassan.reelsblocker.feature.lock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ChoiceRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GLASS_ACCENT_ALPHA
import com.nakibul.hassan.reelsblocker.core.designsystem.component.IconBadge
import com.nakibul.hassan.reelsblocker.core.designsystem.component.PrimaryButton
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProgressRing
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsChipGrid
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSnackbarHost
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsTopBar
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SecondaryButton
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ValueStepper
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.ui.GlassAlertDialog
import com.nakibul.hassan.reelsblocker.core.ui.PinEntry
import com.nakibul.hassan.reelsblocker.core.ui.PinGlassCard
import com.nakibul.hassan.reelsblocker.core.ui.PinPromptDialog
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import com.nakibul.hassan.reelsblocker.core.ui.SecureWindow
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
    // The PIN is set and the lock is managed here: keep it out of screenshots and safe from overlays.
    SecureWindow()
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
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            ReelsTopBar(
                stringResource(R.string.feature_lock_title),
                stringResource(UiR.string.core_ui_back),
                onBack
            )
        },
        snackbarHost = { ReelsSnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
                    .padding(horizontal = ReelsTokens.spacing.lg, vertical = ReelsTokens.spacing.sm)
                    .readableWidth(),
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
        ) {
            AudienceCard(state.audience, onEvent)
            if (state.audience == Audience.Child) ChildTipsCard()
            PinCard(state, onEvent)
            CommitmentCard(state, onEvent)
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
        IconBadge(icon = icon, container = colors.primary.copy(alpha = GLASS_ACCENT_ALPHA), content = colors.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xxs)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

/** Who uses the phone (ADR-055). Going back to "Myself" is relaxing, so it asks for the PIN. */
@Composable
private fun AudienceCard(
    audience: Audience,
    onEvent: (LockEvent) -> Unit
) {
    ReelsCard {
        CardHeader(
            ReelsIcons.Shield,
            stringResource(R.string.feature_lock_audience_title),
            stringResource(R.string.feature_lock_audience_body)
        )
        Column(
            Modifier.padding(top = ReelsTokens.spacing.md).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
        ) {
            ChoiceRow(
                title = stringResource(R.string.feature_lock_audience_self),
                description = stringResource(R.string.feature_lock_audience_self_desc),
                selected = audience == Audience.Self,
                onClick = { onEvent(LockEvent.SetAudience(Audience.Self)) }
            )
            ChoiceRow(
                title = stringResource(R.string.feature_lock_audience_child),
                description = stringResource(R.string.feature_lock_audience_child_desc),
                selected = audience == Audience.Child,
                onClick = { onEvent(LockEvent.SetAudience(Audience.Child)) }
            )
        }
    }
}

/** What Reels Blocker can't do alone on a child's phone, in plain steps. */
@Composable
private fun ChildTipsCard() {
    ReelsCard {
        CardHeader(
            ReelsIcons.Info,
            stringResource(R.string.feature_lock_tips_title),
            stringResource(R.string.feature_lock_tips_body)
        )
        Column(
            Modifier.padding(top = ReelsTokens.spacing.md),
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
        ) {
            listOf(
                R.string.feature_lock_tip_pin,
                R.string.feature_lock_tip_app_lock,
                R.string.feature_lock_tip_family_link
            ).forEach { tip ->
                Text(
                    stringResource(tip),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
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
                        container = MaterialTheme.colorScheme.primary.copy(alpha = GLASS_ACCENT_ALPHA),
                        content = MaterialTheme.colorScheme.primary,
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
        ReelsChipGrid(
            options = COMMITMENT_CHOICES,
            selected = state.commitmentChoice,
            label = { readableDuration(it) },
            onSelect = { onEvent(LockEvent.ChooseCommitment(it)) },
            modifier = Modifier.padding(vertical = ReelsTokens.spacing.md)
        )
        PrimaryButton(
            text = stringResource(R.string.feature_lock_commit_start, readableDuration(state.commitmentChoice)),
            onClick = { onEvent(LockEvent.ConfirmCommitment(true)) }
        )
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
                    PrimaryButton(stringResource(R.string.feature_lock_pin_change), {
                        onEvent(LockEvent.StartPinSetup)
                    }, Modifier.fillMaxWidth())
                    SecondaryButton(stringResource(R.string.feature_lock_pin_remove), {
                        onEvent(LockEvent.RemovePin)
                    }, Modifier.fillMaxWidth())
                }
            } else if (state.pinSet) {
                SecondaryButton(stringResource(R.string.feature_lock_pin_remove), {
                    onEvent(LockEvent.RemovePin)
                }, Modifier.weight(1f))
                PrimaryButton(stringResource(R.string.feature_lock_pin_change), {
                    onEvent(LockEvent.StartPinSetup)
                }, Modifier.weight(1f))
            } else {
                PrimaryButton(stringResource(R.string.feature_lock_pin_set), {
                    onEvent(LockEvent.StartPinSetup)
                }, Modifier.fillMaxWidth())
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
    GlassAlertDialog(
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

/**
 * Full-screen PIN setup: enter, then confirm, on the same liquid glass card as the PIN prompt
 * (ADR-060). Digits live only in this composable.
 */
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
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            ReelsTopBar(
                title = stringResource(R.string.feature_lock_setup_title),
                backLabel = stringResource(UiR.string.core_ui_cancel),
                onBack = { onEvent(LockEvent.CancelSetup) }
            )
        }
    ) { padding ->
        // Centered when it fits; scrolls when it doesn't (landscape, large text), so the keypad and
        // its confirm key are always reachable.
        BoxWithConstraints(Modifier.padding(padding).fillMaxSize()) {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(ReelsTokens.spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                PinGlassCard(
                    title =
                        stringResource(
                            if (setup.confirming) {
                                R.string.feature_lock_setup_confirm
                            } else {
                                R.string.feature_lock_setup_title
                            }
                        )
                ) {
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
