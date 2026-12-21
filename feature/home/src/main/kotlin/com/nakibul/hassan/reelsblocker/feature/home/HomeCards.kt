package com.nakibul.hassan.reelsblocker.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSegmented
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SettingsRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SwitchRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ValueStepper
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.BlockMode
import com.nakibul.hassan.reelsblocker.core.model.LimitAction
import com.nakibul.hassan.reelsblocker.core.model.ShortsPlatform
import com.nakibul.hassan.reelsblocker.core.ui.rememberAppIcon

// Per-app cards, the mode picker and the privacy note.

/**
 * Everything about one app in one card (ADR-054): whether it is blocked, how strict, and its limit.
 * The last switched-on app can't be turned off here: the main switch pauses blocking.
 */
@Composable
internal fun AppCard(
    platform: ShortsPlatform,
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenChannels: () -> Unit = {}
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
    val appIcon = rememberAppIcon(packagesOf(platform), ReelsSizes.badge)
    ReelsCard {
        SwitchRow(
            title = stringResource(title),
            subtitle = subtitle,
            icon = icon,
            leading = appLogo(platform, appIcon),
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
        // Channels are blocked whenever protection is on, even with YouTube's Shorts switch off (ADR-073).
        if (platform == ShortsPlatform.YouTube) {
            HorizontalDivider(
                color = colors.onSurface.copy(alpha = DIVIDER_ALPHA),
                modifier = Modifier.padding(top = spacing.md)
            )
            val channels = state.policy.blockedChannels.size
            SettingsRow(
                title = stringResource(R.string.feature_home_channels),
                subtitle =
                    if (channels == 0) {
                        stringResource(R.string.feature_home_channels_none)
                    } else {
                        pluralStringResource(R.plurals.feature_home_channels_count, channels, channels)
                    },
                icon = ReelsIcons.Block,
                onClick = onOpenChannels
            )
        }
    }
}

/**
 * The app's own icon, cropped round. TikTok, when it isn't installed, gets the bundled round logo;
 * the others fall back to the row's plain icon.
 */
private fun appLogo(
    platform: ShortsPlatform,
    installed: ImageBitmap?
): (@Composable () -> Unit)? {
    val round = Modifier.size(ReelsSizes.badge).clip(CircleShape)
    return when {
        installed != null -> {
            { Image(installed, contentDescription = null, modifier = round) }
        }

        platform == ShortsPlatform.TikTok -> {
            {
                Image(
                    painterResource(R.drawable.feature_home_logo_tiktok),
                    contentDescription = null,
                    modifier = round
                )
            }
        }

        else -> null
    }
}

/** The apps behind each card, for their launcher icons (TikTok ships under several names). */
internal fun packagesOf(platform: ShortsPlatform): List<String> =
    when (platform) {
        ShortsPlatform.YouTube -> listOf("com.google.android.youtube")

        ShortsPlatform.Instagram -> listOf("com.instagram.android")

        ShortsPlatform.Facebook -> listOf("com.facebook.katana")

        ShortsPlatform.TikTok ->
            listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go")
    }

@Composable
internal fun ModePicker(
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
internal fun PrivacyNote() {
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
