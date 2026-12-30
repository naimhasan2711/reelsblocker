package com.nakibul.hassan.reelsblocker.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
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
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GlassBackdrop
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GlassState
import com.nakibul.hassan.reelsblocker.core.designsystem.component.GlidingPill
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalBottomBarInset
import com.nakibul.hassan.reelsblocker.core.designsystem.component.LocalReelsWindow
import com.nakibul.hassan.reelsblocker.core.designsystem.component.ProvideGlassAccessibility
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
import com.nakibul.hassan.reelsblocker.feature.settings.navigation.BlockedChannelsRoute
import com.nakibul.hassan.reelsblocker.feature.settings.navigation.SettingsRoute
import com.nakibul.hassan.reelsblocker.feature.settings.navigation.blockedChannelsScreen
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
    ProvideGlassAccessibility {
        GlassBackdrop(modifier) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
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
                                    ReelsDock(selected, onSelect, glass, Modifier.align(Alignment.BottomCenter))
                                }
                            }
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

/**
 * Floating liquid-glass dock (ADR-047): a capsule above the system navigation area, with content
 * refracting through it. An orange pill glides to the selected tab (ADR-075); the whole item is the touch target.
 */
@Composable
private fun ReelsDock(
    selected: TopLevel,
    onSelect: (TopLevel) -> Unit,
    glass: GlassState,
    modifier: Modifier
) {
    val press = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .navigationBarsPadding()
                .padding(horizontal = DOCK_SIDE_MARGIN.dp, vertical = DOCK_BOTTOM_MARGIN.dp)
                .widthIn(max = DOCK_MAX_WIDTH.dp)
                .fillMaxWidth()
                .height(DOCK_HEIGHT.dp)
                .glassSurface(glass, cornerRadius = DOCK_HEIGHT / 2, interactionSource = press)
                .padding(horizontal = DOCK_INNER_PADDING.dp),
        contentAlignment = Alignment.Center
    ) {
        GlidingPill(TopLevel.entries.indexOf(selected), TopLevel.entries.size) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(DOCK_ITEM_HEIGHT.dp)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = SELECTED_PILL_ALPHA), CircleShape)
            )
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.CenterVertically) {
            TopLevel.entries.forEach { item ->
                DockItem(item, item == selected, press) { onSelect(item) }
            }
        }
    }
}

@Composable
private fun RowScope.DockItem(
    item: TopLevel,
    selected: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val content by animateColorAsState(
        if (selected) colors.primary else colors.onSurface.copy(alpha = UNSELECTED_ALPHA),
        label = "dockItem"
    )
    Column(
        modifier =
            Modifier
                .weight(1f)
                .height(DOCK_ITEM_HEIGHT.dp)
                .clip(CircleShape)
                .selectable(
                    selected = selected,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Tab,
                    onClick = onClick
                ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(painterResource(item.icon), contentDescription = null, tint = content)
        // The dock has a fixed height (screens pad by it), so its labels stop growing at
        // MAX_LABEL_FONT_SCALE: at 200% they overflowed the 52 dp item and overlapped. They still
        // grow up to that point, the icons carry the meaning, and TalkBack reads the full label.
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_LABEL_FONT_SCALE))
        ) {
            Text(
                stringResource(item.label),
                style = MaterialTheme.typography.labelSmall,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private const val DOCK_HEIGHT = 64
private const val DOCK_ITEM_HEIGHT = 52
private const val DOCK_SIDE_MARGIN = 24
private const val DOCK_BOTTOM_MARGIN = 10
private const val DOCK_INNER_PADDING = 6
private const val DOCK_MAX_WIDTH = 440
private const val UNSELECTED_ALPHA = 0.78f
private const val SELECTED_PILL_ALPHA = 0.18f
private const val MAX_LABEL_FONT_SCALE = 1.3f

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
        homeScreen(
            onOpenLock = { navController.navigate(LockRoute) },
            onOpenChannels = { navController.navigate(BlockedChannelsRoute) }
        )
        statsScreen()
        settingsScreen(
            onOpenSchedules = { navController.navigate(ScheduleRoute) },
            onOpenLock = { navController.navigate(LockRoute) }
        )
        scheduleScreen(onBack = navController::popBackStack)
        lockScreen(onBack = navController::popBackStack)
        blockedChannelsScreen(onBack = navController::popBackStack)
    }
}

/** Schedules and Lock are pushed over Settings; everything else is a tab or the onboarding. */
private fun NavBackStackEntry.isSubScreen(): Boolean =
    destination.hasRoute(ScheduleRoute::class) ||
        destination.hasRoute(LockRoute::class) ||
        destination.hasRoute(BlockedChannelsRoute::class)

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
