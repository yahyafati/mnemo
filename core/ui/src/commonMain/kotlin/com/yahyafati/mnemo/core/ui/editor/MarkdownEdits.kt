package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.text.TextRange
import com.yahyafati.mnemo.core.model.Cloze
import com.yahyafati.mnemo.core.model.markdown.Markdown

/**
 * One change to a card field: replace [start] until [end] with [text], then select [selection] (in the new text).
 * Every toolbar action is one such change, so it is one step of undo.
 */
data class TextEdit(val start: Int, val end: Int, val text: String, val selection: TextRange) {
    /** [source] after this edit, for tests. */
    fun applyTo(source: String): String = source.substring(0, start) + text + source.substring(end)
}

/** Applies [change] as one undoable change. */
fun TextFieldState.applyEdit(change: TextEdit) = edit { applyEdit(change) }

fun TextFieldBuffer.applyEdit(change: TextEdit) {
    replace(change.start, change.end, change.text)
    selection = change.selection
}

/** Runs [action] on this field's text and selection and applies what it returns. */
fun TextFieldState.applyEdit(action: (CharSequence, TextRange) -> TextEdit?) {
    action(text, selection)?.let { applyEdit(it) }
}

/**
 * What the editor's toolbar and keys do to the card text (editing roadmap E6). Each function takes the text and the
 * selection and returns the [TextEdit] to make; the text stays the Markdown subset of ADR 0002.
 */
object MarkdownEdits {
    fun bold(text: CharSequence, selection: TextRange) = toggleWrap(text, selection, "**", "**")

    fun italic(text: CharSequence, selection: TextRange) = toggleWrap(text, selection, "*", "*")

    fun code(text: CharSequence, selection: TextRange) = toggleWrap(text, selection, "`", "`")

    /** `\(…\)`, the delimiters the AI prompts ask for; `$…$` also works but needs no space inside its ends. */
    fun inlineMath(text: CharSequence, selection: TextRange) = toggleWrap(text, selection, "\\(", "\\)")

    fun displayMath(text: CharSequence, selection: TextRange) = toggleWrap(text, selection, "\\[", "\\]")

    /**
     * Wraps the selection in `{{cN::…}}` with the next free number. With no selection, inserts an empty deletion and
     * puts the cursor inside it; otherwise the cursor goes after it.
     */
    fun cloze(text: CharSequence, selection: TextRange): TextEdit {
        val start = selection.min
        val end = selection.max
        val prefix = "{{c${Cloze.nextOrdinal(text.toString())}::"
        val selected = text.substring(start, end)
        val wrapped = "$prefix$selected}}"
        val cursor = if (selected.isEmpty()) start + prefix.length else start + wrapped.length
        return TextEdit(start, end, wrapped, TextRange(cursor))
    }

    /**
     * `[selection](address)`: the cursor goes where the address is typed. A selection that is itself an address
     * becomes the address, and the cursor goes to the link's text.
     */
    fun link(text: CharSequence, selection: TextRange): TextEdit {
        val start = selection.min
        val selected = text.substring(start, selection.max)
        return if (ADDRESS.matches(selected)) {
            TextEdit(start, selection.max, "[]($selected)", TextRange(start + 1))
        } else if (selected.isEmpty()) {
            TextEdit(start, start, "[]()", TextRange(start + 1))
        } else {
            TextEdit(start, selection.max, "[$selected]()", TextRange(start + selected.length + 3))
        }
    }

    /** Makes the lines of the selection a bulleted list, or plain lines again if they all are one. */
    fun bulletList(text: CharSequence, selection: TextRange) = toggleList(text, selection, ordered = false)

    /** Makes the lines of the selection a numbered list, or plain lines again if they all are one. */
    fun numberedList(text: CharSequence, selection: TextRange) = toggleList(text, selection, ordered = true)

    /**
     * Puts [markup] at the cursor, replacing a selection, on a line of its own (images and sounds), and the cursor
     * after it.
     */
    fun insertOnOwnLine(text: CharSequence, selection: TextRange, markup: String): TextEdit {
        val start = selection.min.coerceIn(0, text.length)
        val end = selection.max.coerceIn(0, text.length)
        val prefix = if (start == 0 || text[start - 1] == '\n') "" else "\n"
        val suffix = if (end == text.length || text[end] == '\n') "" else "\n"
        val inserted = prefix + markup + suffix
        return TextEdit(start, end, inserted, TextRange(start + inserted.length))
    }

