package com.nakibul.hassan.reelsblocker.feature.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.nakibul.hassan.reelsblocker.feature.settings.SettingsRoute as SettingsScreenRoute
import com.nakibul.hassan.reelsblocker.feature.settings.channels.BlockedChannelsRoute as BlockedChannelsScreenRoute
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

/** Blocked YouTube channels (ADR-073), a sub-screen of Settings. */
@Serializable
data object BlockedChannelsRoute

fun NavGraphBuilder.settingsScreen(
    onOpenSchedules: () -> Unit,
    onOpenLock: () -> Unit,
    onOpenChannels: () -> Unit
) {
    composable<SettingsRoute> {
        SettingsScreenRoute(onOpenSchedules = onOpenSchedules, onOpenLock = onOpenLock, onOpenChannels = onOpenChannels)
    }
}

fun NavGraphBuilder.blockedChannelsScreen(onBack: () -> Unit) {
    composable<BlockedChannelsRoute> { BlockedChannelsScreenRoute(onBack = onBack) }
}
