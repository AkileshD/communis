package io.github.akileshd.communis.feature.updates.domain

import io.github.akileshd.communis.core.network.update.ReleaseVersion

/** When the daily check runs (DECISIONS.md #206). Check now ignores this. */
object UpdateSchedule {
    const val INTERVAL_MILLIS: Long = 24L * 60 * 60 * 1000

    /**
     * Due when the user turned the check on and the last attempt (failed or not) is at least 24 h ago, or there was
     * none. A last attempt in the future means the clock was set back: due, rather than silent for days.
     */
    fun isDue(enabled: Boolean, lastAttemptAtMillis: Long?, nowMillis: Long): Boolean {
        if (!enabled) return false
        val last = lastAttemptAtMillis ?: return true
        return nowMillis < last || nowMillis - last >= INTERVAL_MILLIS
    }
}

/** The sheets Home can show, at most one per app session (#207, #208). */
enum class HomeSheet { WhatsNew, Question, UpdatePrompt }

/** Everything [HomeSheets.pick] looks at. */
data class HomeSheetInput(
    val installedCode: Long,
    val installed: ReleaseVersion?,
    val lastSeenCode: Long?,
    /** The bundled What's new text for this version isn't empty (debug builds bundle none). */
    val whatsNewAvailable: Boolean,
    val questionAnswered: Boolean,
    val hasEntries: Boolean,
    val launchCount: Int,
    val latestKnown: ReleaseVersion?,
    val dismissed: ReleaseVersion?,
    val shownThisSession: Boolean,
)

object HomeSheets {
    /** What's new, then the question, then the prompt; nothing once one was shown this session. */
    fun pick(input: HomeSheetInput): HomeSheet? = with(input) {
        when {
            shownThisSession -> null
            whatsNewAvailable && lastSeenCode != null && installedCode > lastSeenCode -> HomeSheet.WhatsNew
            !questionAnswered && (hasEntries || launchCount >= 2) -> HomeSheet.Question
            promptDue(installed, latestKnown, dismissed) -> HomeSheet.UpdatePrompt
            else -> null
        }
    }

    /** A known version newer than the installed one, not dismissed for it or anything newer. */
    fun promptDue(installed: ReleaseVersion?, latestKnown: ReleaseVersion?, dismissed: ReleaseVersion?): Boolean {
        if (installed == null || latestKnown == null) return false
        if (!ReleaseVersion.isNewer(latestKnown, installed)) return false
        return dismissed == null || ReleaseVersion.isNewer(latestKnown, dismissed)
    }
}

/** The Muted line under Settings → Updates (#208). */
sealed interface UpdateStatus {
    data object NeverChecked : UpdateStatus

    data object UpToDate : UpdateStatus

    data class Available(val version: ReleaseVersion) : UpdateStatus

    /** The last attempt failed; [atMillis] is when a check last got an answer. */
    data class LastChecked(val atMillis: Long) : UpdateStatus

    companion object {
        fun of(installed: ReleaseVersion?, latestKnown: ReleaseVersion?, lastAttemptAtMillis: Long?, lastSuccessAtMillis: Long?): UpdateStatus =
            when {
                installed != null && latestKnown != null && ReleaseVersion.isNewer(latestKnown, installed) -> Available(latestKnown)
                lastSuccessAtMillis == null -> NeverChecked
                lastAttemptAtMillis != null && lastAttemptAtMillis > lastSuccessAtMillis -> LastChecked(lastSuccessAtMillis)
                else -> UpToDate
            }
    }
}
