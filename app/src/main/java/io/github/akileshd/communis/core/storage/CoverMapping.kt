package io.github.akileshd.communis.core.storage

import androidx.compose.ui.graphics.Color
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.core.designsystem.component.InlineImageUi
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.InlineImage
import io.github.akileshd.communis.domain.model.SearchResult
import io.github.akileshd.communis.domain.model.ThreadEntry
import io.github.akileshd.communis.domain.text.EntryText

/** Builds what the UI needs to draw an entry's cover. */
fun ImageStore.coverFor(entry: Entry): CoverUi {
    val palette = CoverPalettes.forEntry(entry.defaultCoverKey, entry.id)
    val title = EntryText.displayTitle(entry.title, entry.bodyPlain)
    val imageId = entry.coverImageId ?: return CoverUi.Default(palette, title)
    return CoverUi.Image(fileFor(imageId), entry.accentColor?.let(::Color), palette, title)
}

fun ImageStore.cardFor(entry: Entry): EntryCardUi = EntryCardUi(
    id = entry.id,
    title = EntryText.displayTitle(entry.title, entry.bodyPlain),
    experiencedOn = entry.experiencedOn,
    cover = coverFor(entry),
    wordCount = EntryText.wordCount(entry.bodyPlain),
)

/** Cover for a search row (light projection: the title fallback comes from the body prefix). */
fun ImageStore.coverFor(result: SearchResult): CoverUi {
    val palette = CoverPalettes.forEntry(result.defaultCoverKey, result.id)
    val title = EntryText.displayTitle(result.title, result.bodyPrefix)
    val imageId = result.coverImageId ?: return CoverUi.Default(palette, title)
    return CoverUi.Image(fileFor(imageId), result.accentColor?.let(::Color), palette, title)
}

/** Cover for a thread member or a linked entry (#167): a light projection like a search row. */
fun ImageStore.coverFor(entry: ThreadEntry): CoverUi {
    val palette = CoverPalettes.forEntry(entry.defaultCoverKey, entry.id)
    val title = EntryText.displayTitle(entry.title, entry.bodyPrefix)
    val imageId = entry.coverImageId ?: return CoverUi.Default(palette, title)
    return CoverUi.Image(fileFor(imageId), entry.accentColor?.let(::Color), palette, title)
}

/** Cover for a diary row (#234): a light projection like a search row. */
fun ImageStore.coverFor(row: io.github.akileshd.communis.domain.model.DiaryRow): CoverUi {
    val palette = CoverPalettes.forEntry(row.defaultCoverKey, row.id)
    val title = EntryText.displayTitle(row.title, row.bodyPrefix)
    val imageId = row.coverImageId ?: return CoverUi.Default(palette, title)
    return CoverUi.Image(fileFor(imageId), row.accentColor?.let(::Color), palette, title)
}

/** Inline token ids → what the image components draw (#136). Captions come from the tokens. */
fun Map<String, InlineImage>.toUi(store: ImageStore): Map<String, InlineImageUi> = mapNotNull { (id, img) ->
    val aspect = img.aspect ?: return@mapNotNull null
    id to InlineImageUi(tokenId = id, file = store.fileFor(img.imageId), aspect = aspect, caption = null, drawing = img.drawing, hasBase = img.baseImageId != null)
}.toMap()
