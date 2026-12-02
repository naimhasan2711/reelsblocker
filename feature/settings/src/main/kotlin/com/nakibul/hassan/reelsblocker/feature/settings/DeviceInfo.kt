package com.nakibul.hassan.reelsblocker.feature.settings

/** Device facts the screen shows but the view model doesn't own. */
data class DeviceInfo(
    val versionName: String,
    val manufacturer: String,
    val notificationsEnabled: Boolean,
    val supportsDynamicColor: Boolean,
    /** Samsung Browser hides the full address and the page from accessibility services (ADR-046). */
    val samsungBrowserInstalled: Boolean = false
)
