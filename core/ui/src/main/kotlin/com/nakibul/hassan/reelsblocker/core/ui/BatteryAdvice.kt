package com.nakibul.hassan.reelsblocker.core.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Opens the system list of battery-optimization exemptions. The direct "allow" dialog
 * (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) is restricted by Play policy, so the user picks the app
 * there themselves; falls back to the app's own settings page.
 */
fun Context.openBatterySettings() {
    val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val details =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(list) }.onFailure { runCatching { startActivity(details) } }
}

/** Opens Accessibility settings, where the user enables the service. */
fun Context.openAccessibilitySettings() {
    runCatching {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Opens this app's notification settings (Android 8+). */
fun Context.openNotificationSettings() {
    val intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { startActivity(intent) }
}
