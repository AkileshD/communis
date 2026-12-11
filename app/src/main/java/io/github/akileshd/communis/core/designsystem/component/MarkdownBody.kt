package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.text.LayoutResolver
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.domain.text.Markdown

/** Inline pictures for [MarkdownBody] (#136): token id → what to show, and what a tap does. */
@Immutable
data class BodyImages(
    val byId: Map<String, InlineImageUi> = emptyMap(),
    val onOpen: (String) -> Unit = {},
)

/**
 * Renders the provisional Markdown subset (DECISIONS.md #20) for reading: Literata 17/29 in the
 * Reading colour. Quotes are roman Ink with a 22 dp indent and no bar (DESIGN.md: no italic heads);
 * only the user's own _italic_ is slanted. Voice tokens are drawn by [voice] where they sit; image
 * tokens in their layout (#136, #137), resolved by [LayoutResolver]; a wrap takes the paragraph
 * that follows it. [bleed] is the column's side padding (full-width images break out of it).
 */
@Composable
fun MarkdownBody(
    blocks: List<Markdown.Block>,
    modifier: Modifier = Modifier,
    images: BodyImages = BodyImages(),
    bleed: Dp = CommunisTheme.spacing.lg,
    /** Draws a voice note in place (#126); unknown ids draw nothing. */
    voice: @Composable (audioId: String) -> Unit = {},
) {
    val body = CommunisTheme.type.body
    val palette = CommunisTheme.palette
    val fontScale = LocalDensity.current.fontScale
    val placements = remember(blocks, images.byId, fontScale) { placementsFor(blocks, images.byId, fontScale) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.xxs)) {
        val consumed = mutableSetOf<Int>()
        blocks.forEachIndexed { index, block ->
            if (index in consumed) return@forEachIndexed
            when (block) {
                is Markdown.Block.Voice -> voice(block.audioId)
                is Markdown.Block.Image -> {
                    val image = images.byId[block.token.id]?.copy(caption = block.token.caption) ?: return@forEachIndexed
                    val place = placements[index] ?: return@forEachIndexed
                    when {
                        place.groupSize > 1 -> {
                            val members = blocks.indices.filter { placements[it]?.groupStart == place.groupStart && placements[it]?.groupSize == place.groupSize }
                            consumed += members
                            ImageGroup(
                                members.mapNotNull { i -> (blocks[i] as? Markdown.Block.Image)?.let { b -> images.byId[b.token.id]?.copy(caption = b.token.caption) } },
                                onClick = images.onOpen,
                            )
                        }
                        place.layout == ImageLayout.WrapLeft || place.layout == ImageLayout.WrapRight -> {
                            val next = nextParagraph(blocks, index)
                            if (next != null) {
                                consumed += (index + 1)..next
                                WrapParagraph(
                                    image = image,
                                    right = place.layout == ImageLayout.WrapRight,
                                    text = (blocks[next] as Markdown.Block.Paragraph).spans.annotated(),
                                    style = body,
                                    color = palette.reading,
                                    onClick = { images.onOpen(image.tokenId) },
                                )
                            } else {
                                InlineImageBlock(image, place.layout, bleed, onClick = { images.onOpen(image.tokenId) })
                            }
                        }
                        else -> InlineImageBlock(image, place.layout, bleed, onClick = { images.onOpen(image.tokenId) })
                    }
                }
                is Markdown.Block.Blank -> Spacer(Modifier.height(CommunisTheme.spacing.xs))
                is Markdown.Block.Paragraph -> Text(block.spans.annotated(), style = body, color = palette.reading)
                is Markdown.Block.Bullet -> Row {
                    Text("•", style = body, color = palette.faint)
                    Spacer(Modifier.width(CommunisTheme.spacing.sm))
                    Text(block.spans.annotated(), style = body, color = palette.reading)
                }
                is Markdown.Block.Quote -> Text(
                    block.spans.annotated(),
                    style = body,
                    color = palette.ink,
                    modifier = Modifier.padding(start = CommunisTheme.sizes.quoteIndent),
                )
            }
        }
    }
}

/** Blocks as layout slots: unknown image ids draw nothing, so they count as blank lines. */
internal fun placementsFor(blocks: List<Markdown.Block>, byId: Map<String, InlineImageUi>, fontScale: Float): Map<Int, LayoutResolver.Placement> =
    LayoutResolver.resolve(
        blocks.map { b ->
            when (b) {
                is Markdown.Block.Image -> byId[b.token.id]?.let { LayoutResolver.Slot.Image(b.token.id, b.token.layout, it.aspect) } ?: LayoutResolver.Slot.Blank
                is Markdown.Block.Paragraph -> LayoutResolver.Slot.Text
                Markdown.Block.Blank -> LayoutResolver.Slot.Blank
                else -> LayoutResolver.Slot.Other
            }
        },
        fontScale,
    )

/** The index of the paragraph right after [index] (only blank lines between), or null. */
private fun nextParagraph(blocks: List<Markdown.Block>, index: Int): Int? {
    var j = index + 1
    while (j < blocks.size && blocks[j] is Markdown.Block.Blank) j++
    return j.takeIf { blocks.getOrNull(it) is Markdown.Block.Paragraph }
}

internal fun List<Markdown.Span>.annotated(): AnnotatedString = buildAnnotatedString {
    forEach { span ->
        withStyle(
            SpanStyle(
                fontWeight = if (span.bold) FontWeight.SemiBold else null,
                fontStyle = if (span.italic) FontStyle.Italic else null,
            ),
        ) { append(span.text) }
    }
}

private const val PREVIEW_BODY = "A slow film about **light**.\n\n> Next time is next time. Now is now.\n\n- the cassette tapes\n- _that_ ending"

@Preview(showBackground = true)
@Composable
private fun MarkdownBodyPreview() {
    CommunisTheme(darkTheme = false) {
        Surface(color = CommunisTheme.palette.background) {
            MarkdownBody(Markdown.parse(PREVIEW_BODY), Modifier.padding(CommunisTheme.spacing.lg))
        }
    }
}

@Preview(showBackground = true, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MarkdownBodyDarkPreview() {
    CommunisTheme(darkTheme = true) {
        Surface(color = CommunisTheme.palette.background) {
            MarkdownBody(Markdown.parse(PREVIEW_BODY), Modifier.padding(CommunisTheme.spacing.lg))
        }
    }
}
