package com.nakibul.hassan.reelsblocker.feature.home

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.component.IconBadge
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalBottomBarInset
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalReelsWindow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProgressRing
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsChip
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsChipGrid
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSegmented
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSwitch
import com.nakibul.hassan.reelsblocker.core.designsystem.component.RollingText
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SectionHeader
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusBanner
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusPill
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusTone
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SwitchRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ValueStepper
import com.nakibul.hassan.reelsblocker.core.designsystem.component.breathing
import com.nakibul.hassan.reelsblocker.core.designsystem.component.formatCountdown
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.component.switchRowSemantics
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.tabularFigures
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.BlockingPolicy
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.PhoneBrand
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.ui.GlassAlertDialog
import com.nakibul.hassan.reelsblocker.core.ui.KeepAliveDialog
import com.nakibul.hassan.reelsblocker.core.ui.ObserveAsEffects
import com.nakibul.hassan.reelsblocker.core.ui.PinPromptDialog
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import com.nakibul.hassan.reelsblocker.core.ui.openKeepAliveSettings
import com.nakibul.hassan.reelsblocker.core.ui.rememberCountdown
import java.time.Duration
import kotlinx.coroutines.delay

private val DELAY_PRESETS = listOf(0, 5, 15, 30, 60, 120)

/** Home screen (F1, F2, F6, F17): health, status hero with the master switch, and mode settings. */
@Composable
fun HomeScreenRoute(
    onOpenLock: () -> Unit = {},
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
    HomeScreen(state = state, onEvent = viewModel::onEvent)
}

@Composable
fun HomeScreen(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier,
    emergencyWaitSeconds: Int = EMERGENCY_WAIT_SECONDS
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
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            HomeContent(state, onEvent, Modifier.padding(padding))
        }
    }
    if (state.showDisclosure) DisclosureDialog(onEvent)
    if (state.showEmergency) EmergencyUnlockDialog(emergencyWaitSeconds, onEvent)
    PinPromptDialog(state.pinPrompt, onSubmit = {
        onEvent(HomeEvent.SubmitPin(it))
    }, onDismiss = { onEvent(HomeEvent.DismissPin) })
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = ReelsTokens.spacing
    val window = LocalReelsWindow.current
    Column(
        modifier =
            modifier
                .verticalScroll(rememberScrollState())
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
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.lg)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        HeroCard(state, onEvent)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                        SettingsColumn(state, onEvent)
                    }
                }
            }
        } else {
            Column(Modifier.readableWidth(), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                Header(state.forChild)
                HealthBanner(state.health, onFix = { onEvent(HomeEvent.FixProtection) })
                ParentPinBanner(state.needsParentPin, onEvent)
                HeroCard(state, onEvent)
                SettingsColumn(state, onEvent)
            }
        }
        Spacer(Modifier.height(LocalBottomBarInset.current))
    }
}

@Composable
private fun SettingsColumn(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit
) {
    SectionHeader(stringResource(R.string.feature_home_apps_label))
    ShortsPlatform.entries.forEach { AppCard(it, state, onEvent) }
    PrivacyNote()
}

@Composable
private fun messageText(message: HomeMessage): String =
    when (message) {
        HomeMessage.CommitmentActive -> stringResource(UiR.string.core_ui_commitment_active)
        HomeMessage.EmergencyUnlocked -> stringResource(R.string.feature_home_emergency_done)
        HomeMessage.NoUnlocksLeft -> stringResource(R.string.feature_home_emergency_none_left)
    }

