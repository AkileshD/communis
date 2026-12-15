package io.github.akileshd.communis.feature.updates.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.akileshd.communis.core.datastore.UpdatePreferencesRepository
import io.github.akileshd.communis.core.network.update.ReleaseVersion
import io.github.akileshd.communis.feature.updates.data.InstalledVersion
import io.github.akileshd.communis.feature.updates.data.UpdateCoordinator
import io.github.akileshd.communis.feature.updates.data.WhatsNewSource
import io.github.akileshd.communis.feature.updates.domain.HomeSheet
import io.github.akileshd.communis.feature.updates.domain.HomeSheetInput
import io.github.akileshd.communis.feature.updates.domain.HomeSheets
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** The one sheet Home shows this session, if any (DECISIONS.md #207, #208). */
@Immutable
sealed interface UpdateSheetUi {
    data class WhatsNew(val version: String, val text: String) : UpdateSheetUi

    data object Question : UpdateSheetUi

    data class Prompt(val version: String) : UpdateSheetUi
}

@HiltViewModel
class UpdateSheetsViewModel @Inject constructor(
    private val coordinator: UpdateCoordinator,
    private val prefs: UpdatePreferencesRepository,
    private val installed: InstalledVersion,
    private val whatsNew: WhatsNewSource,
) : ViewModel() {
    private val hasEntries = MutableStateFlow<Boolean?>(null)
    private val _sheet = MutableStateFlow<UpdateSheetUi?>(null)
    val sheet: StateFlow<UpdateSheetUi?> = _sheet.asStateFlow()

    init {
        viewModelScope.launch {
            val text = whatsNew.text()
            combine(prefs.preferences, hasEntries.filterNotNull()) { p, entries -> p to entries }.collect { (p, entries) ->
                if (_sheet.value != null || coordinator.sheetShownThisSession) return@collect
                val pick = HomeSheets.pick(
                    HomeSheetInput(
                        installedCode = installed.code,
                        installed = installed.release,
                        lastSeenCode = p.lastSeenVersionCode,
                        whatsNewAvailable = text.isNotEmpty(),
                        questionAnswered = p.questionAnswered,
                        hasEntries = entries,
                        launchCount = p.launchCount,
                        latestKnown = p.latestKnownVersion?.let(ReleaseVersion::parse),
                        dismissed = p.dismissedVersion?.let(ReleaseVersion::parse),
                        shownThisSession = false,
                    ),
                ) ?: return@collect
                if (!coordinator.claimSheet()) return@collect
                _sheet.value = when (pick) {
                    HomeSheet.WhatsNew -> {
                        // Recorded as seen when shown (#208), so it never comes back for this version.
                        prefs.setLastSeenVersionCode(installed.code)
                        UpdateSheetUi.WhatsNew(installed.name, text)
                    }
                    HomeSheet.Question -> UpdateSheetUi.Question
                    HomeSheet.UpdatePrompt -> UpdateSheetUi.Prompt(p.latestKnownVersion.orEmpty())
                }
            }
        }
    }

    /** Home has its content: whether the journal has any entry decides the question's timing (#207). */
    fun onHomeContent(hasAnyEntry: Boolean) {
        hasEntries.value = hasAnyEntry
    }

    fun onWhatsNewDone() {
        _sheet.value = null
    }

    fun onCheckDaily() {
        _sheet.value = null
        viewModelScope.launch {
            prefs.answerQuestion(checkDaily = true)
            coordinator.checkIfDue()
        }
    }

    /** Not now, Back or a swipe down: never asked again; Settings can turn it on (#207). */
    fun onNotNow() {
        _sheet.value = null
        viewModelScope.launch { prefs.answerQuestion(checkDaily = false) }
    }

    /** Later: asked again only for a newer version (#208). Get it closes the sheet too. */
    fun onPromptClosed(version: String, dismissed: Boolean) {
        _sheet.value = null
        if (dismissed) viewModelScope.launch { prefs.dismiss(version) }
    }
}
