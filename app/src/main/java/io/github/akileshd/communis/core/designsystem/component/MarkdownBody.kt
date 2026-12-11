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

/**
 * Renders the provisional Markdown subset (DECISIONS.md #20) for reading: Literata 17/29 in the
 * Reading colour. Quotes are roman Ink with a 22 dp indent and no bar (DESIGN.md: no italic heads);
 * only the user's own _italic_ is slanted. Voice tokens are drawn by [voice] where they sit.
 */
@Composable
fun MarkdownBody(
    blocks: List<Markdown.Block>,
    modifier: Modifier = Modifier,
    /** Draws a voice note in place (#126); unknown ids draw nothing. */
    voice: @Composable (audioId: String) -> Unit = {},
) {
    val body = CommunisTheme.type.body
    val palette = CommunisTheme.palette
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.xxs)) {
        blocks.forEach { block ->
            when (block) {
                is Markdown.Block.Voice -> voice(block.audioId)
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

private fun List<Markdown.Span>.annotated(): AnnotatedString = buildAnnotatedString {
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
