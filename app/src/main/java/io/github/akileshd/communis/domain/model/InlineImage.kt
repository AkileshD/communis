package io.github.akileshd.communis.domain.model

/**
 * How one inline image is laid out (DECISIONS.md #135–#137). Stored by [key] in the body token;
 * an unknown key reads as [Auto]. [Auto] is resolved at render time by `LayoutResolver`.
 */
enum class ImageLayout(val key: String) {
    Auto("auto"),
    Full("full"),
    Pair("pair"),
    WrapLeft("wrap-left"),
    WrapRight("wrap-right"),
    Inset("inset"),
    Scrap("scrap"),
    ;

    companion object {
        fun fromKey(key: String?): ImageLayout = entries.firstOrNull { it.key == key } ?: Auto
    }
}

/** One `[[image:<id>|<layout>|<caption>]]` line (#136). [id] is an image ref id or a drawing id. */
data class ImageToken(val id: String, val layout: ImageLayout = ImageLayout.Auto, val caption: String? = null)

/** Images and drawings per entry (#138, provisional; open #40). The cover doesn't count. */
object ImageLimit {
    const val PER_ENTRY = 12

    /** How many more may be added to a body that already holds [count]. Never negative. */
    fun remaining(count: Int): Int = (PER_ENTRY - count).coerceAtLeast(0)
}

/**
 * What an inline token id points at, for display: an image ref directly, or a drawing (its current
 * render, and the untouched base photo if it was drawn on one). [width]/[height] are the shown file's.
 */
data class InlineImage(
    val tokenId: String,
    /** The image file to show (the drawing's render for a drawing). */
    val imageId: String,
    val width: Int,
    val height: Int,
    val drawing: Boolean,
    /** For a drawing on a photo: the original, put back by "Remove drawing" (#142). */
    val baseImageId: String? = null,
) {
    val aspect: Float? get() = if (width > 0 && height > 0) width.toFloat() / height else null
}
