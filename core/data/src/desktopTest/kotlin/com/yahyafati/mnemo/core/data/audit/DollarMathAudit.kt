package com.yahyafati.mnemo.core.data.audit

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.yahyafati.mnemo.core.data.backup.BackupManager
import com.yahyafati.mnemo.core.database.MnemoDatabase
import com.yahyafati.mnemo.core.model.markdown.Markdown
import kotlinx.serialization.json.Json
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream

/**
 * Not a test: the `$` audit of a real collection (editing roadmap E4, ADR 0016). Lists the notes whose rendering
 * changes now that `$…$` is math, so the owner can decide whether old cards need a migration. Skipped unless
 * `MNEMO_DOLLAR_AUDIT` names one of:
 *
 * - a desktop data folder (the one holding `mnemo.db`, e.g. `~/Library/Application Support/Mnemo`),
 * - a database file (`mnemo.db`; its `-wal` beside it is read too),
 * - a backup (`.zip`, from Settings › Backup on any device, which is how a phone's collection is audited).
 *
 * The collection is never opened in place: its files are copied to a temporary folder and read there with plain
 * SQL, not through Room, whose start-up would write to it. The report goes to the console and to
 * `MNEMO_DOLLAR_AUDIT_REPORT` (default `build/reports/dollar-audit.txt`). The variables are not Gradle inputs, so run
 * it with `--rerun`:
 *
 * ```
 * MNEMO_DOLLAR_AUDIT=~/Library/Application\ Support/Mnemo ./gradlew :core:data:desktopTest --tests "*DollarMathAudit*" --rerun
 * ```
 */
class DollarMathAudit {
    @Test
    fun audit() {
        val source = System.getenv("MNEMO_DOLLAR_AUDIT")?.takeIf { it.isNotBlank() }
        assumeTrue("MNEMO_DOLLAR_AUDIT is not set", source != null)
        val report = File(System.getenv("MNEMO_DOLLAR_AUDIT_REPORT")?.takeIf { it.isNotBlank() } ?: "build/reports/dollar-audit.txt")

        val work = Files.createTempDirectory("dollar-audit").toFile()
        try {
            val database = copyDatabase(File(source!!.replaceFirst("~", System.getProperty("user.home"))), work)
            val notes = BundledSQLiteDriver().open(database.path).use { readNotes(it) }
            val changes = notes.flatMap { note -> note.texts.filter(::changesMeaning).map { note to it } }
            val text = buildString {
                appendLine("Dollar math audit of $source")
                appendLine("${notes.size} notes, ${notes.count { n -> n.texts.any { '$' in it } }} with a dollar sign, ${changes.map { it.first }.distinct().size} whose rendering changes.")
                for ((note, field) in changes) {
                    appendLine()
                    appendLine("${note.id} (${note.source})")
                    appendLine("  " + field.replace("\n", "\n  "))
                    val math = Markdown.inlines(Markdown.parse(field)).filterIsInstance<Markdown.Inline.Math>().map { it.tex }
                    val before = Markdown.inlines(Markdown.parse(field, dollarMath = false)).filterIsInstance<Markdown.Inline.Math>().map { it.tex }
                    appendLine("  now math: " + (math - before.toSet()).joinToString(" | "))
                }
            }
            println(text)
            report.parentFile?.mkdirs()
            report.writeText(text)
        } finally {
            work.deleteRecursively()
        }
    }

    private class Note(val id: String, val source: String, val texts: List<String>)

    private fun changesMeaning(text: String) = '$' in text && Markdown.parse(text) != Markdown.parse(text, dollarMath = false)

    private fun readNotes(connection: SQLiteConnection): List<Note> =
        connection.prepare("SELECT id, source, fields, hint FROM notes WHERE deletedAt IS NULL ORDER BY createdAt").use { statement ->
            buildList {
                while (statement.step()) {
                    val fields = Json.decodeFromString<List<String>>(statement.getText(2))
                    val hint = if (statement.isNull(3)) null else statement.getText(3)
                    add(Note(statement.getText(0), statement.getText(1), fields + listOfNotNull(hint)))
                }
            }
        }

    /** A copy of the database (and its write-ahead log) that [source] names, in [work]. */
    private fun copyDatabase(source: File, work: File): File {
        val target = File(work, MnemoDatabase.NAME)
        when {
            source.isDirectory -> copyWithLog(File(source, MnemoDatabase.NAME), target)
            source.extension.equals("zip", ignoreCase = true) -> ZipInputStream(source.inputStream().buffered()).use { zip ->
                val prefix = BackupManager.DATABASE + "/"
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory || !entry.name.startsWith(prefix)) continue
                    val name = entry.name.removePrefix(prefix)
                    if (name.contains('/') || !name.startsWith(MnemoDatabase.NAME)) continue
                    File(work, name).outputStream().use { zip.copyTo(it) }
                }
            }
            else -> copyWithLog(source, target)
        }
        check(target.isFile) { "No ${MnemoDatabase.NAME} in $source" }
        return target
    }

    private fun copyWithLog(database: File, target: File) {
        check(database.isFile) { "No database at $database" }
        database.copyTo(target)
        for (suffix in listOf("-wal", "-shm")) {
            val file = File(database.path + suffix)
            if (file.isFile) file.copyTo(File(target.path + suffix))
        }
    }
}