    /**
     * After a line break was typed at [breakAt] (it is already in [text]): continues the list item it ended with the
     * next bullet or number, or, when that item was empty, removes its bullet, which ends the list. Null when the line
     * isn't a list item.
     */
    fun continueList(text: CharSequence, breakAt: Int): TextEdit? {
        if (breakAt !in text.indices || text[breakAt] != '\n') return null
        val lineStart = lineStart(text, breakAt)
        val match = LIST_ITEM.matchEntire(text.subSequence(lineStart, breakAt)) ?: return null
        val (indent, marker, space, content) = match.destructured
        if (content.isBlank()) {
            // Enter on an empty item: the item goes, the line stays, and the list has ended.
            return TextEdit(lineStart, breakAt + 1, "", TextRange(lineStart))
        }
        val next = marker.dropLast(1).toIntOrNull()?.let { "${it + 1}${marker.last()}" }
            ?: marker
        val inserted = indent + next + space
        return TextEdit(breakAt + 1, breakAt + 1, inserted, TextRange(breakAt + 1 + inserted.length))
    }

    /**
     * Whether the cursor at [cursor] is where TeX or code is typed: right after a `\`, inside a formula ([formulaAt],
     * which also counts one still being typed) or inside a code span. The field turns sentence capitalisation off
     * there, or a phone keyboard writes `\Frac`.
     */
    fun isTexOrCode(text: CharSequence, cursor: Int): Boolean {
        if (cursor <= 0 || cursor > text.length) return false
        if (text[cursor - 1] == '\\') return true
        if (formulaAt(text, cursor) != null) return true
        return Markdown.spans(text.toString()).any { it.kind == Markdown.SpanKind.Code && cursor in it.start..it.end }
    }

    /**
     * The formula the cursor at [cursor] is in, or null (editing roadmap E7: the live preview and the symbol row follow
     * it). That is a formula's TeX, from just after its opening delimiter to just before its closing one, as the
     * renderer reads it ([Markdown.spans]: `$…$` by Pandoc's rule, nothing inside code); or, while one is being typed,
     * a `\(`, `\[` or `$$` not closed yet in its paragraph, up to the cursor. An empty `\(\)`, which the Formula button
     * inserts, is the second kind (the parser takes no empty formula). A lone `$` with no closing one is never a
     * formula: it is far more often a price.
     */
    fun formulaAt(text: CharSequence, cursor: Int): Formula? {
        if (cursor <= 0 || cursor > text.length) return null
        val source = text.toString()
        val spans = Markdown.spans(source)
        val math = spans.firstOrNull { it.kind == Markdown.SpanKind.Math && cursor in it.start..it.end }
        if (math != null) {
            val opener = spans.lastOrNull { it.kind == Markdown.SpanKind.MathDelimiter && it.end == math.start }
            val display = opener != null && source.substring(opener.start, opener.end) in DISPLAY_OPENERS
            return Formula(source.substring(math.start, math.end), display, math.start, math.end)
        }
        if (spans.any { it.kind == Markdown.SpanKind.Code && cursor in it.start..it.end }) return null
        // An opening delimiter not closed yet in this paragraph: the formula is being typed.
        val paragraph = source.lastIndexOf("\n\n", cursor - 1).let { if (it < 0) 0 else it + 2 }
        val before = source.substring(paragraph, cursor)
        // A delimiter written inside code (`` `\(` ``) opens nothing.
        fun positions(delimiter: String) = Regex.fromLiteral(delimiter).findAll(before).map { it.range.first }
            .filter { at -> spans.none { it.kind == Markdown.SpanKind.Code && paragraph + at >= it.start && paragraph + at < it.end } }
            .toList()
        val open = OPEN_CLOSE.mapNotNull { (open, close) ->
            positions(open).lastOrNull()?.takeIf { before.indexOf(close, it + open.length) < 0 }?.let { it to open }
        }.toMutableList()
        val dollars = positions("$$")
        if (dollars.size % 2 == 1) open += dollars.last() to "$$"
        val (at, opener) = open.maxByOrNull { it.first } ?: return null
        val start = paragraph + at + opener.length
        return Formula(source.substring(start, cursor), opener in DISPLAY_OPENERS, start, cursor)
    }

    /**
     * Puts the TeX [snippet] of the symbol row (editing roadmap E7) at the cursor. A selection goes into the snippet's
     * first `{}` (`\sqrt{x}`), or is replaced by a snippet without one. The cursor goes into the first empty `{}` left,
     * else after the snippet. A snippet that ends in a command's name (`\alpha`) gets a space after it, so the letter
     * typed next doesn't become part of the name.
     */
    fun insertTex(text: CharSequence, selection: TextRange, snippet: String): TextEdit {
        val start = selection.min
        val selected = text.substring(start, selection.max)
        val braces = snippet.indexOf("{}")
        var inserted = if (braces >= 0 && selected.isNotEmpty()) {
            snippet.substring(0, braces + 1) + selected + snippet.substring(braces + 1)
        } else {
            snippet
        }
        if (COMMAND_AT_END.containsMatchIn(inserted)) inserted += " "
        val empty = inserted.indexOf("{}")
        val cursor = if (empty >= 0) start + empty + 1 else start + inserted.length
        return TextEdit(start, selection.max, inserted, TextRange(cursor))
    }

