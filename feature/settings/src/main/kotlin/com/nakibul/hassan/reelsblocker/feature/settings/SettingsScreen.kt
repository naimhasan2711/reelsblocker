package com.nakibul.hassan.reelsblocker.feature.settings

import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nakibul.hassan.reelsblocker.core.designsystem.R as DesignR
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ButtonProgress
import com.nakibul.hassan.reelsblocker.core.designsystem.component.InfoRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalBottomBarInset
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProgressButton
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsCard
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSnackbarHost
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SectionHeader
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SettingsRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusBanner
import com.nakibul.hassan.reelsblocker.core.designsystem.component.StatusTone
import com.nakibul.hassan.reelsblocker.core.designsystem.component.SwitchRow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.readableWidth
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTheme
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.PhoneBrand
import com.nakibul.hassan.reelsblocker.core.model.ProtectionHealth
import com.nakibul.hassan.reelsblocker.core.model.RulesCheckResult
import com.nakibul.hassan.reelsblocker.core.model.RulesOrigin
import com.nakibul.hassan.reelsblocker.core.model.RulesStatus
import com.nakibul.hassan.reelsblocker.core.model.keepAliveOn
import com.nakibul.hassan.reelsblocker.core.ui.GlassAlertDialog
import com.nakibul.hassan.reelsblocker.core.ui.KeepAliveSteps
import com.nakibul.hassan.reelsblocker.core.ui.PinPromptDialog
import com.nakibul.hassan.reelsblocker.core.ui.R as UiR
import com.nakibul.hassan.reelsblocker.core.ui.TimePickerDialog
import com.nakibul.hassan.reelsblocker.core.ui.formatTime
import com.nakibul.hassan.reelsblocker.core.ui.openBatterySettings
import com.nakibul.hassan.reelsblocker.core.ui.openKeepAliveSettings
import com.nakibul.hassan.reelsblocker.core.ui.openNotificationSettings
import com.nakibul.hassan.reelsblocker.core.ui.readableDuration
import kotlinx.coroutines.delay

