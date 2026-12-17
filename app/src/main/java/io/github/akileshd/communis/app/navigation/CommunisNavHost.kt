package io.github.akileshd.communis.app.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.motion.CoverTransitions
import io.github.akileshd.communis.core.designsystem.motion.ProvideDestinationScope
import io.github.akileshd.communis.feature.archive.ui.ArchiveRoute as ArchiveDestination
import io.github.akileshd.communis.feature.archive.ui.LookingBack
import io.github.akileshd.communis.feature.archive.ui.MemoryRoute as MemoryDestination
import io.github.akileshd.communis.feature.archive.ui.ThenAndNowRoute as ThenAndNowDestination
import io.github.akileshd.communis.feature.archive.ui.YearInCoversRoute as YearInCoversDestination
import io.github.akileshd.communis.feature.diary.ui.DiaryRoute as DiaryDestination
import io.github.akileshd.communis.feature.editor.ui.EditorRoute as EditorDestination
import io.github.akileshd.communis.feature.entry.ui.EntryRoute as EntryDestination
import io.github.akileshd.communis.feature.folders.ui.FolderRoute as FolderDestination
import io.github.akileshd.communis.feature.home.ui.AllEntriesRoute as AllEntriesDestination
import io.github.akileshd.communis.feature.home.ui.HomeRoute as HomeDestination
import io.github.akileshd.communis.feature.profile.ui.ProfileRoute as ProfileScreenRoute
import io.github.akileshd.communis.feature.backup.ui.BackupRoute as BackupScreenRoute
import io.github.akileshd.communis.feature.backup.ui.RestoreRoute as RestoreScreenRoute
import io.github.akileshd.communis.feature.backup.auto.ui.AutoBackupFlowRoute as AutoBackupFlowScreenRoute
import io.github.akileshd.communis.feature.backup.auto.ui.AutoRestoreRoute as AutoRestoreScreenRoute
import io.github.akileshd.communis.feature.about.ui.AboutRoute as AboutScreenRoute
import io.github.akileshd.communis.feature.about.ui.LicencesRoute as LicencesScreenRoute
import io.github.akileshd.communis.feature.quotecard.ui.QuoteCardRoute as QuoteCardDestination
import io.github.akileshd.communis.feature.search.ui.SearchRoute as SearchDestination
import io.github.akileshd.communis.feature.search.ui.SearchViewModel

