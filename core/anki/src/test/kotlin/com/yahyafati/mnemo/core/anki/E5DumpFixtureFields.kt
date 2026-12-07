package com.yahyafati.mnemo.core.anki

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Spike E5 only: writes every Anki fixture field as Mnemo stores it after import, one file per field. */
class E5DumpFixtureFields {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun dump() {
        val out = File(System.getenv("E5_DUMP_DIR") ?: return).apply { mkdirs() }
        for (name in listOf(Fixtures.MODERN, Fixtures.LEGACY, Fixtures.COLLECTION, Fixtures.NO_SCHEDULING)) {
            val fields = Fixtures.open(name, tmp).use { pkg -> pkg.notes().flatten().flatMap { it.fields }.toList() }
            fields.forEachIndexed { i, html ->
                val md = AnkiHtml.toMarkdown(html) { file -> "media:" + "%064x".format(file.hashCode().toLong() and 0xffffffffL) }
                File(out, "${name.substringBefore('.')}-$i.md").writeText(md)
            }
        }
    }
}
