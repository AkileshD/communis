package io.github.akileshd.communis.core.storage

import androidx.compose.ui.graphics.Color
import io.github.akileshd.communis.core.designsystem.component.EntryCardUi
import io.github.akileshd.communis.core.designsystem.cover.CoverPalettes
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.domain.model.Entry
import io.github.akileshd.communis.domain.model.SearchResult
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
