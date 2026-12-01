package com.nakibul.hassan.reelsblocker.feature.lock.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.nakibul.hassan.reelsblocker.feature.lock.LockRoute as LockScreenRoute
import kotlinx.serialization.Serializable

@Serializable
data object LockRoute

fun NavGraphBuilder.lockScreen(onBack: () -> Unit) {
    composable<LockRoute> { LockScreenRoute(onBack = onBack) }
}