@Composable
private fun Header(forChild: Boolean) {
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

@Composable
private fun HealthBanner(
    health: ProtectionHealth,
    onFix: () -> Unit
) {
    val problem =
        when {
            !health.serviceEnabled ->
                Triple(
                    R.string.feature_home_health_disabled_title,
                    R.string.feature_home_health_disabled,
                    StatusTone.Danger
                )

            !health.serviceRunning ->
                Triple(
                    R.string.feature_home_health_not_running_title,
                    R.string.feature_home_health_not_running,
                    StatusTone.Danger
                )

            health.detectionNeedsUpdate ->
                Triple(
                    R.string.feature_home_health_needs_update_title,
                    R.string.feature_home_health_needs_update,
                    StatusTone.Warning
                )

            else -> null
        } ?: return
    val (title, body, tone) = problem
    StatusBanner(
        title = stringResource(title),
        body = stringResource(body),
        tone = tone,
        action =
            if (tone == StatusTone.Danger) {
                {
                    val semantic = ReelsTokens.semanticColors
                    Button(
                        onClick = onFix,
                        colors =
                            ButtonDefaults.buttonColors(
                                containerColor = semantic.onDangerContainer,
                                contentColor = semantic.dangerContainer
                            ),
                        modifier = Modifier.padding(
                            top = ReelsTokens.spacing.sm
                        ).heightIn(min = ReelsTokens.spacing.minTouchTarget)
                    ) { Text(stringResource(R.string.feature_home_fix)) }
                    KeepAliveLink()
                }
            } else {
                null
            }
    )
}

/**
 * On phones whose battery manager closes apps (ADR-056), the usual cause of "protection is off":
 * a link to the steps that stop it from happening again.
 */
@Composable
private fun KeepAliveLink(manufacturer: String = Build.MANUFACTURER) {
    val brand = PhoneBrand.of(manufacturer) ?: return
    val context = LocalContext.current
    var show by rememberSaveable { mutableStateOf(false) }
    TextButton(
        onClick = { show = true },
        modifier = Modifier.heightIn(min = ReelsTokens.spacing.minTouchTarget)
    ) { Text(stringResource(R.string.feature_home_keep_alive_link)) }
    if (show) {
        KeepAliveDialog(
            brand = brand,
            onOpenSettings = {
                show = false
                context.openKeepAliveSettings(manufacturer)
            },
            onDismiss = { show = false }
        )
    }
}

/** A child's phone without a PIN (ADR-055): until one is set, the child can change every setting. */
@Composable
private fun ParentPinBanner(
    show: Boolean,
    onEvent: (HomeEvent) -> Unit
) {
    if (!show) return
    StatusBanner(
        title = stringResource(R.string.feature_home_parent_pin_title),
        body = stringResource(R.string.feature_home_parent_pin_body),
        tone = StatusTone.Warning,
        action = {
            Button(
                onClick = { onEvent(HomeEvent.OpenLock) },
                modifier = Modifier.padding(
                    top = ReelsTokens.spacing.sm
                ).heightIn(min = ReelsTokens.spacing.minTouchTarget)
            ) { Text(stringResource(R.string.feature_home_parent_pin_cta)) }
        }
    )
}

/** Everything the hero shows for one [BlockingState]. */
private data class HeroVisual(
    val progress: Float,
    val color: Color,
    @DrawableRes val icon: Int?,
    val value: String?,
    val caption: String?,
    val headline: String
)

@Composable
private fun heroVisual(
    state: BlockingState,
    platform: ShortsPlatform?
): HeroVisual {
    val colors = MaterialTheme.colorScheme
    val semantic = ReelsTokens.semanticColors
    return when (state) {
        BlockingState.Off ->
            HeroVisual(
                0f,
                colors.outline,
                ReelsIcons.Paused,
                null,
                null,
                stringResource(R.string.feature_home_hero_off)
            )

        is BlockingState.Pending -> {
            val left = rememberCountdown(state.remaining)
            HeroVisual(
                progress = 0f,
                color = colors.primary,
                icon = ReelsIcons.Schedule,
                value = formatCountdown(left),
                caption = null,
                headline = stringResource(R.string.feature_home_hero_pending)
            )
        }

        BlockingState.OutsideSchedule ->
            HeroVisual(
                0f,
                colors.outline,
                ReelsIcons.Paused,
                null,
                null,
                stringResource(R.string.feature_home_hero_outside_schedule)
            )

        BlockingState.Active.AllShorts ->
            HeroVisual(
                1f,
                semantic.success,
                ReelsIcons.Shield,
                null,
                null,
                stringResource(
                    when (platform) {
                        ShortsPlatform.YouTube -> R.string.feature_home_hero_all_youtube
                        ShortsPlatform.Instagram -> R.string.feature_home_hero_all_instagram
                        ShortsPlatform.Facebook -> R.string.feature_home_hero_all_facebook
                        ShortsPlatform.TikTok -> R.string.feature_home_hero_all_tiktok
                        null -> R.string.feature_home_hero_all_both
                    }
                )
            )

        is BlockingState.Active.Counting -> {
            val left = (state.limit - state.count).coerceAtLeast(0)
            HeroVisual(
                progress = if (state.limit > 0) state.count.toFloat() / state.limit else 1f,
                color =
                    when {
                        left == 0 -> semantic.danger
                        state.warning -> semantic.warning
                        else -> colors.primary
                    },
                icon = null,
                value = state.count.toString(),
                caption = stringResource(R.string.feature_home_ring_of, state.limit),
                headline =
                    if (left == 0) {
                        stringResource(R.string.feature_home_hero_limit_reached)
                    } else {
                        pluralStringResource(R.plurals.feature_home_hero_counting, left, left)
                    }
            )
        }

        is BlockingState.Active.Allowance ->
            HeroVisual(
                progress = allowanceProgress(state),
                color = if (state.warning) semantic.warning else colors.primary,
                icon = null,
                value = formatCountdown(state.remaining),
                caption = stringResource(R.string.feature_home_ring_left),
                headline = stringResource(R.string.feature_home_hero_allowance)
            )

        is BlockingState.LockedOut ->
            HeroVisual(
                progress = 1f,
                color = semantic.danger,
                icon = ReelsIcons.Lock,
                value = formatCountdown(rememberCountdown(state.remaining)),
                caption = null,
                headline = stringResource(R.string.feature_home_hero_locked)
            )
    }
}

private fun allowanceProgress(state: BlockingState.Active.Allowance): Float =
    if (state.total.isZero) 0f else state.remaining.toMillis().toFloat() / state.total.toMillis()

@Composable
private fun HeroRingContent(visual: HeroVisual) {
    val colors = MaterialTheme.colorScheme
    val hasValue = visual.value != null
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        visual.icon?.let {
            Icon(
                painter = painterResource(it),
                contentDescription = null,
                tint = visual.color,
                modifier = Modifier.size(if (hasValue) ReelsSizes.icon else ReelsSizes.badgeLarge)
            )
        }
        visual.value?.let {
            val style = if (visual.icon ==
                null
            ) {
                MaterialTheme.typography.displaySmall
            } else {
                MaterialTheme.typography.headlineSmall
            }
            RollingText(text = it, style = style.tabularFigures().copy(color = colors.onSurface))
        }
        visual.caption?.let {
            Text(it, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeroCard(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit
) {
    // Switched on but the service can't act: never claim Shorts are blocked (the banner explains the fix).
    val notWorking = state.policy.enabled && !state.health.isHealthy
    val visual =
        if (notWorking) {
            HeroVisual(
                0f,
                ReelsTokens.semanticColors.danger,
                ReelsIcons.Error,
                null,
                null,
                stringResource(R.string.feature_home_hero_not_working)
            )
        } else {
            heroVisual(state.state, state.heroApp)
        }
    val status =
        when {
            notWorking -> stringResource(R.string.feature_home_status_not_working)
            else -> heroStatus(state)
        }
    val colors = MaterialTheme.colorScheme
    val spacing = ReelsTokens.spacing
    ReelsCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            ProgressRing(
                progress = visual.progress,
                color = visual.color,
                size = if (LocalReelsWindow.current.shortHeight) ReelsSizes.heroRingCompact else ReelsSizes.heroRing,
                modifier = Modifier.breathing(!notWorking && state.state is BlockingState.Active.AllShorts)
            ) { HeroRingContent(visual) }
            // Polite live region: TalkBack announces a change of state (limit reached, locked, back on)
            // without the user having to find the card again. The status line below ticks, so it isn't one.
            Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                RollingText(
                    text = visual.headline,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = colors.onSurface,
                        textAlign = TextAlign.Center
                    )
                )
            }
            Text(
                text = status,
                style = MaterialTheme.typography.bodyLarge.tabularFigures(),
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (state.health.isHealthy &&
                !state.health.detectionNeedsUpdate
            ) {
                StatusPill(stringResource(R.string.feature_home_health_ok), StatusTone.Success)
                if (state.emergencyAvailable) {
                    TextButton(onClick = { onEvent(HomeEvent.ShowEmergency(true)) }) {
                        Text(
                            stringResource(
                                if (state.policy.lock.unlockNeedsPin) {
                                    R.string.feature_home_emergency_parent
                                } else {
                                    R.string.feature_home_emergency
                                }
                            )
                        )
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = spacing.md), color = colors.outlineVariant)
        MasterSwitchRow(enabled = state.policy.enabled, status = status, onEvent = onEvent)
        AnimatedVisibility(visible = !state.policy.enabled) {
            DelayPicker(selected = state.delayMinutes, onSelect = { onEvent(HomeEvent.SelectDelay(it)) })
        }
    }
}

@Composable
private fun MasterSwitchRow(
    enabled: Boolean,
    status: String,
    onEvent: (HomeEvent) -> Unit
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = ReelsTokens.spacing.minTouchTarget)
                .switchRowSemantics(enabled) { onEvent(HomeEvent.SetEnabled(it)) }
                .semantics { stateDescription = status },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.feature_home_switch_label),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        ReelsSwitch(checked = enabled, onCheckedChange = { onEvent(HomeEvent.SetEnabled(it)) })
    }
}

