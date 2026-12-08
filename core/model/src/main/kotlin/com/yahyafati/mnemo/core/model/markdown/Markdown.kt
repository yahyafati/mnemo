package com.yahyafati.mnemo.core.model.markdown

/**
 * The Markdown subset cards use (ADR 0002): headings, paragraphs, fenced code, quotes, lists and
 * rules; inline bold, italic, strikethrough, code, links, images, math, Anki sound tags and cloze
 * deletions.
 *
 * Unlike CommonMark, a single newline inside a paragraph is kept as a line break: card text is
 * short and people press Enter meaning it.
 *
 * Math uses the MathJax delimiters Anki uses, so imported cards keep working: `\(inline\)`,
 * `\[display\]`, and also `$$display$$` and `$inline$` (ADR 0016), which most people and AI models
 * write. `$…$` follows Pandoc's rule so that prices stay text: the opening `$` is followed by a
 * non-space, and the first `$` after it closes the formula only if it follows a non-space and isn't
 * followed by a digit; otherwise the opening `$` is literal text ("$5 and $10", "$5-$10"). `\$` is
 * always a literal dollar.
 *
 * Pure Kotlin, so it is unit-tested on the JVM, shared by the card renderer (`:core:ui`) and the
 * Anki exporter (`:core:anki`), and parsed once per card, off the hot path.
 */
object Markdown {
    sealed interface Block {
        data class Heading(val level: Int, val content: List<Inline>) : Block

        data class Paragraph(val content: List<Inline>) : Block

        data class CodeBlock(val language: String?, val code: String) : Block

        data class Quote(val blocks: List<Block>) : Block

        data class ListBlock(val ordered: Boolean, val start: Int, val items: List<List<Inline>>) : Block

        data object Rule : Block
    }

    sealed interface Inline {
        data class Text(val text: String) : Inline

        data class Bold(val children: List<Inline>) : Inline

        data class Italic(val children: List<Inline>) : Inline

        data class Strike(val children: List<Inline>) : Inline

        data class Code(val code: String) : Inline

        data class Link(val children: List<Inline>, val url: String) : Inline

        /** `![alt](src)`. [src] is usually a [com.yahyafati.mnemo.core.model.MediaRef]. */
        data class Image(val alt: String, val src: String) : Inline

        /** `\(tex\)` / `$tex$` inline, or `\[tex\]` / `$$tex$$` when [display]. */
        data class Math(val tex: String, val display: Boolean) : Inline

        /** Anki's `[sound:src]`, usually `[sound:media:<sha256>]`. Played by the card renderer. */
        data class Sound(val src: String) : Inline

        data class Cloze(val ordinal: Int, val answer: List<Inline>, val hint: String?) : Inline
    }

    private val HEADING = Regex("""^(#{1,6})\s+(.*?)\s*#*\s*$""")
    private val FENCE = Regex("""^\s*(```|~~~)\s*([\w+-]*)\s*$""")
    private val RULE = Regex("""^\s*([-*_])(\s*\1){2,}\s*$""")
    private val BULLET = Regex("""^\s*[-*+]\s+(.*)$""")
    private val ORDERED = Regex("""^\s*(\d{1,9})[.)]\s+(.*)$""")
    private val QUOTE = Regex("""^\s*>\s?(.*)$""")
    private val CLOZE = Regex("""\{\{c(\d+)::(.*?)(?:::(.*?))?\}\}""", RegexOption.DOT_MATCHES_ALL)
    private val LINK = Regex("""\[([^\]]*)\]\(([^)\s]*)\)""")
    private val IMAGE = Regex("""!\[([^\]]*)\]\(([^)\s]*)\)""")
    private val SOUND = Regex("""\[sound:([^\]]+)\]""")

    /** Characters a backslash makes literal. */
    const val ESCAPABLE = "\\`*_{}[]()#+-.!~>$"

    /**
     * [markdown] as blocks. [dollarMath] off reads a single `$` as text, as Mnemo did before 1.2.0; only the
     * audit of old cards (ADR 0016, E4) turns it off.
     */
    fun parse(markdown: String, dollarMath: Boolean = true): List<Block> =
        parseBlocks(markdown.replace("\r\n", "\n").lines(), dollarMath, null, null)

