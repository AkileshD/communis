package io.github.akileshd.communis.feature.updates.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.feature.updates.data.UpdateCoordinator
import javax.inject.Inject
import kotlinx.coroutines.awaitCancellation

@HiltViewModel
class UpdateTriggerViewModel @Inject constructor(private val coordinator: UpdateCoordinator) : ViewModel() {
    fun onJournalShown() = coordinator.onJournalShown()
}

/**
 * In the app shell, which exists only while unlocked: each time the app comes to the foreground, once the journal's
 * first frame is drawn, the coordinator counts the start and runs the daily check if it is on and due (#206).
 * Never at cold start before the journal is shown, never in the background.
 */
@Composable
fun UpdateTrigger(viewModel: UpdateTriggerViewModel = hiltViewModel()) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, viewModel) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            withFrameNanos { }
            viewModel.onJournalShown()
            awaitCancellation()
        }
    }
}