@Composable
fun CommunisNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    val openEntry: (String) -> Unit = { id -> navController.navigate(EntryRoute(id)) }
    val motion = CommunisTheme.motion
    // Tabs and most screens: a quiet 120 ms crossfade, no slide. The entry view fades its field in
    // over 180 ms while the tapped cover morphs into the hero (shared bounds, core/designsystem/motion).
    val fade = tween<Float>(motion.tabSwitch)
    val entryFade = tween<Float>(motion.fieldFade)
    CoverTransitions {
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = modifier,
            enterTransition = { fadeIn(fade) },
            exitTransition = { fadeOut(fade) },
            popEnterTransition = { fadeIn(fade) },
            popExitTransition = { fadeOut(fade) },
        ) {
            composable<HomeRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) {
                ProvideDestinationScope {
                    HomeDestination(
                        onOpenEntry = openEntry,
                        onSeeAll = { navController.navigate(AllEntriesRoute) },
                        onResumeDraft = { draft -> navController.navigate(EditorRoute(entryId = draft.entryId, draftId = draft.id)) },
                        onWrite = { navController.navigate(EditorRoute()) },
                        onOpenDiary = { navController.navigate(DiaryRoute()) },
                    )
                }
            }
            composable<SearchRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) { entry ->
                // Set by the bottom bar (CommunisApp): focus the field when the tab is opened from it.
                val focus by entry.savedStateHandle.getStateFlow(SearchViewModel.KEY_FOCUS, false).collectAsStateWithLifecycle()
                ProvideDestinationScope {
                    SearchDestination(
                        onOpenEntry = openEntry,
                        focusRequested = focus,
                        onFocusConsumed = { entry.savedStateHandle[SearchViewModel.KEY_FOCUS] = false },
                    )
                }
            }
            composable<ArchiveRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) {
                ProvideDestinationScope {
                    ArchiveDestination(
                        onOpenEntry = openEntry,
                        onOpenFolder = { id -> navController.navigate(FolderRoute(id)) },
                        onWriteLetter = { navController.navigate(EditorRoute(letter = true)) },
                        onOpenDiary = { navController.navigate(DiaryRoute()) },
                        onLookBack = { kind ->
                            navController.navigate(
                                when (kind) {
                                    LookingBack.YearInCovers -> YearInCoversRoute
                                    LookingBack.Memory -> MemoryRoute
                                    LookingBack.ThenAndNow -> ThenAndNowRoute
                                },
                            )
                        },
                    )
                }
            }
            composable<FolderRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) {
                ProvideDestinationScope {
                    FolderDestination(onBack = { navController.popBackStack() }, onOpenEntry = openEntry)
                }
            }
            composable<DiaryRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) {
                ProvideDestinationScope {
                    DiaryDestination(onBack = { navController.popBackStack() }, onOpenEntry = openEntry)
                }
            }
            composable<YearInCoversRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) {
                ProvideDestinationScope {
                    YearInCoversDestination(onBack = { navController.popBackStack() }, onOpenEntry = openEntry)
                }
            }
            composable<MemoryRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) {
                ProvideDestinationScope {
                    MemoryDestination(onBack = { navController.popBackStack() }, onOpenEntry = openEntry)
                }
            }
            composable<ThenAndNowRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) {
                ProvideDestinationScope {
                    ThenAndNowDestination(onBack = { navController.popBackStack() }, onOpenEntry = openEntry)
                }
            }
            composable<ProfileRoute> {
                ProfileScreenRoute(
                    onBackUp = { navController.navigate(BackupRoute) { launchSingleTop = true } },
                    onRestore = { navController.navigate(RestoreRoute) { launchSingleTop = true } },
                    onAutoFlow = { mode -> navController.navigate(AutoBackupFlowRoute(mode.name)) { launchSingleTop = true } },
                    onAutoRestore = { navController.navigate(AutoRestoreRoute()) { launchSingleTop = true } },
                    onAbout = { navController.navigate(AboutRoute) { launchSingleTop = true } },
                )
            }
            composable<AboutRoute> {
                AboutScreenRoute(
                    onBack = { navController.popBackStack<AboutRoute>(inclusive = true) },
                    onLicences = { navController.navigate(LicencesRoute) { launchSingleTop = true } },
                )
            }
            composable<LicencesRoute> { LicencesScreenRoute(onBack = { navController.popBackStack<LicencesRoute>(inclusive = true) }) }
            composable<BackupRoute> { BackupScreenRoute(onClose = { navController.popBackStack<BackupRoute>(inclusive = true) }) }
            composable<RestoreRoute> { RestoreScreenRoute(onClose = { navController.popBackStack<RestoreRoute>(inclusive = true) }) }
            composable<AutoBackupFlowRoute> { AutoBackupFlowScreenRoute(onClose = { navController.popBackStack() }) }
            composable<AutoRestoreRoute> { AutoRestoreScreenRoute(onClose = { navController.popBackStack() }) }
            composable<AllEntriesRoute>(
                exitTransition = { if (targetState.destination.hasRoute<EntryRoute>()) fadeOut(entryFade) else fadeOut(fade) },
                popEnterTransition = { if (initialState.destination.hasRoute<EntryRoute>()) fadeIn(entryFade) else fadeIn(fade) },
            ) {
                ProvideDestinationScope {
                    AllEntriesDestination(onBack = { navController.popBackStack() }, onOpenEntry = openEntry)
                }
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
            composable<EntryRoute>(
                enterTransition = { fadeIn(entryFade) },
                popExitTransition = { fadeOut(entryFade) },
            ) {
                ProvideDestinationScope {
                    EntryDestination(
                        onBack = { navController.popBackStack() },
                        onEdit = { id -> navController.navigate(EditorRoute(entryId = id)) },
                        onQuoteCard = { id -> navController.navigate(QuoteCardRoute(id)) },
                        onOpenEntry = openEntry,
                        onOpenDiary = { id -> navController.navigate(DiaryRoute(id)) },
                    )
                }
            }
            composable<QuoteCardRoute> { QuoteCardDestination(onClose = { navController.popBackStack<QuoteCardRoute>(inclusive = true) }) }
        }
    }
}

/** Switch tabs keeping each tab's own back stack ([restoreState] false: open it as new). */
fun NavHostController.navigateToTab(route: Any, restoreState: Boolean = true) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        this.restoreState = restoreState
    }
}

/**
 * Bottom bar tap (DECISIONS.md #116). Opening Search from another tab starts a new search: its
 * saved back stack (query, filters, scroll, ViewModel) is dropped instead of restored. Back from an
 * opened result doesn't come through here, so it keeps everything. Every other tap is [navigateToTab].
 */
fun NavHostController.openTabFromBar(route: Any, fromAnotherTab: Boolean) {
    if (route == SearchRoute && fromAnotherTab) {
        clearBackStack<SearchRoute>()
        navigateToTab(route, restoreState = false)
    } else {
        navigateToTab(route)
    }
}
