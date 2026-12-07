package com.yahyafati.mnemo.feature.create.spike

import com.mohamedrejeb.richeditor.model.RichTextState
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Spike E5 (editing roadmap, ADR 0016): does Compose Rich Editor give back the card text it was given?
 *
 * The bar is identity on the first pass, `toMarkdown(setMarkdown(x)) == x` byte for byte: opening a card and saving it
 * unchanged must not rewrite it (a rewrite is a `sync_changes` row on every device). The test writes a report of every
 * case (input, output, what the editor shows) to `build/e5/round-trip.md` and fails if any case changed.
 */
class RichEditorRoundTripTest {
    private val sha = "3f".repeat(32)

    private val cases: List<Pair<String, String>> = buildList {
        // Plain Markdown, the ADR 0002 subset.
        add("plain sentence" to "The mitochondria is the powerhouse of the cell.")
        add("bold" to "What do **mitochondria** make?")
        add("italic with *" to "*ATP*, via oxidative phosphorylation")
        add("italic with _" to "_ATP_, via oxidative phosphorylation")
        add("bold with __" to "__ATP__ is made")
        add("code span" to "Call `fold` on the list")
        add("code span with \$" to "In the shell, `echo \$HOME` prints it")
        add("entities" to "2 < 3 & done > 1")
        add("two paragraphs" to "First paragraph.\n\nSecond paragraph.")
        add("soft line break" to "Line one\nline two")
        add("hard line break" to "Line one  \nline two")
        add("trailing newline" to "Text\n")
        add("bullets with -" to "- one\n- two\n- three")
        add("bullets with *" to "* one\n* two")
        add("ordered list" to "1. Prophase\n2. Metaphase")
        add("nested list" to "- one\n  - inner\n- two")
        add("heading" to "# Title\n\nBody")
        add("quote" to "> A quote")
        add("fenced code" to "```\nval x = 1\n```")
        add("link" to "[Mnemo](https://example.com)")
        add("escaped star" to "2 \\* 3 = 6")
        // Clozes.
        add("cloze" to "{{c1::Mitochondria}} make ATP.")
        add("cloze with hint" to "{{c1::Mitochondria}} make {{c2::ATP::energy molecule}}.")
        add("cloze with bold inside" to "{{c1::**ATP** and \\(x\\)}} are made")
        add("nested cloze" to "{{c1::outer {{c2::inner}} text}}")
        // Math.
        add("inline \\(…\\)" to "Energy: \\(E = mc^2\\)")
        add("display \\[…\\]" to "\\[\\int_a^b f(x)\\,dx\\]")
        add("display \$\$…\$\$" to "\$\$\\sum_{i=1}^{n} i\$\$")
        add("inline \$…\$" to "Energy: \$E = mc^2\$")
        add("escaped dollar" to "It costs \\$5")
        add("prices" to "\$5 and \$10")
        add("subscript underscores" to "\\(a_1 + a_2\\)")
        add("math with stars" to "\\(a * b * c\\)")
        // Media.
        add("image" to "![](media:$sha)")
        add("image after text" to "A cell:\n![](media:$sha)")
        add("sound" to "konnichiwa [sound:media:$sha]")
        // MathSamples (E0), as card text.
        for (s in SAMPLES) add("sample ${s.first}" to s.second)
        // The Anki fixtures as Mnemo stores them after import (`:core:anki`'s AnkiHtml, dumped once).
        val anki = File(javaClass.getResource("/e5/anki")!!.toURI()).listFiles()!!.sortedBy { it.name.substringAfter('-').substringBefore('.').toInt() }
        for (f in anki) add("anki ${f.nameWithoutExtension}" to f.readText())
    }

    @Test
    fun roundTrip() {
        val rows = cases.map { (name, input) ->
            val state = RichTextState().setMarkdown(input)
            Row(name, input, state.toMarkdown(), state.annotatedString.text)
        }
        val failed = rows.filter { it.input != it.output }
        val report = buildString {
            appendLine("# Compose Rich Editor 1.2.1: Markdown round trip")
            appendLine()
            appendLine("${rows.size - failed.size} of ${rows.size} cases are unchanged.")
            appendLine()
            appendLine("| Case | Same | Input | Output | Shown in the editor |")
            appendLine("|---|---|---|---|---|")
            for (r in rows) appendLine("| ${r.name.cell()} | ${if (r.input == r.output) "yes" else "**no**"} | ${r.input.cell()} | ${r.output.cell()} | ${r.shown.cell()} |")
        }
        File("build/e5").apply { mkdirs() }.resolve("round-trip.md").writeText(report)
        println(report)
        assertTrue(failed.isEmpty(), "${failed.size} of ${rows.size} cases changed: ${failed.map { it.name }}")
    }

    private class Row(val name: String, val input: String, val output: String, val shown: String)

    private fun String.cell() = "`" + replace("\n", "⏎").replace("|", "\\|").replace("`", "ˋ") + "`"

    private companion object {
        /** `MathSamples` (`:core:ui` `commonTest`, not visible here), copied: id to card text. */
        val SAMPLES: List<Pair<String, String>> = listOf(
            "fraction_line_end" to "\\frac{a}{b}",
            "integral" to "\\int_a^b f(x)\\,dx",
            "pmatrix" to "\\begin{pmatrix} a & b \\\\ c & d \\\\ e & f \\end{pmatrix}",
            "underbrace" to "\\underbrace{1 + 2 + \\cdots + n}_{n \\text{ terms}}",
            "descender" to "g_y",
        ).map { (id, tex) ->
            if (id == "pmatrix") {
                id to "Here it is on a line of its own:\n\n\\[$tex\\]\n\nThe text goes on below it."
            } else {
                id to "Here it is in a sentence: \\($tex\\), and the text goes on.\n\nAt the end of the card: \\($tex\\)"
            }
        }
    }
}
