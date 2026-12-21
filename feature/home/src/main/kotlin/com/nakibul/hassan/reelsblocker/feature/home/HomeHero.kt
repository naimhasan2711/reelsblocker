// Named for the hero card it draws, not for its one class (HeroVisual, a private helper).
@file:Suppress("MatchingDeclarationName")

package com.nakibul.hassan.reelsblocker.feature.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalReelsWindow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProgressRing
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsChipGrid
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSwitch
import com.nakibul.hassan.reelsblocker.core.designsystem.component.RollingText
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusPill
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusTone
import com.nakibul.hassan.reelsblocker.core.designsystem.component.breathing
import com.nakibul.hassan.reelsblocker.core.designsystem.component.formatCountdown
import com.nakibul.hassan.reelsblocker.core.designsystem.component.switchRowSemantics
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.tabularFigures
import com.nakibul.hassan.reelsblocker.core.model.BlockingState
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.ui.rememberCountdown

// The home hero card: progress ring, headline, status and the master switch.

/** Everything the hero shows for one [BlockingState]. */
internal data class HeroVisual(
    val progress: Float,
    val color: Color,
    @DrawableRes val icon: Int?,
    val value: String?,
    val caption: String?,
    val headline: String
)

@Composable
internal fun heroVisual(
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

internal fun allowanceProgress(state: BlockingState.Active.Allowance): Float =
    if (state.total.isZero) 0f else state.remaining.toMillis().toFloat() / state.total.toMillis()

@Composable
internal fun HeroRingContent(visual: HeroVisual) {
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
internal fun HeroCard(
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
                glowing = !notWorking && state.state is BlockingState.Active,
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
internal fun MasterSwitchRow(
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
internal fun DelayPicker(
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
internal fun delayLabel(minutes: Int): String =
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
internal fun heroStatus(state: HomeUiState): String {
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
internal fun appName(platform: ShortsPlatform): String =
    stringResource(
        when (platform) {
            ShortsPlatform.YouTube -> R.string.feature_home_tab_youtube
            ShortsPlatform.Instagram -> R.string.feature_home_tab_instagram
            ShortsPlatform.Facebook -> R.string.feature_home_tab_facebook
            ShortsPlatform.TikTok -> R.string.feature_home_tab_tiktok
        }
    )

@Composable
internal fun statusText(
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