    /**
     * Wraps the selection in [open] and [close] (the cursor goes between them when nothing is selected), or unwraps it
     * when it is already wrapped, so pressing Bold twice gives the text back. Spaces at the ends of the selection stay
     * outside: Markdown's emphasis must touch its text.
     */
    fun toggleWrap(text: CharSequence, selection: TextRange, open: String, close: String): TextEdit {
        var start = selection.min
        var end = selection.max
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        val selected = text.substring(start, end)
        // Already wrapped, with the delimiters outside the selection, …
        if (text.hasAt(open, start - open.length) && text.hasAt(close, end) && !isPartOfLonger(text, start - open.length, end, open, close)) {
            return TextEdit(start - open.length, end + close.length, selected, TextRange(start - open.length, end - open.length))
        }
        // … or inside it.
        if (selected.length >= open.length + close.length && selected.startsWith(open) && selected.endsWith(close) &&
            !isPartOfLonger(text, start, end - close.length, open, close)
        ) {
            val inner = selected.substring(open.length, selected.length - close.length)
            return TextEdit(start, end, inner, TextRange(start, start + inner.length))
        }
        val wrapped = open + selected + close
        val newSelection = if (selected.isEmpty()) TextRange(start + open.length) else TextRange(start + open.length, start + open.length + selected.length)
        return TextEdit(start, end, wrapped, newSelection)
    }

    /** Whether the delimiters at [openAt] and [closeAt] are half of a longer run (`*` of `**`), so not this wrap. */
    private fun isPartOfLonger(text: CharSequence, openAt: Int, closeAt: Int, open: String, close: String): Boolean {
        if (open.length != 1 || close.length != 1) return false
        val doubledBefore = openAt > 0 && text[openAt - 1] == open[0]
        val doubledAfter = closeAt + 1 < text.length && text[closeAt + 1] == close[0]
        return doubledBefore && doubledAfter
    }

    private fun toggleList(text: CharSequence, selection: TextRange, ordered: Boolean): TextEdit {
        val start = lineStart(text, selection.min)
        // A selection that ends at the start of a line doesn't take that line in.
        val lastChar = if (selection.max > selection.min && text.getOrNull(selection.max - 1) == '\n') selection.max - 1 else selection.max
        val end = text.indexOf('\n', lastChar).let { if (it < 0) text.length else it }
        val lines = text.substring(start, end).split('\n')
        val pattern = if (ordered) ORDERED else BULLET
        val filled = lines.filter { it.isNotBlank() }
        val removing = filled.isNotEmpty() && filled.all { pattern.containsMatchIn(it) }
        var number = 0
        // Each line without its bullet or number, and the one it gets.
        val bares = lines.map { line -> line.replaceFirst(BULLET, "").let { if (it == line) line.replaceFirst(ORDERED, "") else it } }
        val prefixes = lines.mapIndexed { index, line ->
            when {
                removing -> ""
                line.isBlank() && lines.size > 1 -> ""
                ordered -> "${++number}. "
                else -> "- "
            }
        }
        val changed = lines.indices.map { if (prefixes[it].isEmpty() && !removing) lines[it] else prefixes[it] + bares[it] }
        val replacement = changed.joinToString("\n")
        val newSelection = if (selection.collapsed && lines.size == 1) {
            // The cursor stays by the same character, and never lands in the bullet.
            val cursor = selection.start + changed[0].length - lines[0].length
            TextRange(cursor.coerceIn(start + prefixes[0].length, start + changed[0].length))
        } else {
            TextRange(start, start + replacement.length)
        }
        return TextEdit(start, end, replacement, newSelection)
    }

    private fun lineStart(text: CharSequence, index: Int): Int {
        var i = index.coerceAtMost(text.length)
        while (i > 0 && text[i - 1] != '\n') i--
        return i
    }

    private fun CharSequence.hasAt(prefix: String, at: Int): Boolean =
        at >= 0 && at + prefix.length <= length && regionMatches(at, prefix, 0, prefix.length)

    private val ADDRESS = Regex("""https?://\S+""")
    private val BULLET = Regex("""^\s*[-*+]\s+""")
    private val ORDERED = Regex("""^\s*\d{1,9}[.)]\s+""")
    private val LIST_ITEM = Regex("""(\s*)([-*+]|\d{1,9}[.)])(\s+)(.*)""")
    private val DOUBLE_DOLLAR = Regex("""\$\$""")
    private val OPEN_CLOSE = listOf("\\(" to "\\)", "\\[" to "\\]")
    private val DISPLAY_OPENERS = setOf("\\[", "$$")
    private val COMMAND_AT_END = Regex("""\\[A-Za-z]+$""")
}

/** A formula in a card field ([MarkdownEdits.formulaAt]): its [tex] is the field's text from [start] until [end]. */
data class Formula(val tex: String, val display: Boolean, val start: Int, val end: Int)
