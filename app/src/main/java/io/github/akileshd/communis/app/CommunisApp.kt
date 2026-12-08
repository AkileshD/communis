package io.github.akileshd.communis.app

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.akileshd.communis.app.navigation.CommunisNavHost
import io.github.akileshd.communis.app.navigation.EditorRoute
import io.github.akileshd.communis.app.navigation.HomeRoute
import io.github.akileshd.communis.app.navigation.SearchRoute
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.BottomTab
import io.github.akileshd.communis.core.designsystem.component.CommunisBottomBar

/** App shell: bottom bar on the top-level tabs (Home, Search); other screens are full-screen. */
@Composable
fun CommunisApp(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = backStackEntry?.destination?.toBottomTab()

    Scaffold(
        modifier = modifier,
        containerColor = CommunisTheme.colors.background,
        contentColor = CommunisTheme.colors.onBackground,
        bottomBar = {
            if (currentTab != null) {
                CommunisBottomBar(
                    selected = currentTab,
                    onSelect = { tab -> navController.navigateToTab(tab) },
                    onCreate = { navController.navigate(EditorRoute()) },
                )
            }
        },
    ) { innerPadding ->
        CommunisNavHost(
            navController = navController,
            modifier = Modifier.padding(innerPadding),
        )
    }
}

private fun NavDestination.toBottomTab(): BottomTab? = when {
    hierarchy.any { it.hasRoute<HomeRoute>() } -> BottomTab.Home
    hierarchy.any { it.hasRoute<SearchRoute>() } -> BottomTab.Search
    else -> null
}

private fun NavHostController.navigateToTab(tab: BottomTab) {
    val route: Any = when (tab) {
        BottomTab.Home -> HomeRoute
        BottomTab.Search -> SearchRoute
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
