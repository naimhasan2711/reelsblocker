package com.nakibul.hassan.reelsblocker.feature.stats.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.nakibul.hassan.reelsblocker.feature.stats.StatsRoute as StatsScreenRoute
import kotlinx.serialization.Serializable

@Serializable
data object StatsRoute

fun NavGraphBuilder.statsScreen() {
    composable<StatsRoute> { StatsScreenRoute() }
}
