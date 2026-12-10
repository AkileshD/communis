package io.github.akileshd.communis.feature.search.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import io.github.akileshd.communis.domain.model.SearchExcerpt

/** Builds the one-line excerpt for a search row: matched terms get [matchStyle] (DESIGN.md → Search). */
object ExcerptText {
    fun annotate(marked: String, matchStyle: SpanStyle): AnnotatedString = buildAnnotatedString {
        SearchExcerpt.parse(marked).forEach { segment ->
            if (segment.matched) withStyle(matchStyle) { append(segment.text) } else append(segment.text)
        }
    }
}
