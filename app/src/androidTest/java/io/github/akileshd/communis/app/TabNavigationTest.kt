package io.github.akileshd.communis.app

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.navigation.NavDestination
import androidx.navigation.NavDestinationBuilder
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.Navigator
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.akileshd.communis.app.navigation.ArchiveRoute
import io.github.akileshd.communis.app.navigation.EntryRoute
import io.github.akileshd.communis.app.navigation.HomeRoute
import io.github.akileshd.communis.app.navigation.SearchRoute
import io.github.akileshd.communis.app.navigation.openTabFromBar
import io.github.akileshd.communis.feature.search.ui.SearchViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * DECISIONS.md #116 on a real [NavHostController] with the app's own bar logic ([openTabFromBar]):
 * Search opened from another tab starts fresh (new back stack entry, so a new SearchViewModel and
 * an empty SavedStateHandle); back from an opened result keeps the same entry and its state; other
 * tabs still restore theirs. Destinations use a plain navigator, so no UI is composed.
 */
@RunWith(AndroidJUnit4::class)
class TabNavigationTest {
    @Navigator.Name("test")
    private class PlainNavigator : Navigator<NavDestination>() {
        override fun createDestination() = NavDestination(this)
    }

    private class TestOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    private fun controller(): NavHostController {
        val nav = NavHostController(ApplicationProvider.getApplicationContext<Context>())
        nav.setLifecycleOwner(TestOwner().apply { registry.currentState = Lifecycle.State.RESUMED })
        nav.setViewModelStore(ViewModelStore())
        val navigator = PlainNavigator()
        nav.navigatorProvider.addNavigator(navigator)
        val graph = NavGraphBuilder(nav.navigatorProvider, HomeRoute::class, null, emptyMap())
        listOf(HomeRoute::class, SearchRoute::class, ArchiveRoute::class, EntryRoute::class).forEach { route ->
            graph.destination(NavDestinationBuilder(navigator, route, emptyMap()))
        }
        nav.graph = graph.build()
        return nav
    }

    private val NavHostController.current get() = checkNotNull(currentBackStackEntry)

    @Test fun searchFromAnotherTabStartsFresh() = onMain {
        val nav = controller()
        nav.openTabFromBar(SearchRoute, fromAnotherTab = true)
        val first = nav.current
        first.savedStateHandle[SearchViewModel.KEY_QUERY] = "quiet"

        nav.openTabFromBar(HomeRoute, fromAnotherTab = true)
        nav.openTabFromBar(SearchRoute, fromAnotherTab = true)

        val second = nav.current
        assertTrue(second.destination.route.orEmpty().contains("SearchRoute"))
        assertNotEquals("a new Search entry (and so a new ViewModel)", first.id, second.id)
        assertNull(second.savedStateHandle.get<String>(SearchViewModel.KEY_QUERY))
        // The dropped stack is not left behind: Home is the only entry under Search.
        assertEquals(listOf("HomeRoute", "SearchRoute"), nav.currentBackStack.value.mapNotNull { it.destination.route?.substringAfterLast('.') })
    }

    @Test fun backFromAnOpenedResultKeepsTheSearch() = onMain {
        val nav = controller()
        nav.openTabFromBar(SearchRoute, fromAnotherTab = true)
        val search = nav.current
        search.savedStateHandle[SearchViewModel.KEY_QUERY] = "quiet"

        nav.navigate(EntryRoute("e1"))
        nav.popBackStack()

        assertEquals(search.id, nav.current.id)
        assertEquals("quiet", nav.current.savedStateHandle.get<String>(SearchViewModel.KEY_QUERY))
    }

    @Test fun otherTabsAndSearchReselectStillRestore() = onMain {
        val nav = controller()
        nav.openTabFromBar(ArchiveRoute, fromAnotherTab = true)
        val archive = nav.current
        nav.openTabFromBar(HomeRoute, fromAnotherTab = true)
        nav.openTabFromBar(ArchiveRoute, fromAnotherTab = true)
        assertEquals(archive.id, nav.current.id)

        nav.openTabFromBar(SearchRoute, fromAnotherTab = true)
        val search = nav.current
        search.savedStateHandle[SearchViewModel.KEY_QUERY] = "quiet"
        nav.openTabFromBar(SearchRoute, fromAnotherTab = false)
        assertEquals(search.id, nav.current.id)
        assertEquals("quiet", nav.current.savedStateHandle.get<String>(SearchViewModel.KEY_QUERY))
    }
}
