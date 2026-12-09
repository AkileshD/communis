package io.github.akileshd.communis.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.core.datastore.ThemeMode
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The saved light/dark choice; null until read, so the first frame isn't the wrong theme. */
@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val preferences: AppPreferencesRepository,
) : ViewModel() {
    val mode: StateFlow<ThemeMode?> = preferences.preferences
        .map { it.themeMode }
        // A broken preferences file must not keep the app from drawing: follow the system.
        .catch { emit(ThemeMode.SYSTEM) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Switches to the opposite of what is shown now; from then on the choice is explicit. */
    fun setDark(dark: Boolean) {
        viewModelScope.launch { preferences.setThemeMode(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) }
    }
}
