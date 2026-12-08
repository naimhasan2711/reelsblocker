package com.nakibul.hassan.reelsblocker.core.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.core.model.PhoneBrand

/**
 * Numbered steps that stop a phone maker's own battery manager from closing Reels Blocker
 * (ADR-056, dontkillmyapp.com lists the same makers). Menu names vary between OS versions, so the
 * steps say where the setting usually is.
 */
fun keepAliveSteps(brand: PhoneBrand): List<Int> =
    when (brand) {
        PhoneBrand.Vivo ->
            listOf(R.string.core_ui_keep_vivo_1, R.string.core_ui_keep_vivo_2, R.string.core_ui_keep_vivo_3)

        PhoneBrand.Xiaomi ->
            listOf(R.string.core_ui_keep_xiaomi_1, R.string.core_ui_keep_xiaomi_2, R.string.core_ui_keep_xiaomi_3)

        PhoneBrand.Oppo ->
            listOf(R.string.core_ui_keep_oppo_1, R.string.core_ui_keep_oppo_2, R.string.core_ui_keep_oppo_3)

        PhoneBrand.Huawei -> listOf(R.string.core_ui_keep_huawei_1, R.string.core_ui_keep_huawei_2)

        PhoneBrand.Samsung -> listOf(R.string.core_ui_keep_samsung_1, R.string.core_ui_keep_samsung_2)
    }

/** The maker's own auto-start or battery screens, tried in order (they move between OS versions). */
private fun screensFor(brand: PhoneBrand): List<ComponentName> =
    when (brand) {
        PhoneBrand.Vivo ->
            listOf(
                ComponentName(
                    "com.vivo.permissionmanager",
                    "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"
                ),
                ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                ComponentName(
                    "com.vivo.abe",
                    "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity"
                )
            )

        PhoneBrand.Xiaomi ->
            listOf(
                ComponentName(
                    "com.miui.securitycenter",
                    "com.miui.permcenter.autostart.AutoStartManagementActivity"
                )
            )

        PhoneBrand.Oppo ->
            listOf(
                ComponentName(
                    "com.coloros.safecenter",
                    "com.coloros.safecenter.permission.startup.StartupAppListActivity"
                ),
                ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")
            )

        PhoneBrand.Huawei ->
            listOf(
                ComponentName(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
                ),
                ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")
            )

        PhoneBrand.Samsung ->
            listOf(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"))
    }

/**
 * Opens the maker's auto-start or battery screen; falls back to this app's own settings page,
 * which every phone has.
 */
fun Context.openKeepAliveSettings(manufacturer: String) {
    val screens = PhoneBrand.of(manufacturer)?.let(::screensFor).orEmpty()
    val opened =
        screens.any { screen ->
            runCatching {
                startActivity(Intent().setComponent(screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
        }
    if (!opened) {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

@Composable
fun KeepAliveSteps(
    brand: PhoneBrand,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.sm)) {
        keepAliveSteps(brand).forEachIndexed { index, step ->
            Text(
                stringResource(R.string.core_ui_keep_step, index + 1, stringResource(step)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

/** "Stop your phone from closing Reels Blocker": the steps plus a shortcut to the maker's settings. */
@Composable
fun KeepAliveDialog(
    brand: PhoneBrand,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.core_ui_keep_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(ReelsTokens.spacing.md)) {
                Text(
                    stringResource(R.string.core_ui_keep_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                KeepAliveSteps(brand)
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.core_ui_keep_open)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.core_ui_keep_done)) }
        }
    )
}
