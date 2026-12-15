package io.github.akileshd.communis.feature.updates.data

import io.github.akileshd.communis.core.common.ApplicationScope
import io.github.akileshd.communis.core.datastore.UpdatePreferencesRepository
import io.github.akileshd.communis.core.network.update.ReleaseVersion
import io.github.akileshd.communis.core.network.update.UpdateCheckResult
import io.github.akileshd.communis.core.network.update.UpdateChecker
import io.github.akileshd.communis.feature.updates.domain.UpdateSchedule
import java.time.Clock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs the update check (DECISIONS.md #206): the daily one when due, from the app shell in the foreground after
 * unlock, and Check now. One check at a time; every attempt is recorded; a newer version is stored. Also holds the
 * per-session state: whether a Home sheet was shown, and whether this start was counted.
 */
@Singleton
class UpdateCoordinator @Inject constructor(
    private val checker: UpdateChecker,
    private val prefs: UpdatePreferencesRepository,
    private val installed: InstalledVersion,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val launchCounted = AtomicBoolean(false)
    private val sheetShown = AtomicBoolean(false)
    private val _checking = MutableStateFlow(false)

    /** A check is running (Settings shows "Checking…"). */
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    /** The journal is on screen, unlocked, in the foreground: count this start once, then check if due. */
    fun onJournalShown() {
        scope.launch {
            if (launchCounted.compareAndSet(false, true)) {
                prefs.countLaunch()
                prefs.initLastSeenVersionCode(installed.code)
            }
            checkIfDue()
        }
    }

    /** The daily check, if it's on and due; skipped (null) when not, or when a check is already running. */
    suspend fun checkIfDue(): UpdateCheckResult? {
        val p = prefs.current()
        if (!UpdateSchedule.isDue(p.checkEnabled, p.lastCheckAtMillis, clock.millis())) return null
        if (!mutex.tryLock()) return null
        return try { run() } finally { mutex.unlock() }
    }

    /** Settings → Check now: runs even with the daily check off (#206). */
    suspend fun checkNow(): UpdateCheckResult = mutex.withLock { run() }

    /** True the first time this session; Home shows at most one sheet per session (#208). */
    fun claimSheet(): Boolean = sheetShown.compareAndSet(false, true)

    val sheetShownThisSession: Boolean get() = sheetShown.get()

    private suspend fun run(): UpdateCheckResult {
        _checking.value = true
        return try {
            prefs.recordAttempt(clock.millis())
            val result = checker.latest()
            if (result is UpdateCheckResult.Latest) {
                val current = installed.release
                val newer = result.version.takeIf { current != null && ReleaseVersion.isNewer(it, current) }
                prefs.recordSuccess(clock.millis(), newer?.toString())
            }
            result
        } finally {
            _checking.value = false
        }
    }
}
