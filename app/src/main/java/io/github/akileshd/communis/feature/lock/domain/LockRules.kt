package io.github.akileshd.communis.feature.lock.domain

import io.github.akileshd.communis.core.datastore.LockAfter

/** What the lock knows about its own setting. A read error is never "off" (DECISIONS.md #49, #191). */
sealed interface LockSetting {
    data object Loading : LockSetting
    data object ReadError : LockSetting
    data class Known(val enabled: Boolean, val lockAfter: LockAfter) : LockSetting
}

/** What the gate shows. */
enum class LockView { Opening, Locked, Unlocked, ReadError }

/**
 * The lock's memory between lifecycle events. All times are `elapsedRealtime` millis.
 * [promptRequest] goes up each time the lock should ask by itself (it came down, or the app was
 * left while locked), so the prompt opens once per arrival and never loops after a cancel.
 */
data class LockMemory(
    /** A cold start is locked until the setting says the lock is off. */
    val locked: Boolean = true,
    val leftAt: Long? = null,
    val ownScreenSince: Long? = null,
    val promptRequest: Int = 1,
)

/**
 * The lock as pure functions (DECISIONS.md #184, #191). Leaving is `ON_STOP`, returning `ON_START`.
 * Immediately locks at `ON_STOP` itself, so the journal never shows on return; 1 and 5 minutes
 * lock at `ON_START` when the time away is at least the setting. A configuration change isn't
 * leaving, and neither is a screen we opened ourselves, for up to [OWN_SCREEN_LIMIT_MS].
 */
object LockRules {
    const val OWN_SCREEN_LIMIT_MS = 300_000L

    /** An own screen must stop us soon after it is opened to count; a stale mark is ignored. */
    const val OWN_SCREEN_ARM_MS = 10_000L

    fun view(setting: LockSetting, memory: LockMemory): LockView = when (setting) {
        LockSetting.Loading -> LockView.Opening
        LockSetting.ReadError -> LockView.ReadError
        is LockSetting.Known -> if (setting.enabled && memory.locked) LockView.Locked else LockView.Unlocked
    }

    /** With the lock off nothing is locked, so turning it on later doesn't lock straight away. */
    fun settingRead(memory: LockMemory, setting: LockSetting): LockMemory =
        if (setting is LockSetting.Known && !setting.enabled) memory.copy(locked = false) else memory

    fun ownScreenOpening(memory: LockMemory, now: Long): LockMemory = memory.copy(ownScreenSince = now)

    /**
     * A result can arrive before `ON_START`; the mark then stays until [onStart] reads it. While
     * we're in front (a dialog-like screen that never stopped us) it is dropped at once.
     */
    fun ownScreenClosed(memory: LockMemory): LockMemory =
        if (memory.leftAt != null) memory else memory.copy(ownScreenSince = null)

    fun onStop(memory: LockMemory, setting: LockSetting, now: Long, changingConfigurations: Boolean): LockMemory {
        if (changingConfigurations) return memory
        val own = memory.ownScreenSince?.let { now - it in 0..OWN_SCREEN_ARM_MS } == true
        val left = memory.copy(leftAt = now, ownScreenSince = if (own) memory.ownScreenSince else null)
        if (own) return left
        val lockNow = when (setting) {
            LockSetting.Loading, LockSetting.ReadError -> true
            is LockSetting.Known -> setting.enabled && setting.lockAfter == LockAfter.IMMEDIATELY
        }
        // Leaving while locked asks again on return; so does a lock that comes down now.
        val ask = lockNow || (memory.locked && setting.isOnOrUnknown())
        return left.copy(locked = memory.locked || lockNow, promptRequest = if (ask) memory.promptRequest + 1 else memory.promptRequest)
    }

    fun onStart(memory: LockMemory, setting: LockSetting, now: Long): LockMemory {
        val leftAt = memory.leftAt
        val back = memory.copy(leftAt = null, ownScreenSince = null)
        if (leftAt == null || memory.locked) return back
        val away = (now - leftAt).coerceAtLeast(0L)
        val lockNow = when (setting) {
            LockSetting.Loading, LockSetting.ReadError -> true
            is LockSetting.Known -> setting.enabled &&
                if (memory.ownScreenSince != null) away >= OWN_SCREEN_LIMIT_MS else away >= setting.lockAfter.millis
        }
        return if (lockNow) back.copy(locked = true, promptRequest = memory.promptRequest + 1) else back
    }

    fun unlocked(memory: LockMemory): LockMemory = memory.copy(locked = false)

    private fun LockSetting.isOnOrUnknown() = this !is LockSetting.Known || enabled
}
