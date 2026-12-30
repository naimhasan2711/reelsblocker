package com.nakibul.hassan.reelsblocker.feature.home

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.component.IconBadge
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalBottomBarInset
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalReelsWindow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProvideScrollTilt
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSnackbarHost
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SectionHeader
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SkeletonBlock
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SkeletonHandoff
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.ui.ObserveAsEffects
import com.nakibul.hassan.reelsblocker.core.ui.PinPromptDialog
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import java.time.Duration

internal val DELAY_PRESETS = listOf(0, 5, 15, 30, 60, 120)

/** Home screen (F1, F2, F6, F17): health, status hero with the master switch, and mode settings. */
@Composable
fun HomeScreenRoute(
    onOpenLock: () -> Unit = {},
    onOpenChannels: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.onEvent(HomeEvent.Resumed)
        onPauseOrDispose { }
    }
    ObserveAsEffects(viewModel.effects) { effect ->
        when (effect) {
            HomeEffect.OpenAccessibilitySettings ->
                context.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )

            HomeEffect.OpenLock -> onOpenLock()
        }
    }
    HomeScreen(state = state, onEvent = viewModel::onEvent, onOpenChannels = onOpenChannels)
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    emergencyWaitSeconds: Int = EMERGENCY_WAIT_SECONDS,
    onOpenChannels: () -> Unit = {}
) {
    val snackbar = remember { SnackbarHostState() }
    val messageText = state.message?.let { messageText(it) }
    LaunchedEffect(state.message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            onEvent(HomeEvent.MessageShown)
        }
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { ReelsSnackbarHost(snackbar) }
    ) { padding ->
        SkeletonHandoff(state.loading, skeleton = { HomeSkeleton() }, modifier = Modifier.padding(padding)) {
            HomeContent(state, onEvent, onOpenChannels = onOpenChannels)
        }
    }
    if (state.showDisclosure) DisclosureDialog(onEvent)
    if (state.showEmergency) EmergencyUnlockDialog(emergencyWaitSeconds, onEvent)
    PinPromptDialog(state.pinPrompt, onSubmit = {
        onEvent(HomeEvent.SubmitPin(it))
    }, onDismiss = { onEvent(HomeEvent.DismissPin) })
}

@Composable
internal fun HomeContent(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    onOpenChannels: () -> Unit = {}
) {
    val spacing = ReelsTokens.spacing
    val window = LocalReelsWindow.current
    val scroll = rememberScrollState()
    ProvideScrollTilt(scroll) {
        Column(
            modifier =
                modifier
                    .verticalScroll(scroll)
                    .padding(horizontal = spacing.lg, vertical = spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (window.twoPane) {
                // Large screens: status on the left, settings on the right.
                Column(
                    Modifier.widthIn(max = TWO_PANE_MAX_WIDTH.dp),
                    verticalArrangement = Arrangement.spacedBy(spacing.md)
                ) {
                    Header(state.forChild)
                    HealthBanner(state.health, onFix = { onEvent(HomeEvent.FixProtection) })
                    ParentPinBanner(state.needsParentPin, onEvent)
                    RecentsTip(state, onEvent)
                    Row(horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                            HeroCard(state, onEvent)
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                            SettingsColumn(state, onEvent, onOpenChannels)
                        }
                    }
                }
            } else {
                Column(Modifier.readableWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                    Header(state.forChild)
                    HealthBanner(state.health, onFix = { onEvent(HomeEvent.FixProtection) })
                    ParentPinBanner(state.needsParentPin, onEvent)
                    RecentsTip(state, onEvent)
                    HeroCard(state, onEvent)
                    SettingsColumn(state, onEvent, onOpenChannels)
                }
            }
            Spacer(Modifier.height(LocalBottomBarInset.current))
        }
    }
}

/** Home's shape while its first state loads: the header, the hero card and the first app cards. */
@Composable
private fun HomeSkeleton() {
    val spacing = ReelsTokens.spacing
    Column(
        Modifier.fillMaxWidth().padding(horizontal = spacing.lg, vertical = spacing.sm).readableWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.md)
    ) {
        SkeletonBlock(Modifier.fillMaxWidth(SKELETON_HEADER_WIDTH).height(SKELETON_HEADER.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(SKELETON_HERO.dp))
        repeat(SKELETON_CARDS) { SkeletonBlock(Modifier.fillMaxWidth().height(SKELETON_CARD.dp)) }
    }
}

private const val SKELETON_HEADER_WIDTH = 0.7f
private const val SKELETON_HEADER = 56
private const val SKELETON_HERO = 400
private const val SKELETON_CARD = 180
private const val SKELETON_CARDS = 2

@Composable
internal fun SettingsColumn(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenChannels: () -> Unit = {}
) {
    SectionHeader(stringResource(R.string.feature_home_apps_label))
    ShortsPlatform.entries.forEach { AppCard(it, state, onEvent, onOpenChannels) }
    PrivacyNote()
}

@Composable
internal fun messageText(message: HomeMessage): String =
    when (message) {
        HomeMessage.CommitmentActive -> stringResource(UiR.string.core_ui_commitment_active)
        HomeMessage.EmergencyUnlocked -> stringResource(R.string.feature_home_emergency_done)
        HomeMessage.NoUnlocksLeft -> stringResource(R.string.feature_home_emergency_none_left)
    }

@Composable
internal fun Header(forChild: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = ReelsTokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
    ) {
        IconBadge(icon = ReelsIcons.Shield, container = colors.primary, content = colors.onPrimary)
        Column {
            Text(
                text = stringResource(R.string.feature_home_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text =
                    stringResource(
                        if (forChild) R.string.feature_home_tagline_child else R.string.feature_home_tagline
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
        }
    }
}

internal const val ALLOWANCE_STEP = 5
internal const val TWO_PANE_MAX_WIDTH = 1100
internal const val EMERGENCY_WAIT_SECONDS = 10
internal const val ONE_SECOND_MS = 1_000L
internal const val MINUTES_PER_HOUR = 60
internal const val DIVIDER_ALPHA = 0.08f

@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Light")
@Preview(name = "Font 2x", fontScale = 2f)
@Preview(name = "RTL", locale = "ar")
@Composable
internal fun HomeScreenOffPreview() {
    ReelsTheme {
        HomeScreen(
            state = HomeUiState(
                loading = false,
                state = BlockingState.Off,
                health = ProtectionHealth(serviceEnabled = false)
            ),
            onEvent = {}
        )
    }
}

@Preview(name = "Limit, dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Limit, light")
@Composable
internal fun HomeScreenLimitPreview() {
    ReelsTheme {
        HomeScreen(
            state =
                HomeUiState(
                    loading = false,
                    state = BlockingState.Active.Counting(
                        7,
                        10,
                        Duration.ZERO,
                        LimitAction.LockAllYouTube,
                        false,
                        false,
                        true
                    ),
                    policy = BlockingPolicy(enabled = true, mode = BlockMode.ShortsLimit()),
                    health = ProtectionHealth(serviceEnabled = true, serviceRunning = true)
                ),
            onEvent = {}
        )
    }
}
