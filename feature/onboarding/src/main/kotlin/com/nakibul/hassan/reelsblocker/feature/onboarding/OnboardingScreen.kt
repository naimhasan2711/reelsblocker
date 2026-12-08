package com.nakibul.hassan.reelsblocker.feature.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ChoiceRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.HeroIcon
import com.nakibul.hassan.reelsblocker.core.designsystem.component.PrimaryButton
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SecondaryButton
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusPill
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusTone
import com.nakibul.hassan.reelsblocker.core.designsystem.component.breathing
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.Audience
import com.nakibul.hassan.reelsblocker.core.model.PhoneBrand
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.ui.KeepAliveSteps
import com.nakibul.hassan.reelsblocker.core.ui.ObserveAsEffects
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import com.nakibul.hassan.reelsblocker.core.ui.openAccessibilitySettings
import com.nakibul.hassan.reelsblocker.core.ui.openBatterySettings
import com.nakibul.hassan.reelsblocker.core.ui.openKeepAliveSettings

@Composable
fun OnboardingRoute(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    LaunchedEffect(Unit) { viewModel.configure(needsNotificationPermission) }
    LifecycleResumeEffect(Unit) {
        viewModel.onEvent(OnboardingEvent.Resumed)
        onPauseOrDispose { }
    }
    // Either answer moves on: notifications are optional.
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            viewModel.onEvent(OnboardingEvent.Next)
        }
    ObserveAsEffects(viewModel.effects) { effect ->
        when (effect) {
            OnboardingEffect.OpenAccessibilitySettings -> context.openAccessibilitySettings()

            OnboardingEffect.OpenBatterySettings -> context.openBatterySettings()

            OnboardingEffect.OpenKeepAliveSettings -> context.openKeepAliveSettings(Build.MANUFACTURER)

            OnboardingEffect.RequestNotifications ->
                if (needsNotificationPermission) permission.launch(Manifest.permission.POST_NOTIFICATIONS)

            OnboardingEffect.Finished -> onFinished()
        }
    }
    BackHandler(enabled = state.page > 0) { viewModel.onEvent(OnboardingEvent.Back) }
    OnboardingScreen(state = state, onEvent = viewModel::onEvent, manufacturer = Build.MANUFACTURER)
}

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onEvent: (OnboardingEvent) -> Unit,
    manufacturer: String,
    modifier: Modifier = Modifier
) {
    val motion = ReelsTokens.motion
    val progress by animateFloatAsState((state.page + 1f) / state.pages.size, label = "progress")
    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = ReelsTokens.spacing.xl).readableWidth()
        ) {
            Spacer(Modifier.height(ReelsTokens.spacing.lg))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text(
                text = stringResource(R.string.feature_onboarding_step, state.page + 1, state.pages.size),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = ReelsTokens.spacing.sm)
            )
            AnimatedContent(
                targetState = state.page,
                transitionSpec = {
                    if (motion.reduced) {
                        fadeIn() togetherWith fadeOut()
                    } else {
                        val forward = targetState > initialState
                        (slideInHorizontally { if (forward) it / 3 else -it / 3 } + fadeIn())
                            .togetherWith(slideOutHorizontally { if (forward) -it / 3 else it / 3 } + fadeOut())
                    }
                },
                modifier = Modifier.weight(1f),
                label = "page"
            ) { page ->
                Page(state.pages[page], state, onEvent, manufacturer)
            }
        }
    }
}

@Composable
private fun Page(
    page: OnboardingPage,
    state: OnboardingUiState,
    onEvent: (OnboardingEvent) -> Unit,
    manufacturer: String
) {
    when (page) {
        OnboardingPage.Welcome ->
            PageFrame(
                icon = ReelsIcons.Shield,
                title = stringResource(R.string.feature_onboarding_welcome_title),
                body = stringResource(R.string.feature_onboarding_welcome_body),
                breathe = true,
                actions = {
                    PrimaryButton(stringResource(R.string.feature_onboarding_welcome_cta), {
                        onEvent(OnboardingEvent.Next)
                    })
                }
            )

        OnboardingPage.Audience -> AudiencePage(state, onEvent)

        OnboardingPage.Disclosure -> DisclosurePage(onEvent)

        OnboardingPage.Service -> ServicePage(state.health, onEvent)

        OnboardingPage.Alerts ->
            PageFrame(
                icon = ReelsIcons.Notifications,
                title = stringResource(R.string.feature_onboarding_alerts_title),
                body = stringResource(R.string.feature_onboarding_alerts_body),
                actions = {
                    PrimaryButton(stringResource(R.string.feature_onboarding_alerts_cta), {
                        onEvent(OnboardingEvent.RequestNotifications)
                    })
                    SkipButton(onEvent)
                }
            )

        OnboardingPage.Battery -> BatteryPage(state.health, manufacturer, onEvent)

        OnboardingPage.Mode -> ModePage(state, onEvent)
    }
}

