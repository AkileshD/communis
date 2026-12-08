package io.github.akileshd.communis.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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

/** Renders the provisional Markdown subset (DECISIONS.md #20) for reading. */
@Composable
fun MarkdownBody(blocks: List<Markdown.Block>, modifier: Modifier = Modifier) {
    val type = CommunisTheme.typography
    val colors = CommunisTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(CommunisTheme.spacing.xxs)) {
        blocks.forEach { block ->
            when (block) {
                is Markdown.Block.Blank -> Spacer(Modifier.height(CommunisTheme.spacing.xs))
                is Markdown.Block.Paragraph -> Text(block.spans.annotated(), style = type.bodyLarge, color = colors.onBackground)
                is Markdown.Block.Bullet -> Row {
                    Text("•", style = type.bodyLarge, color = colors.primary)
                    Spacer(Modifier.width(CommunisTheme.spacing.sm))
                    Text(block.spans.annotated(), style = type.bodyLarge, color = colors.onBackground)
                }
                is Markdown.Block.Quote -> Row(Modifier.height(IntrinsicSize.Min).padding(vertical = CommunisTheme.spacing.xs)) {
                    Box(
                        Modifier
                            .width(CommunisTheme.sizes.hairline * 2)
                            .fillMaxHeight()
                            .background(colors.primary),
                    )
                    Spacer(Modifier.width(CommunisTheme.spacing.md))
                    Text(
                        block.spans.annotated(),
                        style = type.titleLarge.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal),
                        color = colors.onBackground,
                    )
                }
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

@Preview(showBackground = true)
@Composable
private fun MarkdownBodyPreview() {
    CommunisTheme {
        MarkdownBody(
            Markdown.parse("A slow film about **light**.\n\n> Nothing happens, beautifully.\n\n- the shower scene\n- _that_ ending"),
            Modifier.padding(CommunisTheme.spacing.lg),
        )
    }
}
