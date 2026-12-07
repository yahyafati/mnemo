package com.yahyafati.mnemo.core.ui.editor

import com.yahyafati.mnemo.core.model.markdown.Markdown
import org.junit.Test
import kotlin.test.assertEquals

/** What the card field shows for its text (editing roadmap E6). */
class HighlightPlanTest {
    private val hash = "0123456789abcdef".repeat(4)

    @Test
    fun mediaHashesAreShortenedForDisplayOnly() {
        val text = "Look ![](media:$hash) here"
        val plan = HighlightPlan.of(text)
        val replacement = plan.replacements.single()
        assertEquals("media:01234567", text.substring(replacement.start - HighlightPlan.MEDIA_KEPT, replacement.start))
        assertEquals("…", replacement.text)
        // Offsets before the hash are unchanged; after it, they move back by what was hidden.
        val hidden = 64 - 8 - 1
        assertEquals(5, plan.shown(5))
        assertEquals(text.length - hidden, plan.shown(text.length))
        // The media span ends right after the `…`.
        val media = plan.spans.single { it.kind == Markdown.SpanKind.Media }
        assertEquals(replacement.start + 1, plan.shown(media.end))
        // An offset inside the hidden part goes to the end of the `…`.
        assertEquals(replacement.start + 1, plan.shown(replacement.start + 10))
    }

    @Test
    fun twoMediaReferences() {
        val text = "![](media:$hash)\n[sound:media:$hash]"
        val plan = HighlightPlan.of(text)
        assertEquals(2, plan.replacements.size)
        assertEquals(text.length - 2 * 55, plan.shown(text.length))
    }

    @Test
    fun aShortOrForeignSourceIsNotShortened() {
        assertEquals(emptyList(), HighlightPlan.of("![](media:abc) ![](cat.png)").replacements)
    }
}