@Composable
fun SettingsRoute(
    onOpenSchedules: () -> Unit,
    onOpenLock: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    var notificationsEnabled by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        viewModel.onEvent(SettingsEvent.Resumed)
        onPauseOrDispose { }
    }
    val device =
        DeviceInfo(
            versionName = remember {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
            },
            manufacturer = Build.MANUFACTURER,
            notificationsEnabled = notificationsEnabled,
            supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            samsungBrowserInstalled = remember { context.isInstalled(SAMSUNG_BROWSER) }
        )
    SettingsScreen(
        state = state,
        device = device,
        onEvent = viewModel::onEvent,
        onOpenSchedules = onOpenSchedules,
        onOpenLock = onOpenLock,
        onOpenBattery = { context.openBatterySettings() },
        onOpenKeepAlive = { context.openKeepAliveSettings(Build.MANUFACTURER) },
        onOpenNotifications = { context.openNotificationSettings() },
        licenseText = {
            context.resources.openRawResource(DesignR.raw.license_plus_jakarta_sans).bufferedReader().use {
                it.readText()
            }
        }
    )
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    device: DeviceInfo,
    onEvent: (SettingsEvent) -> Unit,
    onOpenSchedules: () -> Unit,
    onOpenLock: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenNotifications: () -> Unit,
    licenseText: () -> String,
    modifier: Modifier = Modifier,
    onOpenKeepAlive: () -> Unit = {}
) {
    val snackbar = remember { SnackbarHostState() }
    val commitmentText = stringResource(UiR.string.core_ui_commitment_active)
    val rulesMessage =
        when (state.rulesResult) {
            RulesCheckResult.UPDATED -> stringResource(R.string.feature_settings_rules_updated, state.rules.version)
            RulesCheckResult.UP_TO_DATE -> stringResource(R.string.feature_settings_rules_current)
            RulesCheckResult.FAILED -> stringResource(R.string.feature_settings_rules_failed)
            null -> null
        }
    LaunchedEffect(rulesMessage) {
        if (rulesMessage != null) {
            // Cleared after it was shown: clearing first restarted this effect and cut the message off.
            snackbar.showSnackbar(rulesMessage)
            onEvent(SettingsEvent.RulesResultShown)
        }
    }
    LaunchedEffect(state.commitmentBlocked) {
        if (state.commitmentBlocked) {
            snackbar.showSnackbar(commitmentText)
            onEvent(SettingsEvent.MessageShown)
        }
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { ReelsSnackbarHost(snackbar) }
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = ReelsTokens.spacing.lg, vertical = ReelsTokens.spacing.sm)
                    .readableWidth(),
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)
        ) {
            Text(
                text = stringResource(R.string.feature_settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(vertical = ReelsTokens.spacing.sm).semantics { heading() }
            )
            ProtectionSection(state, onEvent, ProtectionLinks(onOpenSchedules, onOpenLock))
            ReliabilitySection(
                state.preferences.protectionAlerts,
                state.preferences.keepAliveOn(device.manufacturer),
                state.health,
                device,
                onEvent,
                ReliabilityActions(onOpenBattery, onOpenNotifications, onOpenKeepAlive)
            )
            RulesSection(state.rules, state.rulesChecking, state.rulesResult) { onEvent(SettingsEvent.CheckRules) }
            AppearanceSection(state, device, onEvent)
            AboutSection(device, onEvent)
            Spacer(Modifier.height(LocalBottomBarInset.current))
        }
    }
    if (state.showResetPicker) {
        TimePickerDialog(
            title = stringResource(R.string.feature_settings_reset_picker),
            initial = state.policy.dailyResetTime,
            onConfirm = { onEvent(SettingsEvent.SetResetTime(it)) },
            onDismiss = { onEvent(SettingsEvent.ShowResetPicker(false)) }
        )
    }
    if (state.showLicenses) LicensesDialog(licenseText) { onEvent(SettingsEvent.ShowLicenses(false)) }
    PinPromptDialog(
        state = state.pinPrompt,
        onSubmit = { onEvent(SettingsEvent.SubmitPin(it)) },
        onDismiss = { onEvent(SettingsEvent.DismissPin) }
    )
}

@Composable
private fun Section(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    SectionHeader(title)
    ReelsCard { Column(content = content) }
}

@Composable
private fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))

/** Sub-screens opened from the Protection section. */
private class ProtectionLinks(val onOpenSchedules: () -> Unit, val onOpenLock: () -> Unit)

@Composable
private fun ProtectionSection(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    links: ProtectionLinks
) {
    Section(stringResource(R.string.feature_settings_section_protection)) {
        val schedules = state.policy.schedules.size
        SettingsRow(
            title = stringResource(R.string.feature_settings_schedules),
            subtitle =
                if (schedules == 0) {
                    stringResource(R.string.feature_settings_schedules_always)
                } else {
                    pluralStringResource(R.plurals.feature_settings_schedules_count, schedules, schedules)
                },
            icon = ReelsIcons.Calendar,
            onClick = links.onOpenSchedules
        )
        RowDivider()
        SettingsRow(
            title = stringResource(R.string.feature_settings_lock),
            subtitle =
                when {
                    state.commitmentRemaining != null ->
                        stringResource(
                            R.string.feature_settings_lock_commitment,
                            readableDuration(state.commitmentRemaining)
                        )

                    state.pinSet -> stringResource(R.string.feature_settings_lock_pin)

                    else -> stringResource(R.string.feature_settings_lock_none)
                },
            icon = ReelsIcons.Lock,
            onClick = links.onOpenLock
        )
        RowDivider()
        SettingsRow(
            title = stringResource(R.string.feature_settings_reset),
            subtitle = stringResource(R.string.feature_settings_reset_value, formatTime(state.policy.dailyResetTime)),
            icon = ReelsIcons.Schedule,
            onClick = { onEvent(SettingsEvent.ShowResetPicker(true)) }
        )
    }
}

/** Shortcuts out of the app from the Reliability section. */
private class ReliabilityActions(
    val onOpenBattery: () -> Unit,
    val onOpenNotifications: () -> Unit,
    val onOpenKeepAlive: () -> Unit
)

