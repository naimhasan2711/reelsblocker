package com.nakibul.hassan.reelsblocker.feature.schedule.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.nakibul.hassan.reelsblocker.feature.schedule.ScheduleRoute as ScheduleScreenRoute
import kotlinx.serialization.Serializable

@Serializable
data object ScheduleRoute

fun NavGraphBuilder.scheduleScreen(onBack: () -> Unit) {
    composable<ScheduleRoute> { ScheduleScreenRoute(onBack = onBack) }
}
