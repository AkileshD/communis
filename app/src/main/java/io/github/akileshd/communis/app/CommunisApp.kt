package io.github.akileshd.communis.app

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.akileshd.communis.app.navigation.ArchiveRoute
import io.github.akileshd.communis.app.navigation.CommunisNavHost
import io.github.akileshd.communis.app.navigation.EditorRoute
import io.github.akileshd.communis.app.navigation.HomeRoute
import io.github.akileshd.communis.app.navigation.ProfileRoute
import io.github.akileshd.communis.app.navigation.SearchRoute
import io.github.akileshd.communis.app.navigation.openTabFromBar
import io.github.akileshd.communis.core.database.DatabaseOpenResult
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.component.BottomTab
import io.github.akileshd.communis.core.designsystem.component.CommunisBottomBar
import io.github.akileshd.communis.feature.folders.ui.CommunisSnackbarHost
import io.github.akileshd.communis.feature.folders.ui.OrganiseHost
import io.github.akileshd.communis.feature.folders.ui.OrganiseViewModel
import io.github.akileshd.communis.feature.keyloss.ui.DatabaseFailedScreen
import io.github.akileshd.communis.feature.keyloss.ui.KeyLossNotice
import io.github.akileshd.communis.feature.keyloss.ui.KeyLossScreen
import io.github.akileshd.communis.feature.backup.ui.RestoreRoute
import io.github.akileshd.communis.feature.lock.domain.LockView
import io.github.akileshd.communis.feature.lock.ui.LockRoute
import io.github.akileshd.communis.feature.lock.ui.LockViewModel
import io.github.akileshd.communis.feature.search.ui.SearchViewModel
import io.github.akileshd.communis.feature.share.IncomingShareViewModel
import io.github.akileshd.communis.feature.updates.ui.UpdateTrigger

/**
 * Opens the journal first; shows the key-loss screen (#55) instead of the app if it can't be
 * decrypted; then the app lock (#191). A shared file (#110) is only ever routed inside
 * [AppShell], i.e. after both; under the key-loss screen it is deleted.
 */
@Composable
fun CommunisApp(
    modifier: Modifier = Modifier,
    gate: AppGateViewModel = hiltViewModel(),
    share: IncomingShareViewModel = hiltViewModel(),
) {
    val state by gate.state.collectAsStateWithLifecycle()
    when (val s = state) {
        null -> Unit // Opening: the window background shows, as on a cold start.
        DatabaseOpenResult.Ready -> LockGate(modifier) { AppShell(share, modifier) }
        DatabaseOpenResult.KeyLost -> {
            LaunchedEffect(Unit) { share.arrivals.collect { share.discardAll() } }
            KeyLossRestore(onRestored = gate::retry, modifier = modifier)
        }
        is DatabaseOpenResult.Failed -> DatabaseFailedScreen(onRetry = gate::retry, modifier = modifier)
    }
}

private enum class KeyLossStep { Explain, Notice, Restore, AutoNotice, AutoRestore }

/**
 * Key-loss screen → the notice (#195) → the Restore flow. After a restore, [onRestored] sends the
 * app back through the gate: database open → lock → shell.
 */
@Composable
private fun KeyLossRestore(onRestored: () -> Unit, modifier: Modifier = Modifier) {
    var step by rememberSaveable { mutableStateOf(KeyLossStep.Explain) }
    when (step) {
        KeyLossStep.Explain -> KeyLossScreen(
            modifier, restoreAvailable = true, onRestore = { step = KeyLossStep.Notice }, onAutoRestore = { step = KeyLossStep.AutoNotice },
        )
        KeyLossStep.AutoNotice -> {
            BackHandler { step = KeyLossStep.Explain }
            KeyLossNotice(onContinue = { step = KeyLossStep.AutoRestore }, modifier = modifier)
        }
        KeyLossStep.AutoRestore -> {
            BackHandler { step = KeyLossStep.Explain }
            io.github.akileshd.communis.feature.backup.auto.ui.AutoRestoreRoute(
                onClose = { step = KeyLossStep.Explain }, keyLoss = true, onDone = onRestored, modifier = modifier,
            )
        }
        KeyLossStep.Notice -> {
            BackHandler { step = KeyLossStep.Explain }
            KeyLossNotice(onContinue = { step = KeyLossStep.Restore }, modifier = modifier)
        }
        KeyLossStep.Restore -> {
            BackHandler { step = KeyLossStep.Explain }
            RestoreRoute(onClose = { step = KeyLossStep.Explain }, keyLoss = true, onDone = onRestored, modifier = modifier)
        }
    }
}