    /**
     * Where [markdown]'s syntax is, for the editor's highlighting (editing roadmap E6): the same parse as [parse], so
     * what is highlighted is what renders. Offsets are into [markdown] as given; spans may nest (a cloze holds its
     * markers) and come in the order the parser meets them, outer before inner.
     */
    fun spans(markdown: String): List<Span> {
        // Same length, so offsets stay put; a lone `\r` would otherwise end a line here and not in the field.
        val text = markdown.replace('\r', ' ')
        val sink = SpanSink()
        val lines = text.split('\n')
        val starts = IntArray(lines.size)
        var offset = 0
        lines.forEachIndexed { index, line ->
            starts[index] = offset
            offset += line.length + 1
        }
        parseBlocks(lines, dollarMath = true, starts, sink)
        return sink.spans
    }

    /** A piece of syntax in the source: [kind] from [start] until [end]. */
    data class Span(val kind: SpanKind, val start: Int, val end: Int)

    enum class SpanKind {
        /** Syntax that doesn't show on the card: `**`, `#`, a list bullet, `>`, a fence, a link's brackets and address, an escaping `\`. */
        Marker,
        Bold,
        Italic,
        Strike,

        /** The text of a code span or a code block. */
        Code,

        /** A formula's TeX, between its delimiters. */
        Math,

        /** `\(`, `\)`, `\[`, `\]`, `$$`, `$`. */
        MathDelimiter,

        /** A whole cloze deletion, `{{c1::…}}`. */
        Cloze,

        /** `{{c1::`, the `::` before a hint, and `}}`. */
        ClozeMarker,

        /** A cloze's hint. */
        ClozeHint,

        /** The source of an image or a sound when it is in the media store: `media:<sha256>`. */
        Media,
    }

    /** Collects [Span]s; positions come through a [Pos] because the parser reads pieces of the source. */
    private class SpanSink {
        val spans = mutableListOf<Span>()

        fun add(kind: SpanKind, pos: Pos, start: Int, end: Int) {
            if (end > start) spans += Span(kind, pos.at(start), pos.at(end - 1) + 1)
        }
    }

    /**
     * Where the parser's text is in the source: index `k` of the text is at [at]`(k)`. A line is [shift] plus `k`; a
     * paragraph, whose lines may have lost a quote's `>`, looks its characters up in [table].
     */
    private class Pos(private val table: IntArray?, private val shift: Int) {
        fun at(k: Int): Int = if (table == null) shift + k else table[shift + k]

        fun from(k: Int) = Pos(table, shift + k)
    }

