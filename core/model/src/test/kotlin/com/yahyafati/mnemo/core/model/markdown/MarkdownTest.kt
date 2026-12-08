package com.yahyafati.mnemo.core.model.markdown

import com.yahyafati.mnemo.core.model.markdown.Markdown.Block
import com.yahyafati.mnemo.core.model.markdown.Markdown.Inline
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MarkdownTest {
    private fun text(s: String) = Inline.Text(s)

    @Test
    fun blocks() {
        val blocks = Markdown.parse(
            """
            # Title
            First line
            second line

            - one
            - **two**

            1. a
            2. b

            > quoted

            ```kotlin
            val x = 1 // *not italic*
            ```
            ---
            """.trimIndent(),
        )
        assertEquals(
            listOf(
                Block.Heading(1, listOf(text("Title"))),
                Block.Paragraph(listOf(text("First line\nsecond line"))),
                Block.ListBlock(false, 1, listOf(listOf(text("one")), listOf(Inline.Bold(listOf(text("two")))))),
                Block.ListBlock(true, 1, listOf(listOf(text("a")), listOf(text("b")))),
                Block.Quote(listOf(Block.Paragraph(listOf(text("quoted"))))),
                Block.CodeBlock("kotlin", "val x = 1 // *not italic*"),
                Block.Rule,
            ),
            blocks,
        )
    }

    @Test
    fun emphasis() {
        assertEquals(
            listOf(
                Inline.Bold(listOf(text("bold"))),
                text(" and "),
                Inline.Italic(listOf(text("italic"))),
                text(" and "),
                Inline.Strike(listOf(text("gone"))),
                text(" "),
                Inline.Code("a*b"),
            ),
            Markdown.parseInline("**bold** and *italic* and ~~gone~~ `a*b`"),
        )
    }

    @Test
    fun literalAsterisksAndUnderscores() {
        assertEquals(listOf(text("2 * 3 * 4")), Markdown.parseInline("2 * 3 * 4"))
        assertEquals(listOf(text("snake_case_name")), Markdown.parseInline("snake_case_name"))
        assertEquals(listOf(text("*escaped*")), Markdown.parseInline("\\*escaped\\*"))
        assertEquals(listOf(text("**unclosed")), Markdown.parseInline("**unclosed"))
    }

    @Test
    fun nestedEmphasisInsideBold() {
        assertEquals(
            listOf(Inline.Bold(listOf(text("very "), Inline.Italic(listOf(text("much")))))),
            Markdown.parseInline("**very *much***"),
        )
    }

    @Test
    fun clozeWithMarkdownAnswerAndHint() {
        assertEquals(
            listOf(
                text("The "),
                Inline.Cloze(1, listOf(Inline.Bold(listOf(text("amygdala")))), "structure"),
                text(" and "),
                Inline.Cloze(2, listOf(text("fear")), null),
            ),
            Markdown.parseInline("The {{c1::**amygdala**::structure}} and {{c2::fear}}"),
        )
    }

    @Test
    fun links() {
        assertEquals(
            listOf(Inline.Link(listOf(text("docs")), "https://example.com")),
            Markdown.parseInline("[docs](https://example.com)"),
        )
    }

    @Test
    fun imagesAndSounds() {
        assertEquals(
            listOf(Inline.Image("cell", "media:abc"), text(" "), Inline.Sound("media:def")),
            Markdown.parseInline("![cell](media:abc) [sound:media:def]"),
        )
        // Not a sound tag or a link: plain text.
        assertEquals(listOf(text("[sound:] and [x]")), Markdown.parseInline("[sound:] and [x]"))
    }

    @Test
    fun math() {
        assertEquals(
            listOf(
                text("Energy "),
                Inline.Math("E = mc^2", display = false),
                text(" and "),
                Inline.Math("\\int_0^1 x\\,dx", display = true),
                text(" "),
                Inline.Math("a*b*c", display = true),
            ),
            Markdown.parseInline("Energy \\(E = mc^2\\) and \\[\\int_0^1 x\\,dx\\] \$\$a*b*c\$\$"),
        )
        // A price is text, an escaped parenthesis is not math, an unclosed delimiter is text.
        assertEquals(listOf(text("costs $5 (")), Markdown.parseInline("costs $5 \\("))
        assertEquals(listOf(text("\\(x)")), Markdown.parseInline("\\\\(x)"))
    }

    @Test
    fun dollarMath() {
        fun math(tex: String) = Inline.Math(tex, display = false)
        assertEquals(listOf(math("x")), Markdown.parseInline("\$x\$"))
        assertEquals(listOf(text("so "), math("x^2 + y^2"), text(".")), Markdown.parseInline("so \$x^2 + y^2\$."))
        assertEquals(listOf(math("a"), math("b")), Markdown.parseInline("\$a\$\$b\$"))
        // An escaped character inside never closes the formula; an escaped backslash before the `$` doesn't stop it.
        assertEquals(listOf(math("\\\$5")), Markdown.parseInline("\$\\\$5\$"))
        assertEquals(listOf(math("a\\\\")), Markdown.parseInline("\$a\\\\\$"))
        // `$$` is still display math, tried first.
        assertEquals(listOf(Inline.Math("x", display = true)), Markdown.parseInline("\$\$x\$\$"))
    }

    @Test
    fun pricesStayText() {
        listOf(
            "\$5 and \$10",
            "\$5-\$10",
            "costs \$5.",
            "\$5\n\$10",
            "\$ x \$",
            "a \$ b",
            "\$x \$",
            "ends with \$",
            // An unclosed `$$` is text, and its second `$` doesn't open an inline formula.
            "\$\$x\$",
            "\$\$",
        ).forEach { source ->
            assertEquals(listOf(text(source)), Markdown.parseInline(source), source)
            assertFalse(Markdown.containsMath(source), source)
        }
        // Only the first `$` after the opening one can close it: a price, then a formula.
        assertEquals(
            listOf(text("costs \$5, see "), Inline.Math("x", display = false)),
            Markdown.parseInline("costs \$5, see \$x\$"),
        )
        // `\$` is a literal dollar.
        assertEquals(listOf(text("\$x\$")), Markdown.parseInline("\\\$x\\\$"))
        assertEquals(listOf(text("pay \$5 or \$6")), Markdown.parseInline("pay \\\$5 or \\\$6"))
    }

    @Test
    fun dollarMathInContext() {
        // Code keeps its dollars.
        assertEquals(listOf(Inline.Code("\$x\$")), Markdown.parseInline("`\$x\$`"))
        assertFalse(Markdown.containsMath("`\$x\$` in code"))
        assertEquals(listOf(Block.CodeBlock(null, "echo \$a \$b")), Markdown.parse("```\necho \$a \$b\n```"))
        // Inside a cloze, emphasis and a list.
        assertEquals(
            listOf(Inline.Cloze(1, listOf(Inline.Math("x", display = false)), null)),
            Markdown.parseInline("{{c1::\$x\$}}"),
        )
        assertTrue(Markdown.containsMath("{{c1::\$x\$}}"))
        assertEquals(listOf(Inline.Bold(listOf(Inline.Math("a*b", display = false)))), Markdown.parseInline("**\$a*b\$**"))
        assertTrue(Markdown.containsMath("- one\n- \$y\$"))
        // Plain text keeps the source, as for `\(…\)`.
        assertEquals("area \\pi r^2", Markdown.plainText("area \$\\pi r^2\$"))
    }

    @Test
    fun dollarMathCanBeTurnedOff() {
        // What Mnemo read before 1.2.0, for the audit of old cards: a single `$` is text, `$$` is still math.
        assertEquals(listOf(text("\$x\$")), Markdown.parseInline("\$x\$", dollarMath = false))
        assertEquals(
            listOf(Block.Paragraph(listOf(text("\$a\$ "), Inline.Math("b", display = true)))),
            Markdown.parse("\$a\$ \$\$b\$\$", dollarMath = false),
        )
        assertEquals(
            listOf(Block.ListBlock(false, 1, listOf(listOf(Inline.Cloze(1, listOf(text("\$x\$")), null))))),
            Markdown.parse("- {{c1::\$x\$}}", dollarMath = false),
        )
    }

    @Test
    fun mathInsideCloze() {
        assertEquals(
            listOf(Inline.Cloze(1, listOf(Inline.Math("x^2", display = false)), null)),
            Markdown.parseInline("{{c1::\\(x^2\\)}}"),
        )
        assertTrue(Markdown.containsMath("{{c1::\\(x^2\\)}}"))
        assertFalse(Markdown.containsMath("`\\(x\\)` in code"))
        assertFalse(Markdown.containsMath("plain"))
    }

    @Test
    fun plainText() {
        assertEquals(
            "Title The amygdala and fear one two",
            Markdown.plainText("# Title\nThe {{c1::**amygdala**::structure}} and\n*fear*\n\n- one\n- two ![](media:x)"),
        )
    }
}
