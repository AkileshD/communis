package io.github.akileshd.communis.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import io.github.akileshd.communis.feature.editor.ui.EditorScreen
import io.github.akileshd.communis.feature.entry.ui.EntryScreen
import io.github.akileshd.communis.feature.home.ui.HomeScreen
import io.github.akileshd.communis.feature.profile.ui.ProfileScreen
import io.github.akileshd.communis.feature.search.ui.SearchScreen

@Composable
fun CommunisNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        composable<HomeRoute> {
            HomeScreen(onOpenProfile = { navController.navigate(ProfileRoute) })
        }
        composable<SearchRoute> {
            SearchScreen()
        }
        composable<EditorRoute> {
            EditorScreen(onBack = { navController.popBackStack() })
        }
        composable<EntryRoute> {
            EntryScreen(onBack = { navController.popBackStack() })
        }
        composable<ProfileRoute> {
            ProfileScreen(onBack = { navController.popBackStack() })
        }
    }
}