@Composable
private fun PageFrame(
    @DrawableRes icon: Int,
    title: String,
    body: String?,
    breathe: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
    actions: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(
                1f
            ).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = ReelsTokens.spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.lg, Alignment.CenterVertically)
        ) {
            HeroIcon(icon = icon, modifier = Modifier.breathing(breathe))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
            if (body != null) {
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            content()
        }
        // Same height on every page (button + optional text link), so the main button never jumps.
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(
                min = ACTIONS_MIN_HEIGHT.dp
            ).padding(bottom = ReelsTokens.spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xs),
            content = actions
        )
    }
}

@Composable
private fun SkipButton(onEvent: (OnboardingEvent) -> Unit) {
    TextButton(onClick = { onEvent(OnboardingEvent.Next) }) { Text(stringResource(R.string.feature_onboarding_skip)) }
}

/** Prominent disclosure (Play policy): what is accessed, why, and that it stays on device. */
@Composable
private fun DisclosurePage(onEvent: (OnboardingEvent) -> Unit) {
    PageFrame(
        icon = ReelsIcons.Accessibility,
        title = stringResource(R.string.feature_onboarding_disclosure_title),
        body = null,
        content = {
            ReelsCard {
                Column(verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
                    Point(ReelsIcons.Accessibility, stringResource(R.string.feature_onboarding_point_sees))
                    Point(ReelsIcons.Block, stringResource(R.string.feature_onboarding_point_acts))
                    Point(ReelsIcons.Lock, stringResource(R.string.feature_onboarding_point_private))
                }
            }
            Text(
                text = stringResource(R.string.feature_onboarding_disclosure_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        },
        actions = {
            PrimaryButton(stringResource(R.string.feature_onboarding_disclosure_agree), {
                onEvent(OnboardingEvent.Next)
            })
            // Declining skips the service step; Home keeps offering the fix.
            TextButton(onClick = { onEvent(OnboardingEvent.DeclineDisclosure) }) {
                Text(stringResource(R.string.feature_onboarding_disclosure_decline))
            }
        }
    )
}

@Composable
private fun Point(
    @DrawableRes icon: Int,
    text: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(ReelsSizes.icon)
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ServicePage(
    health: ProtectionHealth,
    onEvent: (OnboardingEvent) -> Unit
) {
    PageFrame(
        icon = ReelsIcons.Accessibility,
        title = stringResource(R.string.feature_onboarding_service_title),
        body = stringResource(R.string.feature_onboarding_service_body),
        content = {
            if (health.serviceEnabled) {
                StatusPill(stringResource(R.string.feature_onboarding_service_on), StatusTone.Success)
            } else {
                StatusPill(stringResource(R.string.feature_onboarding_service_off), StatusTone.Warning)
            }
        },
        actions = {
            if (health.serviceEnabled) {
                PrimaryButton(stringResource(R.string.feature_onboarding_next), { onEvent(OnboardingEvent.Next) })
            } else {
                PrimaryButton(stringResource(R.string.feature_onboarding_service_open), {
                    onEvent(OnboardingEvent.OpenAccessibilitySettings)
                })
                SkipButton(onEvent)
            }
        }
    )
}

@Composable
private fun BatteryPage(
    health: ProtectionHealth,
    manufacturer: String,
    onEvent: (OnboardingEvent) -> Unit
) {
    // Phone makers with their own battery manager need more than Android's exemption (ADR-056).
    val brand = PhoneBrand.of(manufacturer)
    PageFrame(
        icon = ReelsIcons.Battery,
        title = stringResource(R.string.feature_onboarding_battery_title),
        body = stringResource(R.string.feature_onboarding_battery_body),
        content = {
            if (health.batteryRestricted) {
                StatusPill(stringResource(R.string.feature_onboarding_battery_restricted), StatusTone.Warning)
            } else {
                StatusPill(stringResource(R.string.feature_onboarding_battery_ok), StatusTone.Success)
            }
            if (brand != null) {
                ReelsCard {
                    Text(
                        stringResource(UiR.string.core_ui_keep_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    KeepAliveSteps(brand, Modifier.padding(top = ReelsTokens.spacing.md))
                }
            }
        },
        actions = {
            if (health.batteryRestricted) {
                PrimaryButton(stringResource(R.string.feature_onboarding_battery_cta), {
                    onEvent(OnboardingEvent.OpenBatterySettings)
                })
            }
            if (brand != null) {
                SecondaryButton(stringResource(UiR.string.core_ui_keep_open), {
                    onEvent(OnboardingEvent.OpenKeepAliveSettings)
                })
            }
            if (health.batteryRestricted) {
                SkipButton(onEvent)
            } else {
                PrimaryButton(stringResource(R.string.feature_onboarding_next), { onEvent(OnboardingEvent.Next) })
            }
        }
    )
}

/** "Who is this for?" (ADR-055): the same blocking, with stricter unlocks on a child's phone. */
@Composable
private fun AudiencePage(
    state: OnboardingUiState,
    onEvent: (OnboardingEvent) -> Unit
) {
    PageFrame(
        icon = ReelsIcons.Shield,
        title = stringResource(R.string.feature_onboarding_audience_title),
        body = stringResource(R.string.feature_onboarding_audience_body),
        content = {
            ReelsCard {
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)) {
                    ChoiceRow(
                        title = stringResource(R.string.feature_onboarding_audience_self),
                        description = stringResource(R.string.feature_onboarding_audience_self_desc),
                        selected = state.audience == Audience.Self,
                        onClick = { onEvent(OnboardingEvent.SelectAudience(Audience.Self)) }
                    )
                    ChoiceRow(
                        title = stringResource(R.string.feature_onboarding_audience_child),
                        description = stringResource(R.string.feature_onboarding_audience_child_desc),
                        selected = state.audience == Audience.Child,
                        onClick = { onEvent(OnboardingEvent.SelectAudience(Audience.Child)) }
                    )
                }
            }
        },
        actions = {
            PrimaryButton(stringResource(R.string.feature_onboarding_next), { onEvent(OnboardingEvent.Next) })
        }
    )
}

@Composable
private fun ModePage(
    state: OnboardingUiState,
    onEvent: (OnboardingEvent) -> Unit
) {
    PageFrame(
        icon = ReelsIcons.Tune,
        title = stringResource(R.string.feature_onboarding_mode_title),
        body = stringResource(R.string.feature_onboarding_mode_body),
        content = {
            ReelsCard {
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)) {
                    ModeChoice(
                        StartMode.AllShorts,
                        ReelsIcons.Block,
                        R.string.feature_onboarding_mode_all,
                        R.string.feature_onboarding_mode_all_desc,
                        state,
                        onEvent
                    )
                    ModeChoice(
                        StartMode.Limit,
                        ReelsIcons.Counter,
                        R.string.feature_onboarding_mode_limit,
                        R.string.feature_onboarding_mode_limit_desc,
                        state,
                        onEvent
                    )
                    ModeChoice(
                        StartMode.Allowance,
                        ReelsIcons.Timer,
                        R.string.feature_onboarding_mode_allowance,
                        R.string.feature_onboarding_mode_allowance_desc,
                        state,
                        onEvent
                    )
                }
            }
        },
        actions = {
            PrimaryButton(
                text = stringResource(R.string.feature_onboarding_start),
                onClick = { onEvent(OnboardingEvent.Finish) },
                enabled = !state.finishing
            )
        }
    )
}

@Composable
private fun ModeChoice(
    mode: StartMode,
    @DrawableRes icon: Int,
    title: Int,
    description: Int,
    state: OnboardingUiState,
    onEvent: (OnboardingEvent) -> Unit
) {
    ChoiceRow(
        title = stringResource(title),
        description = stringResource(description),
        icon = icon,
        selected = state.mode == mode,
        onClick = { onEvent(OnboardingEvent.SelectMode(mode)) }
    )
}

private const val ACTIONS_MIN_HEIGHT = 128

@Preview(name = "Welcome, dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Welcome, light")
@Composable
private fun OnboardingWelcomePreview() {
    ReelsTheme { OnboardingScreen(OnboardingUiState(), onEvent = {}, manufacturer = "vivo") }
}

@Preview(name = "Mode", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun OnboardingModePreview() {
    ReelsTheme {
        OnboardingScreen(OnboardingUiState(page = OnboardingPage.entries.lastIndex), onEvent = {
        }, manufacturer = "google")
    }
}
