package io.github.akileshd.communis.feature.share

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.common.IdGenerator
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/**
 * Used by the app shell only, i.e. after the startup gate (ARCHITECTURE.md → Share target):
 * decides where a pending shared image goes. Under the key-loss screen it is discarded instead.
 */
@HiltViewModel
class IncomingShareViewModel @Inject constructor(
    private val holder: PendingShareHolder,
    private val ids: IdGenerator,
) : ViewModel() {
    val arrivals: StateFlow<Int> = holder.arrivals

    /**
     * Routes the pending image: to the editor waiting on "Find on the web" if there is one (returns
     * null), otherwise to a new editor whose key is returned, to open it. Null if nothing is pending.
     */
    fun route(): String? {
        if (!holder.hasPending) return null
        // Shared audio always opens a new entry (#124); only images go back to "Find on the web".
        if (!holder.pendingIsAudio) holder.webWaiter.value?.let { waiting -> if (holder.routeTo(waiting)) return null }
        val key = ids.newId()
        return key.takeIf { holder.routeTo(it) }
    }

    fun discardAll() = holder.discardAll()
}
