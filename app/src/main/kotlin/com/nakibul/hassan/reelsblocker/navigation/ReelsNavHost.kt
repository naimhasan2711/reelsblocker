package com.nakibul.hassan.reelsblocker.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.nakibul.hassan.reelsblocker.feature.home.navigation.HomeRoute
import com.nakibul.hassan.reelsblocker.feature.home.navigation.homeScreen

/** Root navigation graph. Features contribute destinations via `NavGraphBuilder` extensions. */
@Composable
fun ReelsNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController()
) {
    NavHost(navController = navController, startDestination = HomeRoute, modifier = modifier) {
        homeScreen()
    }
}
