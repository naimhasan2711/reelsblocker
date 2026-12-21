package com.nakibul.hassan.reelsblocker.feature.home.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.nakibul.hassan.reelsblocker.feature.home.HomeScreenRoute
import kotlinx.serialization.Serializable

/** Type-safe route for the Home destination. */
@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(
    onOpenLock: () -> Unit = {},
    onOpenChannels: () -> Unit = {}
) {
    composable<HomeRoute> { HomeScreenRoute(onOpenLock = onOpenLock, onOpenChannels = onOpenChannels) }
}
