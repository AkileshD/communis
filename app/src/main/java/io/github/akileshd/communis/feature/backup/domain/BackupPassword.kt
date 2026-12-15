package io.github.akileshd.communis.feature.backup.domain

/** The backup password's only rules (DESIGN.md → Phase 5 → Back up). */
object BackupPassword {
    const val MIN_LENGTH = 10

    enum class Problem { TooShort, Mismatch }

    /** Null when [password] can be used; compares without making Strings. */
    fun check(password: CharSequence, again: CharSequence): Problem? = when {
        password.length < MIN_LENGTH -> Problem.TooShort
        password.length != again.length || password.indices.any { password[it] != again[it] } -> Problem.Mismatch
        else -> null
    }
}