@Composable
private fun ReliabilitySection(
    alertsOn: Boolean,
    keepAliveOn: Boolean,
    health: ProtectionHealth,
    device: DeviceInfo,
    onEvent: (SettingsEvent) -> Unit,
    actions: ReliabilityActions
) {
    Section(stringResource(R.string.feature_settings_section_reliability)) {
        SwitchRow(
            title = stringResource(R.string.feature_settings_alerts),
            subtitle =
                if (alertsOn && !device.notificationsEnabled) {
                    stringResource(R.string.feature_settings_notifications_off)
                } else {
                    stringResource(R.string.feature_settings_alerts_desc)
                },
            checked = alertsOn,
            onCheckedChange = { onEvent(SettingsEvent.SetAlerts(it)) },
            icon = ReelsIcons.Notifications
        )
        if (alertsOn && !device.notificationsEnabled) {
            TextButton(
                onClick = actions.onOpenNotifications,
                modifier = Modifier.heightIn(min = ReelsTokens.spacing.minTouchTarget)
            ) {
                Text(stringResource(R.string.feature_settings_allow_notifications))
            }
        }
        RowDivider()
        SettingsRow(
            title = stringResource(R.string.feature_settings_battery),
            subtitle =
                if (health.batteryRestricted) {
                    stringResource(R.string.feature_settings_battery_restricted)
                } else {
                    stringResource(R.string.feature_settings_battery_ok)
                },
            icon = ReelsIcons.Battery,
            onClick = actions.onOpenBattery
        )
        RowDivider()
        SwitchRow(
            title = stringResource(R.string.feature_settings_keep_alive),
            subtitle = stringResource(R.string.feature_settings_keep_alive_desc),
            checked = keepAliveOn,
            onCheckedChange = { onEvent(SettingsEvent.SetKeepAlive(it)) },
            icon = ReelsIcons.Shield
        )
        PhoneBrand.of(device.manufacturer)?.let { brand ->
            KeepAliveSteps(
                brand,
                Modifier.padding(horizontal = ReelsTokens.spacing.xs, vertical = ReelsTokens.spacing.sm)
            )
            TextButton(
                onClick = actions.onOpenKeepAlive,
                modifier = Modifier.heightIn(min = ReelsTokens.spacing.minTouchTarget)
            ) {
                Text(stringResource(UiR.string.core_ui_keep_open))
            }
        }
        if (device.samsungBrowserInstalled) {
            RowDivider()
            StatusBanner(
                title = stringResource(R.string.feature_settings_samsung_title),
                body = stringResource(R.string.feature_settings_samsung_body),
                tone = StatusTone.Warning,
                modifier = Modifier.padding(top = ReelsTokens.spacing.sm)
            )
        }
    }
}

@Composable
private fun RulesSection(
    rules: RulesStatus,
    checking: Boolean,
    result: RulesCheckResult?,
    onCheck: () -> Unit
) {
    // The button keeps its check or cross for a moment, then turns back into a button.
    var resultShown by remember { mutableStateOf(false) }
    LaunchedEffect(result) {
        resultShown = false
        if (result != null) {
            delay(RESULT_MARK_MILLIS)
            resultShown = true
        }
    }
    val progress =
        when {
            checking -> ButtonProgress.Running
            result == null || resultShown -> ButtonProgress.Idle
            result == RulesCheckResult.FAILED -> ButtonProgress.Failed
            else -> ButtonProgress.Done
        }
    Section(stringResource(R.string.feature_settings_rules)) {
        InfoRow(
            title = stringResource(R.string.feature_settings_rules),
            subtitle =
                when {
                    checking -> stringResource(R.string.feature_settings_rules_checking)

                    rules.origin == RulesOrigin.REMOTE ->
                        stringResource(R.string.feature_settings_rules_remote, rules.version)

                    else -> stringResource(R.string.feature_settings_rules_bundled, rules.version)
                },
            icon = ReelsIcons.Shield
        )
        ProgressButton(
            text = stringResource(R.string.feature_settings_rules_check),
            progress = progress,
            statusText =
                stringResource(
                    when (progress) {
                        ButtonProgress.Failed -> R.string.feature_settings_rules_failed
                        ButtonProgress.Done -> R.string.feature_settings_rules_current
                        else -> R.string.feature_settings_rules_checking
                    }
                ),
            onClick = onCheck,
            modifier = Modifier.padding(top = ReelsTokens.spacing.sm)
        )
    }
}