/**
 * While locked the shell isn't composed at all; its saved state (back stack, the editor) waits in
 * a [SaveableStateHolder] and its ViewModels live on, so unlocking returns to the same screen.
 */
@Composable
private fun LockGate(modifier: Modifier = Modifier, lock: LockViewModel = hiltViewModel(), shell: @Composable () -> Unit) {
    val state by lock.uiState.collectAsState()
    val holder = rememberSaveableStateHolder()
    LifecycleStartEffect(lock) {
        lock.refreshScreenLock()
        onStopOrDispose {}
    }
    when (state.view) {
        LockView.Opening -> Unit // The setting is being read (a few ms): the window background shows.
        LockView.Unlocked -> holder.SaveableStateProvider(SHELL_STATE) { shell() }
        LockView.Locked, LockView.ReadError -> LockRoute(state, lock, modifier)
    }
}

private const val SHELL_STATE = "shell"

/** Bottom bar on the top-level tabs (Home · Search · (+) · Archive · Profile); other screens are full-screen. */
@Composable
private fun AppShell(
    share: IncomingShareViewModel,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    organise: OrganiseViewModel = hiltViewModel(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentTab = backStackEntry?.destination?.toBottomTab()
    val snackbars = remember { SnackbarHostState() }
    // A shared image: to the editor waiting on "Find on the web", else a new entry (#110).
    LaunchedEffect(share) {
        share.arrivals.collect {
            share.route()?.let { key -> navController.navigate(EditorRoute(shareKey = key)) }
        }
    }

    UpdateTrigger()
    Scaffold(
        modifier = modifier,
        // Above the bottom bar on tabs; above the gesture bar elsewhere.
        snackbarHost = { CommunisSnackbarHost(snackbars, if (currentTab == null) Modifier.navigationBarsPadding() else Modifier) },
        containerColor = CommunisTheme.colors.background,
        contentColor = CommunisTheme.colors.onBackground,
        // Screens handle their own insets (full-bleed entry header, editor above the keyboard).
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (currentTab != null) {
                CommunisBottomBar(
                    selected = currentTab,
                    onSelect = { tab ->
                        navController.openTabFromBar(tab.route(), fromAnotherTab = tab != currentTab)
                        // Opening Search from the bar focuses its field; coming back from an entry doesn't.
                        if (tab == BottomTab.Search) navController.currentBackStackEntry?.savedStateHandle?.set(SearchViewModel.KEY_FOCUS, true)
                    },
                    onCreate = { navController.navigate(EditorRoute()) },
                )
            }
        },
    ) { innerPadding ->
        // Long press, folder picker and delete/undo are available on every screen (DECISIONS.md #98).
        OrganiseHost(organise, snackbars) {
            CommunisNavHost(
                navController = navController,
                modifier = Modifier.padding(innerPadding),
            )
        }
    }
}

private fun NavDestination.toBottomTab(): BottomTab? = when {
    hierarchy.any { it.hasRoute<HomeRoute>() } -> BottomTab.Home
    hierarchy.any { it.hasRoute<SearchRoute>() } -> BottomTab.Search
    hierarchy.any { it.hasRoute<ArchiveRoute>() } -> BottomTab.Archive
    hierarchy.any { it.hasRoute<ProfileRoute>() } -> BottomTab.Profile
    else -> null
}

private fun BottomTab.route(): Any = when (this) {
    BottomTab.Home -> HomeRoute
    BottomTab.Search -> SearchRoute
    BottomTab.Archive -> ArchiveRoute
    BottomTab.Profile -> ProfileRoute
}
