package io.github.akileshd.communis.domain.model

import java.time.LocalDate

/** A letter to later (DECISIONS.md #160): an entry with an "opens on" date. */
object Letter {
    /** Until its date a letter is left out of every list but search. */
    fun isWaiting(opensOn: LocalDate?, today: LocalDate): Boolean = opensOn != null && opensOn > today

    /** What a new letter starts with. */
    fun defaultDate(today: LocalDate): LocalDate = today.plusYears(1)
}

/** What Archive says about letters that haven't opened: never their titles. */
data class WaitingLetters(val count: Int, val next: LocalDate?) {
    companion object {
        val NONE = WaitingLetters(0, null)
    }
}