private fun Context.isInstalled(packageName: String): Boolean = runCatching {
    packageManager.getPackageInfo(packageName, 0)
}.isSuccess

private const val SAMSUNG_BROWSER = "com.sec.android.app.sbrowser"

@Composable
private fun AppearanceSection(
    state: SettingsUiState,
    device: DeviceInfo,
    onEvent: (SettingsEvent) -> Unit
) {
    Section(stringResource(R.string.feature_settings_section_appearance)) {
        if (device.supportsDynamicColor) {
            SwitchRow(
                title = stringResource(R.string.feature_settings_dynamic),
                subtitle = stringResource(R.string.feature_settings_dynamic_desc),
                checked = state.preferences.dynamicColor,
                onCheckedChange = { onEvent(SettingsEvent.SetDynamicColor(it)) },
                icon = ReelsIcons.Palette
            )
            RowDivider()
        }
        SwitchRow(
            title = stringResource(R.string.feature_settings_reduce_motion),
            subtitle = stringResource(R.string.feature_settings_reduce_motion_desc),
            checked = state.preferences.reduceMotion,
            onCheckedChange = { onEvent(SettingsEvent.SetReduceMotion(it)) },
            icon = ReelsIcons.Tune
        )
        RowDivider()
        SwitchRow(
            title = stringResource(R.string.feature_settings_reduce_transparency),
            subtitle = stringResource(R.string.feature_settings_reduce_transparency_desc),
            checked = state.preferences.reduceTransparency,
            onCheckedChange = { onEvent(SettingsEvent.SetReduceTransparency(it)) },
            icon = ReelsIcons.Palette
        )
    }
}

@Composable
private fun AboutSection(
    device: DeviceInfo,
    onEvent: (SettingsEvent) -> Unit
) {
    Section(stringResource(R.string.feature_settings_section_about)) {
        SettingsRow(
            title = stringResource(R.string.feature_settings_licenses),
            subtitle = stringResource(R.string.feature_settings_licenses_desc),
            icon = ReelsIcons.Info,
            onClick = { onEvent(SettingsEvent.ShowLicenses(true)) }
        )
        RowDivider()
        Column(
            Modifier.padding(ReelsTokens.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.xs)
        ) {
            Text(stringResource(R.string.feature_settings_privacy), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.feature_settings_privacy_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.feature_settings_version_name, device.versionName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = ReelsTokens.spacing.sm)
            )
            // Required by the store listing's trademark rules (docs/PLAY_COMPLIANCE.md).
            Text(
                stringResource(R.string.feature_settings_not_affiliated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LicensesDialog(
    text: () -> String,
    onDismiss: () -> Unit
) {
    val license = remember { text() }
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.feature_settings_licenses)) },
        text = {
            Text(
                license,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.heightIn(max = LICENSE_MAX_HEIGHT.dp).verticalScroll(rememberScrollState())
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(UiR.string.core_ui_ok)) } }
    )
}

private const val LICENSE_MAX_HEIGHT = 420
private const val RESULT_MARK_MILLIS = 1_400L

@Preview(name = "Dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Light")
@Composable
private fun SettingsPreview() {
    ReelsTheme {
        SettingsScreen(
            state = SettingsUiState(
                pinSet = true,
                health = ProtectionHealth(serviceEnabled = true, serviceRunning = true, batteryRestricted = true)
            ),
            device = DeviceInfo("1.0.0", "vivo", notificationsEnabled = false, supportsDynamicColor = true),
            onEvent = {},
            onOpenSchedules = {},
            onOpenLock = {},
            onOpenBattery = {},
            onOpenNotifications = {},
            licenseText = { "License" }
        )
    }
}