@Composable
private fun DelayPicker(
    selected: Int,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = Modifier.padding(top = ReelsTokens.spacing.md),
        verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
    ) {
        Text(
            stringResource(R.string.feature_home_delay_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ReelsChipGrid(options = DELAY_PRESETS, selected = selected, label = { delayLabel(it) }, onSelect = onSelect)
    }
}

@Composable
private fun delayLabel(minutes: Int): String =
    when {
        minutes == 0 -> stringResource(R.string.feature_home_delay_now)

        minutes % MINUTES_PER_HOUR == 0 -> pluralStringResource(
            R.plurals.feature_home_delay_hours,
            minutes / MINUTES_PER_HOUR,
            minutes / MINUTES_PER_HOUR
        )

        else -> pluralStringResource(R.plurals.feature_home_delay_minutes, minutes, minutes)
    }

@Composable
private fun heroStatus(state: HomeUiState): String {
    val text = statusText(state.state, state.heroApp)
    val perApp =
        state.state is BlockingState.Active.Counting ||
            state.state is BlockingState.Active.Allowance ||
            state.state is BlockingState.LockedOut
    // With both apps blocked, say which app the ring is about.
    return if (perApp && state.policy.platforms.size > 1) {
        stringResource(R.string.feature_home_status_app, appName(state.featured), text)
    } else {
        text
    }
}

@Composable
private fun appName(platform: ShortsPlatform): String =
    stringResource(
        when (platform) {
            ShortsPlatform.YouTube -> R.string.feature_home_tab_youtube
            ShortsPlatform.Instagram -> R.string.feature_home_tab_instagram
            ShortsPlatform.Facebook -> R.string.feature_home_tab_facebook
            ShortsPlatform.TikTok -> R.string.feature_home_tab_tiktok
        }
    )

@Composable
private fun statusText(
    state: BlockingState,
    platform: ShortsPlatform?
): String =
    when (state) {
        BlockingState.Off -> stringResource(R.string.feature_home_status_off)

        is BlockingState.Pending ->
            stringResource(R.string.feature_home_status_pending, formatCountdown(rememberCountdown(state.remaining)))

        BlockingState.OutsideSchedule -> stringResource(R.string.feature_home_status_outside_schedule)

        BlockingState.Active.AllShorts ->
            stringResource(
                when (platform) {
                    ShortsPlatform.YouTube -> R.string.feature_home_status_all_youtube
                    ShortsPlatform.Instagram -> R.string.feature_home_status_all_instagram
                    ShortsPlatform.Facebook -> R.string.feature_home_status_all_facebook
                    ShortsPlatform.TikTok -> R.string.feature_home_status_all_tiktok
                    null -> R.string.feature_home_status_all_both
                }
            )

        is BlockingState.Active.Counting -> stringResource(
            R.string.feature_home_status_counting,
            state.count,
            state.limit
        )

        is BlockingState.Active.Allowance ->
            stringResource(R.string.feature_home_status_allowance, formatCountdown(state.remaining))

        is BlockingState.LockedOut ->
            stringResource(R.string.feature_home_status_locked, formatCountdown(rememberCountdown(state.remaining)))
    }

/**
 * Everything about one app in one card (ADR-054): whether it is blocked, how strict, and its limit.
 * The last switched-on app can't be turned off here: the main switch pauses blocking.
 */
@Composable
private fun AppCard(
    platform: ShortsPlatform,
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit
) {
    val spacing = ReelsTokens.spacing
    val colors = MaterialTheme.colorScheme
    val platforms = state.policy.platforms
    val checked = platform in platforms
    val last = checked && platforms.size == 1
    val live = checked && state.policy.enabled && state.health.isHealthy
    val (title, description, icon) =
        when (platform) {
            ShortsPlatform.YouTube ->
                Triple(R.string.feature_home_app_youtube, R.string.feature_home_app_youtube_desc, ReelsIcons.PlayVideo)

            ShortsPlatform.Instagram ->
                Triple(R.string.feature_home_app_instagram, R.string.feature_home_app_instagram_desc, ReelsIcons.Camera)

            ShortsPlatform.Facebook ->
                Triple(R.string.feature_home_app_facebook, R.string.feature_home_app_facebook_desc, ReelsIcons.Movie)

            ShortsPlatform.TikTok ->
                Triple(R.string.feature_home_app_tiktok, R.string.feature_home_app_tiktok_desc, ReelsIcons.Music)
        }
    val subtitle = if (live) statusText(state.states.of(platform), platform) else stringResource(description)
    ReelsCard {
        SwitchRow(
            title = stringResource(title),
            subtitle = subtitle,
            icon = icon,
            checked = checked,
            enabled = !last,
            onCheckedChange = { onEvent(HomeEvent.SetPlatform(platform, it)) }
        )
        if (last) {
            Text(
                stringResource(R.string.feature_home_app_last),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = spacing.xs)
            )
        }
        AnimatedVisibility(visible = checked) {
            Column(
                modifier = Modifier.padding(top = spacing.md),
                verticalArrangement = Arrangement.spacedBy(spacing.sm)
            ) {
                HorizontalDivider(color = colors.onSurface.copy(alpha = DIVIDER_ALPHA))
                Text(
                    stringResource(R.string.feature_home_strict_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = spacing.xs)
                )
                ModePicker(state.policy.modeFor(platform), platform, onEvent)
            }
        }
    }
}

