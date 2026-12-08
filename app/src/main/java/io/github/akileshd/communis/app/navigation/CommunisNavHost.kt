package io.github.akileshd.communis.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import io.github.akileshd.communis.feature.archive.ui.ArchiveScreen
import io.github.akileshd.communis.feature.editor.ui.EditorRoute as EditorDestination
import io.github.akileshd.communis.feature.entry.ui.EntryRoute as EntryDestination
import io.github.akileshd.communis.feature.home.ui.AllEntriesRoute as AllEntriesDestination
import io.github.akileshd.communis.feature.home.ui.HomeRoute as HomeDestination
import io.github.akileshd.communis.feature.profile.ui.ProfileScreen
import io.github.akileshd.communis.feature.search.ui.SearchScreen

@Composable
fun CommunisNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    val openEntry: (String) -> Unit = { id -> navController.navigate(EntryRoute(id)) }
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        composable<HomeRoute> {
            HomeDestination(
                onOpenEntry = openEntry,
                onSeeAll = { navController.navigate(AllEntriesRoute) },
                onOpenProfile = { navController.navigateToTab(ProfileRoute) },
                onResumeDraft = { draft -> navController.navigate(EditorRoute(entryId = draft.entryId, draftId = draft.id)) },
            )
        }
        composable<SearchRoute> { SearchScreen() }
        composable<ArchiveRoute> { ArchiveScreen() }
        composable<ProfileRoute> { ProfileScreen() }
        composable<AllEntriesRoute> {
            AllEntriesDestination(onBack = { navController.popBackStack() }, onOpenEntry = openEntry)
        }
        composable<EditorRoute> {
            EditorDestination(
                onClose = { navController.popBackStack() },
                onSaved = { id ->
                    navController.navigate(EntryRoute(id)) {
                        popUpTo<EditorRoute> { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable<EntryRoute> {
            EntryDestination(
                onBack = { navController.popBackStack() },
                onEdit = { id -> navController.navigate(EditorRoute(entryId = id)) },
            )
        }
    }
}

/** Switch tabs keeping each tab's own back stack. */
fun NavHostController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
