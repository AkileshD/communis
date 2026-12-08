package io.github.akileshd.communis.domain.model

import java.text.Normalizer
import java.util.Locale

/**
 * Folder name rules (DECISIONS.md #52): trimmed, not blank, at most [MAX_LENGTH] characters,
 * unique ignoring case. Uniqueness is checked on [Valid.key]: the NFC-normalised, lower-cased name.
 */
object FolderName {
    const val MAX_LENGTH = 50

    sealed interface Validation {
        data class Valid(val name: String, val key: String) : Validation
        data object Blank : Validation
        data object TooLong : Validation
    }

    fun validate(raw: String): Validation {
        val name = Normalizer.normalize(raw.trim(), Normalizer.Form.NFC)
        return when {
            name.isEmpty() -> Validation.Blank
            name.codePointCount(0, name.length) > MAX_LENGTH -> Validation.TooLong
            else -> Validation.Valid(name, name.lowercase(Locale.ROOT))
        }
    }
}
