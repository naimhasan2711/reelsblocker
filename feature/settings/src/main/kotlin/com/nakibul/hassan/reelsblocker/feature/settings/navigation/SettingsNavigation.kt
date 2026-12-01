package com.nakibul.hassan.reelsblocker.feature.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.nakibul.hassan.reelsblocker.feature.settings.SettingsRoute as SettingsScreenRoute
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

fun NavGraphBuilder.settingsScreen(
    onOpenSchedules: () -> Unit,
    onOpenLock: () -> Unit
) {
    composable<SettingsRoute> { SettingsScreenRoute(onOpenSchedules = onOpenSchedules, onOpenLock = onOpenLock) }
}
