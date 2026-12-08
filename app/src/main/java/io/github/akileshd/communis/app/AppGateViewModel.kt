package io.github.akileshd.communis.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.database.DatabaseOpenResult
import io.github.akileshd.communis.core.database.DatabaseOpener
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Opens the encrypted database before any screen touches it. State null = still opening. */
@HiltViewModel
class AppGateViewModel @Inject constructor(
    private val opener: DatabaseOpener,
) : ViewModel() {
    private val _state = MutableStateFlow<DatabaseOpenResult?>(null)
    val state: StateFlow<DatabaseOpenResult?> = _state.asStateFlow()

    init {
        retry()
    }

    fun retry() {
        _state.value = null
        viewModelScope.launch { _state.value = opener.open() }
    }
}
