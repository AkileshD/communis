package io.github.akileshd.communis.domain.text

import io.github.akileshd.communis.domain.text.Markdown.Block
import io.github.akileshd.communis.domain.text.Markdown.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MarkdownTest {
    @Test fun parsesBlocks() {
        val blocks = Markdown.parse("plain\n\n> quoted\n- item\n* star item")
        assertEquals(
            listOf(
                Block.Paragraph(listOf(Span("plain"))),
                Block.Blank,
                Block.Quote(listOf(Span("quoted"))),
                Block.Bullet(listOf(Span("item"))),
                Block.Bullet(listOf(Span("star item"))),
            ),
            blocks,
        )
    }

    @Test fun parsesInlineIncludingNesting() {
        assertEquals(
            listOf(Span("a "), Span("bold", bold = true), Span(" and "), Span("it", italic = true), Span(".")),
            Markdown.inline("a **bold** and _it_."),
        )
        assertEquals(
            listOf(Span("x "), Span("both", bold = true, italic = true), Span(" y")),
            Markdown.inline("x **_both_** y"),
        )
    }

    @Test fun leavesUnmatchedMarkersAndIntrawordUnderscoresAlone() {
        assertEquals(listOf(Span("2 * 3 = 6 and **open")), Markdown.inline("2 * 3 = 6 and **open"))
        assertEquals(listOf(Span("snake_case_name")), Markdown.inline("snake_case_name"))
    }

    @Test fun displayAgreesWithSearchText() {
        val md = "> **Bold** quote with _style_\n- list *item*"
        val shown = Markdown.parse(md).joinToString("\n") { b ->
            when (b) {
                is Block.Paragraph -> b.spans.joinToString("") { it.text }
                is Block.Quote -> b.spans.joinToString("") { it.text }
                is Block.Bullet -> b.spans.joinToString("") { it.text }
                Block.Blank -> ""
                is Block.Voice -> ""
                is Block.Image -> ""
            }
        }
        assertEquals(PlainText.fromMarkdown(md), shown)
    }
}

class MarkdownEditTest {
    @Test fun toggleInlineWrapsAndUnwraps() {
        val wrapped = MarkdownEdit.toggleInline("say hello now", 4, 9, "**")
        assertEquals(MarkdownEdit.Result("say **hello** now", 6, 11), wrapped)
        val back = MarkdownEdit.toggleInline(wrapped.text, wrapped.selectionStart, wrapped.selectionEnd, "**")
        assertEquals(MarkdownEdit.Result("say hello now", 4, 9), back)
    }

    @Test fun toggleInlineWithCaretInsertsPair() {
        assertEquals(MarkdownEdit.Result("ab__", 3, 3), MarkdownEdit.toggleInline("ab", 2, 2, "_"))
    }

    @Test fun linePrefixAppliesToEveryTouchedLine() {
        val r = MarkdownEdit.toggleLinePrefix("one\ntwo\nthree", 1, 5, "- ")
        assertEquals("- one\n- two\nthree", r.text)
        assertEquals(3, r.selectionStart)
        val back = MarkdownEdit.toggleLinePrefix(r.text, r.selectionStart, r.selectionEnd, "- ")
        assertEquals("one\ntwo\nthree", back.text)
    }

    @Test fun linePrefixOnEmptyText() {
        assertEquals(MarkdownEdit.Result("> ", 2, 2), MarkdownEdit.toggleLinePrefix("", 0, 0, "> "))
    }
}

class EntryTextTest {
    @Test fun titleWinsAndIsTrimmed() = assertEquals("Stalker", EntryText.displayTitle("  Stalker ", "body"))

    @Test fun fallsBackToFirstNonBlankLine() =
        assertEquals("first line", EntryText.displayTitle(" ", "\n  \n first line \nsecond"))

    @Test fun emptyMeansUntitled() = assertNull(EntryText.displayTitle(null, " \n "))

    @Test fun longFirstLineIsShortenedAtAWord() {
        val line = "word ".repeat(40).trim()
        val t = EntryText.displayTitle(null, line)
        requireNotNull(t)
        assertEquals('…', t.last())
        assertEquals(true, t.length <= EntryText.MAX_FALLBACK_TITLE + 1)
        assertEquals(false, t.dropLast(1).endsWith(" "))
    }
}
