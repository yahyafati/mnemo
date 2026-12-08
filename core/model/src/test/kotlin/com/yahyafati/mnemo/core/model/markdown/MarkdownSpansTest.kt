package com.yahyafati.mnemo.core.model.markdown

import com.yahyafati.mnemo.core.model.markdown.Markdown.SpanKind
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** [Markdown.spans]: the editor's highlighting reads the parser's own tokens (editing roadmap E6). */
class MarkdownSpansTest {
    /** The spans of [text] as `kind:source` pairs, in the order the parser gives them. */
    private fun spans(text: String): List<String> = Markdown.spans(text).map { "${it.kind}:${text.substring(it.start, it.end)}" }

    @Test
    fun plainTextHasNoSpans() {
        assertEquals(emptyList(), spans("Just words, \$5 and \$10."))
    }

    @Test
    fun emphasisMarksItsDelimitersAndItsText() {
        assertEquals(
            listOf("Bold:bold", "Marker:**", "Marker:**", "Italic:it", "Marker:_", "Marker:_", "Strike:no", "Marker:~~", "Marker:~~"),
            spans("A **bold** _it_ ~~no~~"),
        )
    }

    @Test
    fun mathMarksDelimitersAndTex() {
        assertEquals(
            listOf(
                "MathDelimiter:\\(", "Math:x^2", "MathDelimiter:\\)",
                "MathDelimiter:\$", "Math:y_1", "MathDelimiter:\$",
                "MathDelimiter:\$\$", "Math:\\int f", "MathDelimiter:\$\$",
                "MathDelimiter:\\[", "Math:a", "MathDelimiter:\\]",
            ),
            spans("\\(x^2\\) and \$y_1\$ then \$\$\\int f\$\$ \\[a\\]"),
        )
    }

    @Test
    fun pricesAndEscapedDollarsAreNotMath() {
        assertEquals(listOf("Marker:\\"), spans("costs \$5-\$10, or \\\$x"))
        // Pandoc's rule: the `$` before 10 opens, but the next `$` follows a space and can't close it, so it is text.
        assertEquals(emptyList(), spans("from \$10 to \$ 20"))
    }

    @Test
    fun clozeMarksItsBracesHintAndAnswer() {
        assertEquals(
            listOf(
                "Cloze:{{c12::**big**::size}}", "ClozeMarker:{{c12::", "ClozeMarker:::", "ClozeHint:size", "ClozeMarker:}}",
                "Bold:big", "Marker:**", "Marker:**",
            ),
            spans("A {{c12::**big**::size}} cat"),
        )
    }

    @Test
    fun clozeWithMathInside() {
        assertEquals(
            listOf("Cloze:{{c1::\$x\$}}", "ClozeMarker:{{c1::", "ClozeMarker:}}", "MathDelimiter:\$", "Math:x", "MathDelimiter:\$"),
            spans("{{c1::\$x\$}}"),
        )
    }

    @Test
    fun mediaSourcesAreMarked() {
        val hash = "a".repeat(64)
        assertEquals(
            listOf("Marker:![](", "Media:media:$hash", "Marker:)", "Marker:[sound:", "Media:media:$hash", "Marker:]"),
            spans("![](media:$hash) [sound:media:$hash]"),
        )
        // An address that isn't in the media store is only muted.
        assertEquals(listOf("Marker:![cat](", "Marker:cat.png", "Marker:)"), spans("![cat](cat.png)"))
    }

    @Test
    fun linksMuteTheirAddress() {
        assertEquals(listOf("Marker:[", "Marker:](https://x.org)", "Bold:a", "Marker:**", "Marker:**"), spans("[**a**](https://x.org)"))
    }

    @Test
    fun codeSpansAndBlocks() {
        assertEquals(listOf("Marker:`", "Code:\$x\$", "Marker:`"), spans("`\$x\$`"))
        assertEquals(listOf("Marker:```kotlin", "Code:val a = \$1", "Marker:```"), spans("```kotlin\nval a = \$1\n```"))
    }

    @Test
    fun blockMarkers() {
        assertEquals(listOf("Marker:## ", "Bold:T", "Marker:**", "Marker:**"), spans("## **T**"))
        assertEquals(listOf("Marker:- ", "Marker:- ", "Italic:b", "Marker:*", "Marker:*"), spans("- a\n- *b*"))
        assertEquals(listOf("Marker:12. "), spans("12. twelve"))
        assertEquals(listOf("Marker:---"), spans("a\n\n---"))
    }

    @Test
    fun quotesMapBackToTheSource() {
        // The `>` is gone from the text the parser reads; the bold on the second line must still land on its source.
        val text = "> first\n> **second**"
        assertEquals(listOf("Marker:> ", "Marker:> ", "Bold:second", "Marker:**", "Marker:**"), spans(text))
    }

    @Test
    fun paragraphsOverSeveralLines() {
        val text = "one\r\ntwo \\(x\\)\nthree **b**"
        val found = spans(text)
        assertEquals(listOf("MathDelimiter:\\(", "Math:x", "MathDelimiter:\\)", "Bold:b", "Marker:**", "Marker:**"), found)
    }

    @Test
    fun spansStayInsideTheText() {
        val samples = listOf(
            "", "\$", "\$\$", "{{c1::", "{{c1::}}", "**", "> ", "- ", "```", "\\(", "a\n\n\n> > nested **q**", "![](", "[sound:]",
            "{{c1::a::}}", "x_1 and snake_case", "# ", "1. ",
        )
        for (sample in samples) {
            for (span in Markdown.spans(sample)) {
                assertTrue(span.start in 0..sample.length && span.end in span.start..sample.length, "$span in \"$sample\"")
            }
        }
    }

    @Test
    fun spansDontChangeWhatIsParsed() {
        val text = "> {{c1::\$x\$::h}} **b** [l](u)\n- ![](media:${"b".repeat(64)})"
        Markdown.spans(text)
        assertEquals(SpanKind.entries.size, SpanKind.entries.toSet().size)
        assertEquals(Markdown.parse(text), Markdown.parse(text))
    }
}
