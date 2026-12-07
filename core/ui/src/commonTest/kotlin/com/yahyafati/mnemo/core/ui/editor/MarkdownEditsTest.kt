package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.ui.text.TextRange
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the card editor's toolbar, keys and Enter do to the text (editing roadmap E6). */
class MarkdownEditsTest {
    /**
     * Runs [action] on [marked], where `[` and `]` are the selection (or `|` the cursor), and gives the result marked
     * the same way.
     */
    private fun run(marked: String, action: (CharSequence, TextRange) -> TextEdit?): String {
        val (text, selection) = unmark(marked)
        val edit = action(text, selection) ?: return marked
        return mark(edit.applyTo(text), edit.selection)
    }

    private fun unmark(marked: String): Pair<String, TextRange> {
        val cursor = marked.indexOf('|')
        if (cursor >= 0) return marked.removeRange(cursor, cursor + 1) to TextRange(cursor)
        val start = marked.indexOf('[')
        val end = marked.indexOf(']') - 1
        return marked.removeRange(start, start + 1).removeRange(end, end + 1) to TextRange(start, end)
    }

    private fun mark(text: String, selection: TextRange): String =
        if (selection.collapsed) {
            text.substring(0, selection.start) + "|" + text.substring(selection.start)
        } else {
            text.substring(0, selection.min) + "[" + text.substring(selection.min, selection.max) + "]" + text.substring(selection.max)
        }

    @Test
    fun boldWrapsTheSelectionAndUnwrapsItAgain() {
        assertEquals("a **[word]** b", run("a [word] b", MarkdownEdits::bold))
        assertEquals("a [word] b", run("a **[word]** b", MarkdownEdits::bold))
        // The delimiters may be in the selection too.
        assertEquals("a [word] b", run("a [**word**] b", MarkdownEdits::bold))
    }

    @Test
    fun wrappingLeavesSpacesOutside() {
        // A double click often takes the space after a word; `**word **` would not be bold.
        assertEquals("a **[word]** b", run("a [word ]b", MarkdownEdits::bold))
    }

    @Test
    fun withNothingSelectedTheCursorGoesBetweenTheDelimiters() {
        assertEquals("a *|*", run("a |", MarkdownEdits::italic))
        assertEquals("\\(|\\)", run("|", MarkdownEdits::inlineMath))
        assertEquals("\\[|\\]", run("|", MarkdownEdits::displayMath))
        assertEquals("`|`", run("|", MarkdownEdits::code))
        // Pressing it again takes them away.
        assertEquals("a |", run("a *|*", MarkdownEdits::italic))
    }

    @Test
    fun italicDoesNotUnwrapBold() {
        assertEquals("***[b]***", run("**[b]**", MarkdownEdits::italic))
    }

    @Test
    fun mathWrapsTheSelection() {
        assertEquals("so \\([x^2]\\)", run("so [x^2]", MarkdownEdits::inlineMath))
        assertEquals("[x^2]", run("\\([x^2]\\)", MarkdownEdits::inlineMath))
    }

    @Test
    fun clozeTakesTheNextNumber() {
        assertEquals("{{c1::a}} {{c2::b}}|", run("{{c1::a}} [b]", MarkdownEdits::cloze))
        assertEquals("x {{c1::|}}", run("x |", MarkdownEdits::cloze))
    }

    @Test
    fun linkPutsTheCursorWhereTheAddressGoes() {
        assertEquals("[Mnemo](|)", run("[Mnemo]", MarkdownEdits::link))
        assertEquals("[|](https://x.org)", run("[https://x.org]", MarkdownEdits::link))
        assertEquals("see [|]()", run("see |", MarkdownEdits::link))
    }

    @Test
    fun listsToggleOnEachLineOfTheSelection() {
        assertEquals("[- a\n- b]", run("[a\nb]", MarkdownEdits::bulletList))
        assertEquals("[a\nb]", run("[- a\n- b]", MarkdownEdits::bulletList))
        assertEquals("[1. a\n2. b]", run("[a\nb]", MarkdownEdits::numberedList))
        // A bulleted list becomes a numbered one, not a mix.
        assertEquals("[1. a\n2. b]", run("[- a\n- b]", MarkdownEdits::numberedList))
        // With only a cursor, its line, and the cursor stays by its letter.
        assertEquals("x\n- ab|c", run("x\nab|c", MarkdownEdits::bulletList))
        assertEquals("- |", run("|", MarkdownEdits::bulletList))
        assertEquals("|", run("- |", MarkdownEdits::bulletList))
        // A blank line in a selection stays blank.
        assertEquals("[- a\n\n- b]", run("[a\n\nb]", MarkdownEdits::bulletList))
    }

    @Test
    fun imagesAndSoundsGoOnALineOfTheirOwn() {
        val add = { text: CharSequence, selection: TextRange -> MarkdownEdits.insertOnOwnLine(text, selection, "![](media:x)") }
        assertEquals("a\n![](media:x)\n|b", run("a|b", add))
        assertEquals("![](media:x)|", run("|", add))
        assertEquals("a\n![](media:x)|\nb", run("a\n|\nb", add))
    }

    @Test
    fun enterContinuesAList() {
        assertEquals(TextEdit(4, 4, "- ", TextRange(6)), MarkdownEdits.continueList("- a\n", 3))
        assertEquals(TextEdit(9, 9, "  3) ", TextRange(14)), MarkdownEdits.continueList("x\n  2) b\n", 8))
        assertEquals("- a\n- |b", run("- a\n|b") { text, _ -> MarkdownEdits.continueList(text, 3) })
        // Enter on an empty item ends the list: its bullet goes.
        assertEquals("- a\n|", run("- a\n- \n|") { text, _ -> MarkdownEdits.continueList(text, 6) })
        // Not a list item, not a line break.
        assertNull(MarkdownEdits.continueList("a\n", 1))
        assertNull(MarkdownEdits.continueList("**b**\n", 5))
        assertNull(MarkdownEdits.continueList("- a", 2))
    }

    @Test
    fun texAndCodeAreFoundAtTheCursor() {
        val inTex = { marked: String -> unmark(marked).let { (text, selection) -> MarkdownEdits.isTexOrCode(text, selection.start) } }
        assertTrue(inTex("End. \\|"))
        assertTrue(inTex("\\(x + |y\\)"))
        assertTrue(inTex("\\(|"), "a formula being typed")
        assertTrue(inTex("\$\$\\int |"))
        assertTrue(inTex("`co|de`"))
        assertFalse(inTex("Done. |"))
        assertFalse(inTex("\\(x\\) and |"))
        assertFalse(inTex("|"))
    }
}
