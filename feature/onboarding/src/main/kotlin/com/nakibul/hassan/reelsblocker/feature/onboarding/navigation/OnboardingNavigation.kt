package com.nakibul.hassan.reelsblocker.feature.onboarding.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.nakibul.hassan.reelsblocker.feature.onboarding.OnboardingRoute as OnboardingScreenRoute
import kotlinx.serialization.Serializable

@Serializable
data object OnboardingRoute

fun NavGraphBuilder.onboardingScreen(onFinished: () -> Unit) {
    composable<OnboardingRoute> { OnboardingScreenRoute(onFinished = onFinished) }
}
