package io.github.akileshd.communis.domain.model

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

/** A diary: one kind of thing (#223, #233). An entry is in at most one. */
data class Diary(
    val id: String,
    val name: String,
    val sortOrder: Int,
    val createdAt: Instant,
    /** Set for the four the app keeps: they can't be renamed or deleted, only hidden. */
    val builtIn: BuiltInDiary? = null,
    val hidden: Boolean = false,
)

/** The diaries the app keeps (#233); stored by [key] in `diaries.builtIn`, made in this order. */
enum class BuiltInDiary(val key: String, val defaultName: String) {
    ANIME_MANGA("ANIME_MANGA", "Anime & Manga"),
    MOVIES("MOVIES", "Movies"),
    TV("TV", "TV"),
    BOOKS("BOOKS", "Books"),
    ;

    companion object {
        fun ofKey(key: String?): BuiltInDiary? = entries.firstOrNull { it.key == key }
    }
}

/** Diary name rules (#233): the folder rules (#52) with 30 characters. Unique ignoring case among diaries. */
object DiaryName {
    const val MAX_LENGTH = 30

    /** Diaries in all, hidden ones included. */
    const val MAX_DIARIES = 12

    /** The app's own tab for entries without a diary (#245): no diary can take its name. */
    private const val OTHERS_KEY = "others"

    /** [key] is reserved; a diary that already has it ([currentKey]) keeps it. */
    fun isReserved(key: String, currentKey: String? = null): Boolean = key == OTHERS_KEY && currentKey != OTHERS_KEY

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
            else -> Validation.Valid(name, keyOf(name))
        }
    }

    fun keyOf(name: String): String = Normalizer.normalize(name.trim(), Normalizer.Form.NFC).lowercase(Locale.ROOT)
}

sealed interface DiaryResult {
    data class Success(val diary: Diary) : DiaryResult
    data object BlankName : DiaryResult
    data object TooLong : DiaryResult
    data object DuplicateName : DiaryResult

    /** Already 12 diaries (#233). */
    data object Full : DiaryResult

    /** Built-ins can't be renamed or deleted (#233). */
    data object BuiltIn : DiaryResult
    data object NotFound : DiaryResult
}

/** A diary with how many entries are in it (for the manage sheet's delete confirmation). */
data class DiarySummary(val diary: Diary, val entryCount: Int)

/** One diary row (#233, #234): a light projection with only what the row draws. */
data class DiaryRow(
    val id: String,
    val title: String?,
    val bodyPrefix: String,
    val coverImageId: String?,
    val defaultCoverKey: String?,
    val accentColor: Int?,
    val experiencedOn: LocalDate,
    val createdAt: Instant,
    val pinned: Boolean,
    val details: io.github.akileshd.communis.domain.details.EntryDetails,
    val hasVoice: Boolean,
    val inThread: Boolean,
    val inComfortPile: Boolean,
)
