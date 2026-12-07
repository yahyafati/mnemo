package com.yahyafati.mnemo.core.anki

import com.yahyafati.mnemo.core.model.markdown.Markdown
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals

/**
 * The `$` audit of editing roadmap E4 (ADR 0016) over the packages real Anki wrote: does reading `$…$` as math
 * change any of their fields? The owner's own collection is audited by `DollarMathAudit` (`:core:data`).
 */
class DollarMathAuditTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val fixtures = listOf(Fixtures.MODERN, Fixtures.LEGACY, Fixtures.COLLECTION, Fixtures.NO_SCHEDULING)

    /** Every field of every note in [name], as Anki stored it. */
    private fun fields(name: String): List<String> = Fixtures.open(name, tmp).use { pkg -> pkg.notes().flatten().flatMap { it.fields }.toList() }

    @Test
    fun noFixtureFieldChangesMeaning() {
        for (name in fixtures) {
            val fields = fields(name)
            check(fields.isNotEmpty()) { name }
            // Anki shows a `$` as a dollar except inside its LaTeX tags, which become `\(…\)` on import.
            val dollars = fields.map { LATEX_TAGS.replace(it, "") }.filter { '$' in it }
            assertEquals(emptyList(), dollars, "$name: fields with a dollar sign")

            // As 1.1.0 imported them (the same text, since none has a `$`), read with and without `$…$`.
            val changed = fields.map { AnkiHtml.toMarkdown(it) }.filter { Markdown.parse(it) != Markdown.parse(it, dollarMath = false) }
            assertEquals(emptyList(), changed, "$name: fields whose rendering changes")
        }
    }

    private companion object {
        val LATEX_TAGS = Regex("""\[\$\$].*?\[/\$\$]|\[\$].*?\[/\$]|\[latex].*?\[/latex]""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    }
}
