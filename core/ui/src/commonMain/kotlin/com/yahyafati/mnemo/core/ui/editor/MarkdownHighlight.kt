package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.em
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.model.markdown.Markdown
import com.yahyafati.mnemo.core.model.markdown.Markdown.SpanKind

/** How each kind of [Markdown.Span] looks in a card field. */
@Immutable
class HighlightStyles(private val styles: Map<SpanKind, SpanStyle>) {
    operator fun get(kind: SpanKind): SpanStyle? = styles[kind]
}

/** The field's highlighting in the current theme: markers muted, TeX in mono and tinted, clozes in the brand color. */
@Composable
fun rememberHighlightStyles(): HighlightStyles {
    val colors = MaterialTheme.colorScheme
    val mono = MnemoTheme.fonts.jetBrainsMono
    return remember(colors, mono) {
        val muted = colors.onSurfaceVariant.copy(alpha = 0.7f)
        HighlightStyles(
            mapOf(
                SpanKind.Marker to SpanStyle(color = muted),
                SpanKind.Bold to SpanStyle(fontWeight = FontWeight.Bold),
                SpanKind.Italic to SpanStyle(fontStyle = FontStyle.Italic),
                SpanKind.Strike to SpanStyle(textDecoration = TextDecoration.LineThrough),
                SpanKind.Code to SpanStyle(fontFamily = mono, fontSize = 0.9.em, background = colors.surfaceContainerHigh),
                SpanKind.Math to SpanStyle(fontFamily = mono, fontSize = 0.9.em, color = colors.tertiary),
                SpanKind.MathDelimiter to SpanStyle(fontFamily = mono, fontSize = 0.9.em, color = muted),
                SpanKind.Cloze to SpanStyle(background = colors.primaryContainer.copy(alpha = 0.3f)),
                SpanKind.ClozeMarker to SpanStyle(color = colors.primary, fontWeight = FontWeight.Bold),
                SpanKind.ClozeHint to SpanStyle(color = muted, fontStyle = FontStyle.Italic),
                SpanKind.Media to SpanStyle(
                    fontFamily = mono,
                    fontSize = 0.8.em,
                    color = colors.onSecondaryContainer,
                    background = colors.secondaryContainer,
                ),
            ),
        )
    }
}

/**
 * What the field shows for a card text: the text itself, with a long `media:<sha256>` shortened, and where each style
 * goes. Built from [Markdown.spans], so what is highlighted is what renders (editing roadmap E6).
 */
class HighlightPlan private constructor(
    /** Display changes, left to right and not overlapping: [Replacement.start] until [Replacement.end] shows as [Replacement.text]. */
    val replacements: List<Replacement>,
    /** The spans, with offsets in the stored text; [shown] moves an offset into the shown one. */
    val spans: List<Markdown.Span>,
) {
    data class Replacement(val start: Int, val end: Int, val text: String)

    /** Where [offset] of the stored text is in the shown text. An offset inside a shortened part goes to its end. */
    fun shown(offset: Int): Int {
        var shift = 0
        for (r in replacements) {
            if (offset <= r.start) break
            if (offset < r.end) return r.start + shift + r.text.length
            shift += r.text.length - (r.end - r.start)
        }
        return offset + shift
    }

    companion object {
        /** `media:` and this many characters of the hash stay; the rest shows as `…`. */
        const val MEDIA_KEPT = "media:".length + 8

        fun of(text: String): HighlightPlan {
            val spans = Markdown.spans(text)
            val replacements = spans
                .filter { it.kind == SpanKind.Media && it.end - it.start > MEDIA_KEPT + 1 }
                .map { Replacement(it.start + MEDIA_KEPT, it.end, "…") }
                .sortedBy { it.start }
            return HighlightPlan(replacements, spans)
        }
    }
}

/**
 * Highlights the Markdown of a card field (editing roadmap E6). Only what is shown changes: the stored text, which is
 * what is saved, synced and exported, is never touched.
 */
class MarkdownHighlight(private val styles: HighlightStyles) : OutputTransformation {
    override fun TextFieldBuffer.transformOutput() {
        val plan = HighlightPlan.of(asCharSequence().toString())
        if (plan.spans.isEmpty()) return
        // From the end, so the earlier offsets still hold; styles come after the text is final.
        for (r in plan.replacements.asReversed()) replace(r.start, r.end, r.text)
        for (span in plan.spans) {
            val style = styles[span.kind] ?: continue
            val start = plan.shown(span.start)
            val end = plan.shown(span.end)
            if (end > start) addStyle(style, start, end)
        }
    }

    override fun equals(other: Any?) = other is MarkdownHighlight && other.styles == styles

    override fun hashCode() = styles.hashCode()
}
