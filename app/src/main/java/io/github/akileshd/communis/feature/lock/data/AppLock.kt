package io.github.akileshd.communis.feature.lock.data

import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.common.ElapsedRealtime
import io.github.akileshd.communis.core.common.OwnScreens
import io.github.akileshd.communis.core.datastore.AppPreferencesRepository
import io.github.akileshd.communis.feature.lock.domain.LockMemory
import io.github.akileshd.communis.feature.lock.domain.LockRules
import io.github.akileshd.communis.feature.lock.domain.LockSetting
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/**
 * The app lock's state for the whole process (DECISIONS.md #191). `MainActivity` feeds it
 * `ON_START`/`ON_STOP`; the gate shows the lock screen from [setting] and [memory] via
 * [LockRules.view]; screens we open ourselves report through [OwnScreens].
 */
@Singleton
class AppLock @Inject constructor(
    prefs: AppPreferencesRepository,
    private val elapsed: ElapsedRealtime,
    @ApplicationScope scope: CoroutineScope,
) : OwnScreens {
    // Declared before [setting]: its eager collector writes here from the first value on.
    private val _memory = MutableStateFlow(LockMemory())
    val memory: StateFlow<LockMemory> = _memory.asStateFlow()

    private val reads = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val setting: StateFlow<LockSetting> = reads
        .flatMapLatest {
            prefs.preferences
                .map<_, LockSetting> { LockSetting.Known(it.appLockEnabled, it.lockAfter) }
                // Never "off" on a failure (#49): the gate shows Try again.
                .catch { emit(LockSetting.ReadError) }
        }
        .onEach { s -> _memory.update { LockRules.settingRead(it, s) } }
        .stateIn(scope, SharingStarted.Eagerly, LockSetting.Loading)

    fun onStart() = _memory.update { LockRules.onStart(it, setting.value, elapsed.millis()) }

    fun onStop(changingConfigurations: Boolean) =
        _memory.update { LockRules.onStop(it, setting.value, elapsed.millis(), changingConfigurations) }

    /** After a successful prompt. */
    fun unlocked() = _memory.update { LockRules.unlocked(it) }

    /** Reads the setting again after a read error. */
    fun retry() = reads.update { it + 1 }

    override fun opening() = _memory.update { LockRules.ownScreenOpening(it, elapsed.millis()) }

    override fun closed() = _memory.update { LockRules.ownScreenClosed(it) }
}
