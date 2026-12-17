package io.github.akileshd.communis.domain.details

/**
 * The Details row's one-line summary (DECISIONS.md #172): what is set, in the row's order:
 * diary (#234) · stamps · first time / again · unfinished · favourite moment · linked · Comfort pile. Empty when
 * nothing is set. The UI turns each part into words ([text] with the app's strings).
 */
object DetailsSummary {
    sealed interface Part {
        /** The diary's name, first (#234). */
        data class Diary(val name: String) : Part
        data class Stamps(val count: Int) : Part
        data class Seen(val experience: Experience) : Part
        data object Unfinished : Part
        data class Moment(val seconds: Int) : Part
        data object Linked : Part
        data object ComfortPile : Part
    }

    fun parts(details: EntryDetails, linked: Boolean, inComfortPile: Boolean, diaryName: String? = null): List<Part> = buildList {
        diaryName?.takeIf { it.isNotBlank() }?.let { add(Part.Diary(it)) }
        if (details.stamps.isNotEmpty()) add(Part.Stamps(details.stamps.size))
        details.experience?.let { add(Part.Seen(it)) }
        if (details.unfinished) add(Part.Unfinished)
        details.moment?.let { add(Part.Moment(it.seconds)) }
        if (linked) add(Part.Linked)
        if (inComfortPile) add(Part.ComfortPile)
    }

    /** The words for each part. */
    interface Words {
        fun stamps(count: Int): String
        fun experience(experience: Experience): String
        val unfinished: String
        val linked: String
        val comfortPile: String
        val separator: String
    }

    fun text(parts: List<Part>, words: Words): String = parts.joinToString(words.separator) { part ->
        when (part) {
            is Part.Diary -> part.name
            is Part.Stamps -> words.stamps(part.count)
            is Part.Seen -> words.experience(part.experience)
            Part.Unfinished -> words.unfinished
            is Part.Moment -> MomentTime.format(part.seconds)
            Part.Linked -> words.linked
            Part.ComfortPile -> words.comfortPile
        }
    }
}
