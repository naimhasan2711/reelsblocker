package com.nakibul.hassan.reelsblocker.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nakibul.hassan.reelsblocker.R
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.theme.ReelsTokens
import com.nakibul.hassan.reelsblocker.feature.home.navigation.HomeRoute
import com.nakibul.hassan.reelsblocker.feature.home.navigation.homeScreen
import com.nakibul.hassan.reelsblocker.feature.lock.navigation.LockRoute
import com.nakibul.hassan.reelsblocker.feature.lock.navigation.lockScreen
import com.nakibul.hassan.reelsblocker.feature.onboarding.navigation.OnboardingRoute
import com.nakibul.hassan.reelsblocker.feature.onboarding.navigation.onboardingScreen
import com.nakibul.hassan.reelsblocker.feature.schedule.navigation.ScheduleRoute
import com.nakibul.hassan.reelsblocker.feature.schedule.navigation.scheduleScreen
import com.nakibul.hassan.reelsblocker.feature.settings.navigation.SettingsRoute
import com.nakibul.hassan.reelsblocker.feature.settings.navigation.settingsScreen
import com.nakibul.hassan.reelsblocker.feature.stats.navigation.StatsRoute
import com.nakibul.hassan.reelsblocker.feature.stats.navigation.statsScreen
import kotlin.reflect.KClass

/** The three top-level destinations shown in the navigation bar. */
private enum class TopLevel(
    val route: Any,
    val routeClass: KClass<*>,
    @DrawableRes val icon: Int,
    @StringRes val label: Int
) {
    Home(HomeRoute, HomeRoute::class, ReelsIcons.Home, R.string.nav_home),
    Stats(StatsRoute, StatsRoute::class, ReelsIcons.BarChart, R.string.nav_stats),
    Settings(SettingsRoute, SettingsRoute::class, ReelsIcons.Tune, R.string.nav_settings)
}

/**
 * App shell: navigation bar for the top-level screens; sub-screens (schedules, lock) slide in over
 * it. Onboarding is the start destination until it is completed, then popped for good.
 */
@Composable
fun ReelsApp(
    onboardingCompleted: Boolean,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showBar = TopLevel.entries.any { destination.isOn(it.routeClass) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { if (showBar) ReelsNavigationBar(destination, navController) }
    ) { padding ->
        ReelsNavHost(
            navController = navController,
            startDestination = if (onboardingCompleted) HomeRoute else OnboardingRoute,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding)
        )
    }
}

@Composable
private fun ReelsNavigationBar(
    destination: NavDestination?,
    navController: NavHostController
) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        TopLevel.entries.forEach { item ->
            NavigationBarItem(
                selected = destination.isOn(item.routeClass),
                onClick = {
                    navController.navigate(item.route) {
                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(painterResource(item.icon), contentDescription = null) },
                label = { Text(stringResource(item.label)) },
                colors =
                    NavigationBarItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
            )
        }
    }
}

private fun NavDestination?.isOn(route: KClass<*>): Boolean = this?.hierarchy?.any { it.hasRoute(route) } == true

@Composable
fun ReelsNavHost(
    navController: NavHostController,
    startDestination: Any,
    modifier: Modifier = Modifier
) {
    val motion = ReelsTokens.motion
    val duration = if (motion.reduced) 0 else motion.durationMedium
    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier,
        enterTransition = { enter(duration) },
        exitTransition = { exit(duration) },
        popEnterTransition = { popEnter(duration) },
        popExitTransition = { popExit(duration) }
    ) {
        onboardingScreen(
            onFinished = {
                navController.navigate(HomeRoute) { popUpTo<OnboardingRoute> { inclusive = true } }
            }
        )
        homeScreen()
        statsScreen()
        settingsScreen(
            onOpenSchedules = { navController.navigate(ScheduleRoute) },
            onOpenLock = { navController.navigate(LockRoute) }
        )
        scheduleScreen(onBack = navController::popBackStack)
        lockScreen(onBack = navController::popBackStack)
    }
}

/** Schedules and Lock are pushed over Settings; everything else is a tab or the onboarding. */
private fun NavBackStackEntry.isSubScreen(): Boolean =
    destination.hasRoute(ScheduleRoute::class) || destination.hasRoute(LockRoute::class)

/** Sub-screens slide in from the end edge (mirrored in RTL); tab switches cross-fade. */
private fun AnimatedContentTransitionScope<NavBackStackEntry>.enter(duration: Int): EnterTransition =
    if (targetState.isSubScreen()) {
        slideIntoContainer(
            SlideDirection.Start,
            tween(duration)
        )
    } else {
        fadeIn(tween(duration))
    }

private fun exit(duration: Int): ExitTransition = fadeOut(tween(duration))

private fun popEnter(duration: Int): EnterTransition = fadeIn(tween(duration))

private fun AnimatedContentTransitionScope<NavBackStackEntry>.popExit(duration: Int): ExitTransition =
    if (initialState.isSubScreen()) {
        slideOutOfContainer(
            SlideDirection.End,
            tween(duration)
        )
    } else {
        fadeOut(tween(duration))
    }