    /** [starts] (with [sink]) is where each line begins in the source, when spans are being collected. */
    private fun parseBlocks(lines: List<String>, dollarMath: Boolean, starts: IntArray?, sink: SpanSink?): List<Block> {
        val blocks = mutableListOf<Block>()
        fun line(index: Int): Pos? = if (sink != null) Pos(null, starts!![index]) else null
        fun mark(index: Int, start: Int, end: Int, kind: SpanKind = SpanKind.Marker) {
            if (sink != null) sink.add(kind, line(index)!!, start, end)
        }
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            when {
                line.isBlank() -> i++

                FENCE.matches(line) -> {
                    val (fence, language) = FENCE.find(line)!!.destructured
                    mark(i, 0, line.length)
                    val code = mutableListOf<String>()
                    i++
                    while (i < lines.size && lines[i].trim() != fence) {
                        mark(i, 0, lines[i].length, SpanKind.Code)
                        code += lines[i++]
                    }
                    if (i < lines.size) mark(i, 0, lines[i].length)
                    i++ // closing fence (or end of text)
                    blocks += Block.CodeBlock(language.ifEmpty { null }, code.joinToString("\n"))
                }

                HEADING.matches(line) -> {
                    val match = HEADING.find(line)!!
                    val (hashes, text) = match.destructured
                    val content = match.groups[2]!!.range.first
                    mark(i, 0, content)
                    mark(i, content + text.length, line.length)
                    blocks += Block.Heading(hashes.length, parseInline(text, dollarMath, line(i)?.from(content), sink))
                    i++
                }

                RULE.matches(line) -> {
                    mark(i, 0, line.length)
                    blocks += Block.Rule
                    i++
                }

                QUOTE.matches(line) -> {
                    val quoted = mutableListOf<String>()
                    val quotedStarts = mutableListOf<Int>()
                    while (i < lines.size && QUOTE.matches(lines[i])) {
                        val group = QUOTE.find(lines[i])!!.groups[1]!!
                        mark(i, 0, group.range.first)
                        if (sink != null) quotedStarts += starts!![i] + group.range.first
                        quoted += group.value
                        i++
                    }
                    blocks += Block.Quote(parseBlocks(quoted, dollarMath, sink?.let { quotedStarts.toIntArray() }, sink))
                }

                BULLET.matches(line) || ORDERED.matches(line) -> {
                    val ordered = !BULLET.matches(line)
                    val pattern = if (ordered) ORDERED else BULLET
                    val start = if (ordered) ORDERED.find(line)!!.groupValues[1].toInt() else 1
                    val items = mutableListOf<List<Inline>>()
                    while (i < lines.size && pattern.matches(lines[i])) {
                        val match = pattern.find(lines[i])!!
                        val content = match.groups[match.groups.size - 1]!!.range.first
                        mark(i, 0, content)
                        items += parseInline(match.groupValues.last(), dollarMath, line(i)?.from(content), sink)
                        i++
                    }
                    blocks += Block.ListBlock(ordered, start, items)
                }

                else -> {
                    val first = i
                    val paragraph = mutableListOf<String>()
                    while (i < lines.size && lines[i].isNotBlank() && !startsBlock(lines[i])) paragraph += lines[i++]
                    val text = paragraph.joinToString("\n")
                    val pos = if (sink == null) {
                        null
                    } else {
                        // Each character's place in the source, the line breaks included.
                        val table = IntArray(text.length + 1)
                        var k = 0
                        paragraph.forEachIndexed { index, part ->
                            for (c in 0..part.length) {
                                if (k < table.size) table[k++] = starts!![first + index] + c
                            }
                        }
                        Pos(table, 0)
                    }
                    blocks += Block.Paragraph(parseInline(text, dollarMath, pos, sink))
                }
            }
        }
        return blocks
    }

    private fun startsBlock(line: String) = FENCE.matches(line) || HEADING.matches(line) || RULE.matches(line) ||
        QUOTE.matches(line) || BULLET.matches(line) || ORDERED.matches(line)

    fun parseInline(text: String, dollarMath: Boolean = true): List<Inline> = parseInline(text, dollarMath, null, null)

    /** [pos] and [sink] are given together, when spans are being collected (see [spans]). */
    private fun parseInline(text: String, dollarMath: Boolean, pos: Pos?, sink: SpanSink?): List<Inline> {
        fun mark(start: Int, end: Int, kind: SpanKind = SpanKind.Marker) {
            if (sink != null) sink.add(kind, pos!!, start, end)
        }
        fun MatchResult.start(group: Int) = groups[group]!!.range.first
        fun MatchResult.end(group: Int) = groups[group]!!.range.let { it.last + 1 }
        val out = mutableListOf<Inline>()
        val buffer = StringBuilder()
        fun flush() {
            if (buffer.isNotEmpty()) {
                out += Inline.Text(buffer.toString())
                buffer.clear()
            }
        }
        fun emit(inline: Inline) {
            flush()
            out += inline
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            // Math first: `\(` would otherwise read as an escaped parenthesis.
            val math = mathAt(text, i, dollarMath)
            if (math != null) {
                if (sink != null) {
                    val delimiter = if (text[i] == '$' && !text.startsWith("$$", i)) 1 else 2
                    mark(i, i + delimiter, SpanKind.MathDelimiter)
                    mark(i + delimiter, math.second - delimiter, SpanKind.Math)
                    mark(math.second - delimiter, math.second, SpanKind.MathDelimiter)
                }
                emit(math.first)
                i = math.second
                continue
            }
            // An unclosed `$$` is text, and its second `$` doesn't open an inline formula.
            if (text.startsWith("$$", i)) {
                buffer.append("$$")
                i += 2
                continue
            }
            if (c == '\\' && i + 1 < text.length && text[i + 1] in ESCAPABLE) {
                mark(i, i + 1)
                buffer.append(text[i + 1])
                i += 2
                continue
            }
            if (text.startsWith("{{c", i)) {
                val match = CLOZE.matchAt(text, i)
                if (match != null) {
                    val (ordinal, answer, hint) = match.destructured
                    val end = match.range.last + 1
                    if (sink != null) {
                        mark(i, end, SpanKind.Cloze)
                        mark(i, match.start(2), SpanKind.ClozeMarker)
                        match.groups[3]?.let {
                            mark(match.end(2), it.range.first, SpanKind.ClozeMarker)
                            mark(it.range.first, it.range.last + 1, SpanKind.ClozeHint)
                        }
                        mark(end - 2, end, SpanKind.ClozeMarker)
                    }
                    val inner = parseInline(answer, dollarMath, pos?.from(match.start(2)), sink)
                    emit(Inline.Cloze(ordinal.toInt(), inner, hint.ifEmpty { null }))
                    i = match.range.last + 1
                    continue
                }
            }
            if (c == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    mark(i, i + 1)
                    mark(i + 1, end, SpanKind.Code)
                    mark(end, end + 1)
                    emit(Inline.Code(text.substring(i + 1, end)))
                    i = end + 1
                    continue
                }
            }
            if (c == '!' && text.startsWith("![", i)) {
                val match = IMAGE.matchAt(text, i)
                if (match != null) {
                    mark(i, match.start(2))
                    mark(match.start(2), match.end(2), sourceKind(match.groupValues[2]))
                    mark(match.end(2), match.range.last + 1)
                    emit(Inline.Image(match.groupValues[1], match.groupValues[2]))
                    i = match.range.last + 1
                    continue
                }
            }
            if (c == '[') {
                val sound = if (text.startsWith("[sound:", i)) SOUND.matchAt(text, i) else null
                if (sound != null) {
                    mark(i, sound.start(1))
                    mark(sound.start(1), sound.end(1), sourceKind(sound.groupValues[1]))
                    mark(sound.end(1), sound.range.last + 1)
                    emit(Inline.Sound(sound.groupValues[1]))
                    i = sound.range.last + 1
                    continue
                }
                val match = LINK.matchAt(text, i)
                if (match != null) {
                    mark(i, i + 1)
                    mark(match.end(1), match.range.last + 1)
                    emit(Inline.Link(parseInline(match.groupValues[1], dollarMath, pos?.from(i + 1), sink), match.groupValues[2]))
                    i = match.range.last + 1
                    continue
                }
            }
            val delimited = delimiterSpan(text, i)
            if (delimited != null) {
                val (delimiter, end) = delimited
                if (sink != null) {
                    val kind = when (delimiter) {
                        "**", "__" -> SpanKind.Bold
                        "~~" -> SpanKind.Strike
                        else -> SpanKind.Italic
                    }
                    mark(i + delimiter.length, end, kind)
                    mark(i, i + delimiter.length)
                    mark(end, end + delimiter.length)
                }
                val inner = parseInline(text.substring(i + delimiter.length, end), dollarMath, pos?.from(i + delimiter.length), sink)
                emit(
                    when (delimiter) {
                        "**", "__" -> Inline.Bold(inner)
                        "~~" -> Inline.Strike(inner)
                        else -> Inline.Italic(inner)
                    },
                )
                i = end + delimiter.length
                continue
            }
            buffer.append(c)
            i++
        }
        flush()
        return out
    }

    /** An image's or sound's source: [SpanKind.Media] when it is in the media store, else a marker like any address. */
    private fun sourceKind(source: String) = if (source.startsWith("media:")) SpanKind.Media else SpanKind.Marker

    /** A math span opening at [start], and the index just past it. Unclosed delimiters are text. */
    private fun mathAt(text: String, start: Int, dollarMath: Boolean): Pair<Inline.Math, Int>? {
        val (close, display) = when {
            text.startsWith("\\(", start) -> "\\)" to false
            text.startsWith("\\[", start) -> "\\]" to true
            text.startsWith("$$", start) -> "$$" to true
            dollarMath && text[start] == '$' -> return dollarMathAt(text, start)
            else -> return null
        }
        val end = text.indexOf(close, start + 2)
        if (end < 0 || end == start + 2) return null
        return Inline.Math(text.substring(start + 2, end), display) to end + close.length
    }

    /**
     * `$tex$` opening at [start] (not a `$$`), by Pandoc's rule: the opening `$` is followed by a non-space; the
     * first unescaped `$` after it closes the formula if it follows a non-space and isn't followed by a digit, and
     * otherwise the opening `$` is text. Only that first `$` is tried, so "costs $5, see $x$" is text, then `x`.
     */
    private fun dollarMathAt(text: String, start: Int): Pair<Inline.Math, Int>? {
        val first = start + 1
        if (first >= text.length || text[first].isWhitespace()) return null
        var i = first
        while (i < text.length) {
            when (text[i]) {
                '\\' -> i += 2 // `\$` (and any other escaped character) never closes.
                '$' -> {
                    val closes = !text[i - 1].isWhitespace() && text.getOrNull(i + 1)?.isDigit() != true
                    return if (closes) Inline.Math(text.substring(first, i), display = false) to i + 1 else null
                }
                else -> i++
            }
        }
        return null
    }

    /** If an emphasis span opens at [start], its delimiter and the index of its closing delimiter. */
    private fun delimiterSpan(text: String, start: Int): Pair<String, Int>? {
        val delimiter = listOf("**", "__", "~~", "*", "_").firstOrNull { text.startsWith(it, start) } ?: return null
        val contentStart = start + delimiter.length
        // Opening delimiters must touch their content: "2 * 3 * 4" is not italic.
        if (contentStart >= text.length || text[contentStart].isWhitespace()) return null
        // Underscores inside words (snake_case) are literal.
        if (delimiter[0] == '_' && start > 0 && text[start - 1].isLetterOrDigit()) return null

        var search = contentStart
        while (true) {
            var end = text.indexOf(delimiter, search)
            if (end < 0) return null
            // In a run like "***", a double delimiter closes on the last two, so "**a *b***" nests.
            if (delimiter.length == 2) {
                while (end + 2 < text.length && text[end + 2] == delimiter[0]) end++
            }
            val closesCleanly = !text[end - 1].isWhitespace() &&
                // A single "*" must not be half of a "**".
                !(delimiter.length == 1 && text.startsWith(delimiter + delimiter, end)) &&
                !(delimiter[0] == '_' && end + delimiter.length < text.length && text[end + delimiter.length].isLetterOrDigit())
            if (end > contentStart && closesCleanly) return delimiter to end
            search = end + if (delimiter.length == 1 && text.startsWith(delimiter + delimiter, end)) 2 else 1
        }
    }

    /** Every inline in [blocks], depth first, including those nested in emphasis, links and clozes. */
    fun inlines(blocks: List<Block>): Sequence<Inline> = sequence {
        suspend fun SequenceScope<Inline>.visit(inlines: List<Inline>) {
            for (inline in inlines) {
                yield(inline)
                when (inline) {
                    is Inline.Bold -> visit(inline.children)
                    is Inline.Italic -> visit(inline.children)
                    is Inline.Strike -> visit(inline.children)
                    is Inline.Link -> visit(inline.children)
                    is Inline.Cloze -> visit(inline.answer)
                    else -> Unit
                }
            }
        }
        suspend fun SequenceScope<Inline>.visitBlocks(blocks: List<Block>) {
            for (block in blocks) {
                when (block) {
                    is Block.Heading -> visit(block.content)
                    is Block.Paragraph -> visit(block.content)
                    is Block.Quote -> visitBlocks(block.blocks)
                    is Block.ListBlock -> block.items.forEach { visit(it) }
                    is Block.CodeBlock, Block.Rule -> Unit
                }
            }
        }
        visitBlocks(blocks)
    }

    /** Whether [markdown] has math, which needs the KaTeX renderer instead of native text. */
    fun containsMath(markdown: String): Boolean =
        MATH_HINT.containsMatchIn(markdown) && inlines(parse(markdown)).any { it is Inline.Math }

    private val MATH_HINT = Regex("""\\\(|\\\[|\$""")

    /** The sources of [markdown]'s `[sound:…]` tags, in order. */
    fun sounds(markdown: String): List<String> =
        if ("[sound:" !in markdown) emptyList() else inlines(parse(markdown)).filterIsInstance<Inline.Sound>().map { it.src }.toList()

    /**
     * [markdown] as plain text on one line, for lists and previews: markup removed, clozes
     * revealed, images and sounds dropped, math kept as its source.
     */
    fun plainText(markdown: String): String {
        val out = StringBuilder()
        fun appendInlines(inlines: List<Inline>) {
            for (inline in inlines) {
                when (inline) {
                    is Inline.Text -> out.append(inline.text)
                    is Inline.Bold -> appendInlines(inline.children)
                    is Inline.Italic -> appendInlines(inline.children)
                    is Inline.Strike -> appendInlines(inline.children)
                    is Inline.Link -> appendInlines(inline.children)
                    is Inline.Cloze -> appendInlines(inline.answer)
                    is Inline.Code -> out.append(inline.code)
                    is Inline.Math -> out.append(inline.tex)
                    is Inline.Image -> if (inline.alt.isNotBlank()) out.append(inline.alt)
                    is Inline.Sound -> Unit
                }
            }
        }
        fun appendBlocks(blocks: List<Block>) {
            for (block in blocks) {
                if (out.isNotEmpty()) out.append(' ')
                when (block) {
                    is Block.Heading -> appendInlines(block.content)
                    is Block.Paragraph -> appendInlines(block.content)
                    is Block.CodeBlock -> out.append(block.code)
                    is Block.Quote -> appendBlocks(block.blocks)
                    is Block.ListBlock -> block.items.forEachIndexed { index, item ->
                        if (index > 0) out.append(' ')
                        appendInlines(item)
                    }
                    Block.Rule -> Unit
                }
            }
        }
        appendBlocks(parse(markdown))
        return out.toString().replace(WHITESPACE, " ").trim()
    }

    private val WHITESPACE = Regex("""\s+""")
}
