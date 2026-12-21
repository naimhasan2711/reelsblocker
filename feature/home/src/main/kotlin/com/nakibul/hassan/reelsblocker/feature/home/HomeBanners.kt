package com.nakibul.hassan.reelsblocker.feature.home

import android.os.Build
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusBanner
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusTone
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.PhoneBrand
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.ui.KeepAliveDialog
import com.nakibul.hassan.reelsblocker.core.ui.openKeepAliveSettings

// Home banners: service health, keep-alive help and the parent PIN prompt.

@Composable
internal fun HealthBanner(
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
internal fun KeepAliveLink(manufacturer: String = Build.MANUFACTURER) {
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
internal fun ParentPinBanner(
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

/**
 * Once protection runs on a phone whose cleaner closes apps (vivo, Xiaomi, OPPO, Huawei): swiping
 * Reels Blocker away in Recents switches its accessibility service off (device-verified on the vivo,
 * ADR-056), so ask the user to lock it there. Shown until "Got it".
 */
@Composable
internal fun RecentsTip(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    manufacturer: String = Build.MANUFACTURER
) {
    val brand = PhoneBrand.of(manufacturer)
    if (state.recentsTipSeen || !state.health.isHealthy || brand?.closesBackgroundApps != true) return
    StatusBanner(
        title = stringResource(R.string.feature_home_recents_tip_title),
        body = stringResource(R.string.feature_home_recents_tip_body),
        tone = StatusTone.Warning,
        action = {
            Button(
                onClick = { onEvent(HomeEvent.RecentsTipSeen) },
                modifier = Modifier.padding(
                    top = ReelsTokens.spacing.sm
                ).heightIn(min = ReelsTokens.spacing.minTouchTarget)
            ) { Text(stringResource(R.string.feature_home_recents_tip_ok)) }
        }
    )
}
