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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalBottomBarInset
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalReelsWindow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsIcons
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsSizes
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ReelsWindow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glassSource
import com.nakibul.hassan.reelsblocker.core.designsystem.component.glassSurface
import com.nakibul.hassan.reelsblocker.core.designsystem.component.rememberGlassState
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
internal enum class TopLevel(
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
    val selected = TopLevel.entries.firstOrNull { destination.isOn(it.routeClass) }
    val startDestination = if (onboardingCompleted) HomeRoute else OnboardingRoute
    ReelsFrame(selected = selected, onSelect = {
        navController.openTopLevel(it.route)
    }, modifier = modifier) { contentModifier ->
        ReelsNavHost(navController, startDestination, contentModifier)
    }
}

/**
 * The app frame: a navigation rail beside the content on tablets, foldables and landscape phones;
 * on phones a floating glass bar over the content, which tab screens pad by [LocalBottomBarInset].
 * No navigation at all when [selected] is null (onboarding, sub-screens).
 */
@Composable
internal fun ReelsFrame(
    selected: TopLevel?,
    onSelect: (TopLevel) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit
) {
    val glass = rememberGlassState()
    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val window = ReelsWindow.of(maxWidth, maxHeight)
        CompositionLocalProvider(LocalReelsWindow provides window) {
            if (window.useRail) {
                Row(Modifier.fillMaxSize()) {
                    if (selected != null) ReelsNavigationRail(selected, onSelect)
                    content(Modifier.weight(1f))
                }
            } else {
                CompositionLocalProvider(
                    LocalBottomBarInset provides if (selected != null) ReelsSizes.bottomBar else 0.dp
                ) {
                    Box(Modifier.fillMaxSize()) {
                        content(Modifier.fillMaxSize().glassSource(glass))
                        if (selected != null) {
                            ReelsNavigationBar(
                                selected,
                                onSelect,
                                Modifier.align(Alignment.BottomCenter).glassSurface(glass)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun NavHostController.openTopLevel(route: Any) =
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

@Composable
private fun ReelsNavigationBar(
    selected: TopLevel,
    onSelect: (TopLevel) -> Unit,
    modifier: Modifier
) {
    NavigationBar(modifier = modifier, containerColor = Color.Transparent, tonalElevation = 0.dp) {
        TopLevel.entries.forEach { item ->
            NavigationBarItem(
                selected = item == selected,
                onClick = { onSelect(item) },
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

@Composable
private fun ReelsNavigationRail(
    selected: TopLevel,
    onSelect: (TopLevel) -> Unit
) {
    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Spacer(Modifier.weight(1f))
        TopLevel.entries.forEach { item ->
            NavigationRailItem(
                selected = item == selected,
                onClick = { onSelect(item) },
                icon = { Icon(painterResource(item.icon), contentDescription = null) },
                label = { Text(stringResource(item.label)) },
                colors =
                    NavigationRailItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
            )
        }
        Spacer(Modifier.weight(1f))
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