@Composable
private fun ModePicker(
    mode: BlockMode,
    platform: ShortsPlatform,
    onEvent: (HomeEvent) -> Unit
) {
    val kinds = ModeKind.entries
    val kind = mode.kind()
    ReelsSegmented(
        options =
            listOf(
                stringResource(R.string.feature_home_mode_all_short),
                stringResource(R.string.feature_home_mode_limit_short),
                stringResource(R.string.feature_home_mode_allowance_short)
            ),
        selected = kinds.indexOf(kind),
        onSelect = { onEvent(HomeEvent.SelectMode(kinds[it], platform)) }
    )
    Text(
        stringResource(
            when (kind) {
                ModeKind.AllShorts -> R.string.feature_home_mode_all_desc
                ModeKind.Limit -> R.string.feature_home_mode_limit_desc
                ModeKind.Allowance -> R.string.feature_home_mode_allowance_desc
            }
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    when (mode) {
        is BlockMode.ShortsLimit -> {
            ValueStepper(
                value = pluralStringResource(R.plurals.feature_home_limit_shorts, mode.limit, mode.limit),
                decreaseLabel = stringResource(R.string.feature_home_decrease),
                increaseLabel = stringResource(R.string.feature_home_increase),
                onDecrease = { onEvent(HomeEvent.ChangeLimit(-1, platform)) },
                onIncrease = { onEvent(HomeEvent.ChangeLimit(1, platform)) }
            )
            // Only YouTube has this choice: Instagram and Facebook block Reels only, and TikTok is
            // closed as a whole anyway.
            if (platform == ShortsPlatform.YouTube) {
                SwitchRow(
                    title = stringResource(R.string.feature_home_on_limit_lock_all),
                    subtitle = stringResource(R.string.feature_home_on_limit_lock_all_desc),
                    checked = mode.onLimit == LimitAction.LockAllYouTube,
                    onCheckedChange = {
                        val action = if (it) LimitAction.LockAllYouTube else LimitAction.BlockShortsOnly
                        onEvent(HomeEvent.SetLimitAction(action))
                    }
                )
            }
        }

        is BlockMode.TimeAllowance -> {
            val minutes = mode.allowance.toMinutes().toInt()
            ValueStepper(
                value = pluralStringResource(R.plurals.feature_home_allowance_minutes, minutes, minutes),
                decreaseLabel = stringResource(R.string.feature_home_decrease),
                increaseLabel = stringResource(R.string.feature_home_increase),
                onDecrease = { onEvent(HomeEvent.ChangeAllowance(-ALLOWANCE_STEP, platform)) },
                onIncrease = { onEvent(HomeEvent.ChangeAllowance(ALLOWANCE_STEP, platform)) }
            )
        }

        BlockMode.BlockAllShorts -> Unit
    }
}

@Composable
private fun PrivacyNote() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(ReelsTokens.spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)
    ) {
        Icon(
            painter = painterResource(ReelsIcons.Info),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(ReelsSizes.iconSmall)
        )
        Text(
            text = stringResource(R.string.feature_home_privacy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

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
            Button(onClick = { onEvent(HomeEvent.ConfirmEmergency) }, enabled = wait == 0 && matches) {
                Text(
                    if (wait > 0) {
                        stringResource(R.string.feature_home_emergency_wait, wait)
                    } else {
                        stringResource(R.string.feature_home_emergency_confirm)
                    }
                )
            }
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
private fun DisclosureDialog(onEvent: (HomeEvent) -> Unit) {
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

private const val ALLOWANCE_STEP = 5
private const val TWO_PANE_MAX_WIDTH = 1100
private const val EMERGENCY_WAIT_SECONDS = 10
private const val ONE_SECOND_MS = 1_000L
private const val MINUTES_PER_HOUR = 60
private const val DIVIDER_ALPHA = 0.08f

@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Light")
@Preview(name = "Font 2x", fontScale = 2f)
@Preview(name = "RTL", locale = "ar")
@Composable
private fun HomeScreenOffPreview() {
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
private fun HomeScreenLimitPreview() {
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
