package com.yahyafati.mnemo.core.ui.card.markdown

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.model.markdown.Markdown
import com.yahyafati.mnemo.core.model.markdown.Markdown.Block
import com.yahyafati.mnemo.core.model.markdown.Markdown.Inline
import com.yahyafati.mnemo.core.ui.card.Formula
import com.yahyafati.mnemo.core.ui.card.FormulaButton
import com.yahyafati.mnemo.core.ui.card.LocalLongFormulas
import com.yahyafati.mnemo.core.ui.card.LongFormulas
import com.yahyafati.mnemo.core.ui.card.MediaImage
import com.yahyafati.mnemo.core.ui.card.longFormulas
import com.yahyafati.mnemo.core.ui.card.swipeExclusion
import com.yahyafati.mnemo.core.ui.card.audio.LocalCardAudio
import com.yahyafati.mnemo.core.ui.resources.Res
import com.yahyafati.mnemo.core.ui.resources.core_ui_play_sound
import org.jetbrains.compose.resources.stringResource

/** How `[sound:…]` tags show: a tappable [label] that plays the sound. */
internal class SoundLinks(val label: String, val onPlay: (String) -> Unit)

/** Which cloze deletion is the answer on this card, and whether it is shown yet. */
@Immutable
data class ClozeDisplay(val ordinal: Int, val revealed: Boolean)

/**
 * Renders card Markdown (see [Markdown]). With [cloze], deletion [ClozeDisplay.ordinal] shows as
 * "[hint]" / "[…]" until revealed, then highlighted; other deletions show as plain text.
 *
 * Math is shown as its TeX source in code style, unless a [math] painter draws it (the desktop app).
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface,
    cloze: ClozeDisplay? = null,
    math: MathPainter? = null,
) {
    val blocks = remember(markdown) { Markdown.parse(markdown) }
    val colors = MaterialTheme.colorScheme
    val mono = MnemoTheme.fonts.jetBrainsMono
    val spans = remember(colors, mono) { MarkdownSpans.from(colors, mono) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { MarkdownBlock(it, style, color, spans, cloze, math) }
    }
}

@Composable
private fun MarkdownBlock(block: Block, style: TextStyle, color: Color, spans: MarkdownSpans, cloze: ClozeDisplay?, math: MathPainter?) {
    when (block) {
        is Block.Paragraph -> InlineText(block.content, style, color, spans, cloze, math)

        is Block.Heading -> InlineText(
            block.content,
            style.copy(
                fontSize = style.fontSize * HEADING_SCALE.getOrElse(block.level - 1) { 1f },
                fontWeight = FontWeight.SemiBold,
            ),
            color, spans, cloze, math,
        )

        is Block.CodeBlock -> Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = block.code,
                style = style.copy(fontFamily = MnemoTheme.fonts.jetBrainsMono, fontSize = style.fontSize * 0.78f, lineHeight = 1.45.em),
                color = MaterialTheme.colorScheme.onSurface,
                softWrap = false,
                modifier = Modifier
                    .sidewaysScroll(rememberScrollState())
                    .padding(12.dp),
            )
        }

        is Block.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraSmall),
            )
            Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                block.blocks.forEach { MarkdownBlock(it, style, MaterialTheme.colorScheme.onSurfaceVariant, spans, cloze, math) }
            }
        }

        is Block.ListBlock -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            block.items.forEachIndexed { index, item ->
                Row {
                    Text(
                        text = if (block.ordered) "${block.start + index}." else "•",
                        style = style,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(min = 20.dp).padding(end = 6.dp),
                    )
                    InlineText(item, style, color, spans, cloze, math)
                }
            }
        }

        Block.Rule -> HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
    }
}

/**
 * Inline content. Top-level images (and display math, when a [math] painter draws it) can't sit
 * inside a line of text, so they split the run into text pieces and full-width pieces, in order
 * (Anki-imported cards usually put images on their own line). So does an inline formula wider than the text's
 * column: it gets a scrolling line of its own, like display math (editing roadmap E2, ADR 0016). The column's width
 * is read while measuring, so such a formula is split out one frame after the first layout.
 */
@Composable
private fun InlineText(
    content: List<Inline>,
    style: TextStyle,
    color: Color,
    spans: MarkdownSpans,
    cloze: ClozeDisplay?,
    math: MathPainter?,
) {
    val audio = LocalCardAudio.current
    val soundLabel = stringResource(Res.string.core_ui_play_sound)
    val sounds = remember(audio, soundLabel) { SoundLinks(soundLabel) { src -> audio.play(listOf(src)) } }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // The formulas' size follows the text: the style's font size, in pixels.
    val inlineMath = remember(math, color, style, density, measurer) {
        math?.let { MathContext(it, color, with(density) { style.fontSize.toPx() }, density, PlaceholderLine.measure(measurer, style)) }
    }
    val column = remember { mutableIntStateOf(Int.MAX_VALUE) }
    val columnWidth = column.intValue
    val pieces = remember(content, inlineMath, columnWidth) { splitAtBlocks(content, inlineMath, columnWidth) }
    // Only text with a top-level inline formula needs the width (reading it recomposes once after the first layout).
    val needsWidth = inlineMath != null && content.any { it is Inline.Math && !it.display }
    val measured = if (needsWidth) Modifier.readColumnWidth(column) else Modifier
    if (pieces.size == 1 && pieces[0] is TextRun) {
        TextPiece(content, spans, cloze, sounds, inlineMath, style, color, modifier = measured)
        return
    }
    Column(measured, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        pieces.forEach { piece ->
            when (piece) {
                is Inline.Image -> MediaImage(src = piece.src, alt = piece.alt)
                is Inline.Math -> DisplayMath(piece.tex, piece.display, inlineMath!!, style, color, spans)
                is TextRun -> TextPiece(piece.inlines, spans, cloze, sounds, inlineMath, style, color, skipBlank = true)
            }
        }
    }
}

/**
 * Keeps the widest the content may be in [width], for [InlineText] to tell which formulas don't fit. Only a real
 * measurement counts: a quote asks its content's intrinsic height (for the bar beside it) with another width, and
 * writing that one too would recompose the text forever.
 */
private fun Modifier.readColumnWidth(width: MutableIntState) = this then ColumnWidthElement(width)

private data class ColumnWidthElement(val width: MutableIntState) : ModifierNodeElement<ColumnWidthNode>() {
    override fun create() = ColumnWidthNode(width)

    override fun update(node: ColumnWidthNode) {
        node.width = width
    }
}

private class ColumnWidthNode(var width: MutableIntState) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        if (constraints.hasBoundedWidth && width.intValue != constraints.maxWidth) width.intValue = constraints.maxWidth
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = measurable.minIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = measurable.maxIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = measurable.minIntrinsicHeight(width)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = measurable.maxIntrinsicHeight(width)
}

@Composable
private fun TextPiece(
    inlines: List<Inline>,
    spans: MarkdownSpans,
    cloze: ClozeDisplay?,
    sounds: SoundLinks,
    math: MathContext?,
    style: TextStyle,
    color: Color,
    skipBlank: Boolean = false,
    modifier: Modifier = Modifier,
) {
    // Formulas whose strut a line break put on another line (MathInlines.appendStrut): they go without one. The width
    // they were found at is kept outside the state, so a new width can bring the struts back without recomposing.
    val unglued = remember(inlines, spans, cloze, sounds, math) { mutableStateOf(emptySet<Int>()) }
    val ungluedAt = remember(unglued) { intArrayOf(NOT_LAID_OUT) }
    // Building the text fills the formulas' inline content, so they come together.
    val built = remember(inlines, spans, cloze, sounds, math, unglued.value) {
        val formulas = math?.let { MathInlines(it, unglued = unglued.value) }
        Triple(buildInline(inlines, spans, cloze, sounds, formulas), formulas?.content ?: emptyMap(), formulas?.struts ?: emptyList())
    }
    val (text, inlineContent, struts) = built
    if (skipBlank && text.isBlank()) return
    Text(
        text = text,
        style = style,
        color = color,
        modifier = modifier,
        inlineContent = inlineContent,
        onTextLayout = onLayout@{ layout ->
            if (math == null) return@onLayout
            val width = layout.layoutInput.constraints.maxWidth
            if (ungluedAt[0] != width) {
                val resized = ungluedAt[0] != NOT_LAID_OUT
                ungluedAt[0] = width
                if (resized && unglued.value.isNotEmpty()) {
                    unglued.value = emptySet()
                    return@onLayout
                }
            }
            val rects = layout.placeholderRects
            // A strut on its formula's line starts above the formula's baseline (the bottom of its placeholder).
            val wrapped = struts.filter { strut ->
                val formula = rects.getOrNull(strut.formulaPlaceholder)
                val glue = rects.getOrNull(strut.strutPlaceholder)
                formula != null && glue != null && glue.top >= formula.bottom
            }
            if (wrapped.isNotEmpty()) unglued.value += wrapped.map { it.formula }
        },
    )
}

private const val NOT_LAID_OUT = -1

/**
 * `horizontalScroll` for a formula or code block that may be wider than the card (editing roadmap E2, ADR 0016). When
 * it has more to show, it tells the card that a sideways drag on it is its own ([swipeExclusion]), fades the edge that
 * has more, and scrolls under a mouse drag too: Compose's scrollables ignore a mouse drag on the desktop, which would
 * otherwise do nothing here and then flip the card when the button goes up.
 */
@Composable
private fun Modifier.sidewaysScroll(state: ScrollState): Modifier {
    val scrolls = state.maxValue > 0
    val edge = with(LocalDensity.current) { FADE_EDGE.toPx() }
    return this
        .swipeExclusion(enabled = scrolls)
        .then(if (scrolls) Modifier.fadeEdges(state, edge).scrollByMouseDrag(state) else Modifier)
        .horizontalScroll(state)
}

/** Fades whichever side of a sideways scroller has more to show, over [edge] pixels. */
private fun Modifier.fadeEdges(state: ScrollState, edge: Float) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val width = edge.coerceAtMost(size.width / 4)
        if (state.value > 0) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = width),
                size = Size(width, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
        if (state.value < state.maxValue) {
            drawRect(
                Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - width, endX = size.width),
                topLeft = Offset(size.width - width, 0f),
                size = Size(width, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/** Scrolls [state] by a mouse drag, consuming it, so the card under it neither swipes nor takes it as a click. */
private fun Modifier.scrollByMouseDrag(state: ScrollState) = pointerInput(state) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (down.type != PointerType.Mouse) return@awaitEachGesture
        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            change.consume()
            state.dispatchRawDelta(-over)
        } ?: return@awaitEachGesture
        horizontalDrag(drag.id) { change ->
            state.dispatchRawDelta(-change.positionChange().x)
            change.consume()
        }
    }
}

private val FADE_EDGE = 24.dp

/**
 * A formula on a line of its own, centered, scrolling sideways if it is wider than the card: display math, or an
 * inline formula ([display] false, drawn at the text's size) too wide for its line.
 *
 * On a card with a formula viewer ([LocalLongFormulas]), one that scrolls or is taller than [LongFormulas.TALL] is
 * long (editing roadmap E3, ADR 0016): it registers, and a [FormulaButton] at its end shows it full screen. The button
 * is outside the scroller, so it stays put while the formula scrolls, and takes no height of its own.
 */
@Composable
private fun DisplayMath(tex: String, display: Boolean, math: MathContext, style: TextStyle, color: Color, spans: MarkdownSpans) {
    val image = remember(tex, display, math) { math.painter.paint(tex, display = display, sizePx = math.fontSizePx, color = math.color) }
    if (image == null) {
        Text(text = tex, style = style.copy(fontSize = style.fontSize * 0.85f), color = color, modifier = Modifier.background(spans.code.background))
        return
    }
    val density = LocalDensity.current
    val scroll = rememberScrollState()
    val viewer = LocalLongFormulas.current != null
    val long = viewer && (scroll.maxValue > 0 || image.heightPx > with(density) { LongFormulas.TALL.toPx() })
    val formula = remember(tex, display) { Formula(tex, display) }
    val registered = remember(formula, long) { if (long) listOf(LongFormulas.Placed(formula)) else emptyList() }
    Row(Modifier.fillMaxWidth().longFormulas(registered)) {
        Box(Modifier.weight(1f).sidewaysScroll(scroll), contentAlignment = Alignment.Center) {
            Image(
                bitmap = image.bitmap,
                contentDescription = tex,
                modifier = Modifier.size(with(density) { image.widthPx.toDp() }, with(density) { image.heightPx.toDp() }),
            )
        }
        if (long) FormulaButton(formula, Modifier.padding(start = 4.dp).withoutHeight())
    }
}

/** Lays this element out as tall as nothing: it hangs below the top of its row instead of making the row taller. */
private fun Modifier.withoutHeight() = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    layout(placeable.width, 0) { placeable.place(0, 0) }
}

/**
 * What drawing a text's formulas needs: the painter, the text's color, its size in pixels and where its
 * placeholders sit on a line.
 */
@Immutable
internal class MathContext(
    val painter: MathPainter,
    val color: Color,
    val fontSizePx: Float,
    val density: Density,
    val line: PlaceholderLine,
)

/**
 * How a text style lays out a line, in pixels from the baseline (editing roadmap E1, ADR 0016): where the top of a
 * [PlaceholderVerticalAlign.TextTop] placeholder goes ([top], above the baseline) and how far the line reaches below
 * the baseline when nothing makes it deeper ([bottom]: the letters' descent and the line height's share of it).
 */
@Immutable
internal class PlaceholderLine(val top: Float, val bottom: Float) {
    companion object {
        /** Lays out a letter and a tiny placeholder in [style] and reads where they landed. */
        fun measure(measurer: TextMeasurer, style: TextStyle): PlaceholderLine {
            val text = buildAnnotatedString {
                append("x")
                appendInlineContent("probe")
            }
            val probe = AnnotatedString.Range(Placeholder(1.sp, 1.sp, PlaceholderVerticalAlign.TextTop), 1, 2)
            val layout = measurer.measure(text, style, softWrap = false, placeholders = listOf(probe))
            val baseline = layout.firstBaseline
            return PlaceholderLine(
                top = layout.placeholderRects.firstOrNull()?.let { baseline - it.top } ?: 0f,
                bottom = layout.getLineBottom(0) - baseline,
            )
        }
    }
}

/**
 * The inline formulas of one text: each formula the painter could draw becomes an inline content
 * placeholder, in the order the text mentions them. The formulas numbered in [unglued] (from 0, in that order) get no
 * strut (see [appendStrut]).
 */
internal class MathInlines(private val context: MathContext, private val unglued: Set<Int> = emptySet()) {
    val content = mutableMapOf<String, InlineTextContent>()

    /** The struts appended, for the text's layout to check that each stayed on its formula's line. */
    val struts = mutableListOf<Strut>()
    private var formulas = 0
    private val painter get() = context.painter
    private val density get() = context.density

    /** Appends [tex] as an inline picture; false if it can't be drawn, so the caller shows the source. */
    fun append(builder: AnnotatedString.Builder, tex: String): Boolean {
        val image = painter.paint(tex, display = false, sizePx = context.fontSizePx, color = context.color) ?: return false
        val id = "math:${content.size}"
        val ascent = (image.heightPx - image.depthPx).coerceAtLeast(1)
        val placeholder = with(density) {
            Placeholder(image.widthPx.toSp(), ascent.toSp(), PlaceholderVerticalAlign.AboveBaseline)
        }
        content[id] = InlineTextContent(placeholder) {
            // The picture hangs below the placeholder by its depth, so its baseline meets the text's.
            Image(
                bitmap = image.bitmap,
                contentDescription = tex,
                modifier = Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .size(with(density) { image.widthPx.toDp() }, with(density) { image.heightPx.toDp() }),
            )
        }
        builder.appendInlineContent(id, tex)
        appendStrut(builder, image.depthPx, formulas++, formulaPlaceholder = content.size - 1)
        return true
    }

    /**
     * A placeholder only counts above the baseline, so a formula deeper than the line (`\underbrace`, a fraction on
     * the last line) would hang over the next line or be cut off below the text (editing roadmap E1, ADR 0016). After
     * such a formula comes an empty strut, hung from the top of the line as deep as the formula and glued to it by a
     * word joiner so that a line can't break between them: the line makes room for the depth and the baseline stays
     * put. A formula wider than the column still takes a line of its own, and its strut wraps onto another, empty
     * one: the text's layout finds such a strut ([struts]) and the text is built again with that formula [unglued]
     * (it is cut at the right edge anyway; roadmap E2 lays those out like display math).
     */
    private fun appendStrut(builder: AnnotatedString.Builder, depth: Int, formula: Int, formulaPlaceholder: Int) {
        if (depth + 1 <= context.line.bottom || formula in unglued) return
        val id = "math:${content.size}"
        // One pixel more, because the picture is placed on whole pixels and the baseline may fall between two.
        val placeholder = with(density) { Placeholder(0.sp, (context.line.top + depth + 1).toSp(), PlaceholderVerticalAlign.TextTop) }
        content[id] = InlineTextContent(placeholder) {}
        builder.append(WORD_JOINER)
        struts += Strut(formula, formulaPlaceholder, strutPlaceholder = content.size - 1)
        builder.appendInlineContent(id, WORD_JOINER)
    }

    /**
     * The [formula]'s strut, and which of the text's placeholders (`TextLayoutResult.placeholderRects`, in the order of
     * the text, all of them formulas and struts) are the formula's and the strut's.
     */
    class Strut(val formula: Int, val formulaPlaceholder: Int, val strutPlaceholder: Int)

    private companion object {
        const val WORD_JOINER = "\u2060"
    }
}

private data class TextRun(val inlines: List<Inline>)

/**
 * Splits [content] at its images and, when [math] draws formulas, at display math and at inline formulas wider than
 * [columnWidth] pixels (a top-level one: inside emphasis, a link or a cloze it stays in the text).
 */
private fun splitAtBlocks(content: List<Inline>, math: MathContext?, columnWidth: Int): List<Any> {
    fun Inline.isWide() = math != null && this is Inline.Math &&
        (math.painter.paint(tex, display = false, sizePx = math.fontSizePx, color = math.color)?.widthPx ?: 0) > columnWidth
    fun Inline.isBlock() = this is Inline.Image || (math != null && this is Inline.Math && (display || isWide()))
    if (content.none { it.isBlock() }) return listOf(TextRun(content))
    val out = mutableListOf<Any>()
    var run = mutableListOf<Inline>()
    for (inline in content) {
        if (inline.isBlock()) {
            if (run.isNotEmpty()) out += TextRun(trimRun(run))
            out += inline
            run = mutableListOf()
        } else {
            run += inline
        }
    }
    if (run.isNotEmpty()) out += TextRun(trimRun(run))
    return out
}

/** Drops the line breaks that surrounded an image. */
private fun trimRun(run: List<Inline>): List<Inline> = run.mapIndexed { i, inline ->
    if (inline !is Inline.Text) return@mapIndexed inline
    var text = inline.text
    if (i == 0) text = text.trimStart('\n')
    if (i == run.lastIndex) text = text.trimEnd('\n')
    Inline.Text(text)
}.filterNot { it is Inline.Text && it.text.isEmpty() }

/** Span styles for inline Markdown, derived from the color scheme once. */
@Immutable
internal data class MarkdownSpans(
    val code: SpanStyle,
    val link: TextLinkStyles,
    val clozeHidden: SpanStyle,
    val clozeRevealed: SpanStyle,
) {
    companion object {
        fun from(colors: ColorScheme, mono: FontFamily) = MarkdownSpans(
            code = SpanStyle(fontFamily = mono, fontSize = 0.85.em, background = colors.surfaceContainerHigh),
            link = TextLinkStyles(SpanStyle(color = colors.primary, textDecoration = TextDecoration.Underline)),
            clozeHidden = SpanStyle(
                color = colors.primary,
                fontWeight = FontWeight.SemiBold,
                background = colors.primary.copy(alpha = 0.10f),
            ),
            clozeRevealed = SpanStyle(
                color = colors.secondary,
                fontWeight = FontWeight.SemiBold,
                background = colors.secondaryContainer.copy(alpha = 0.35f),
            ),
        )
    }
}

internal fun buildInline(
    content: List<Inline>,
    spans: MarkdownSpans,
    cloze: ClozeDisplay?,
    sounds: SoundLinks? = null,
    math: MathInlines? = null,
): AnnotatedString = buildAnnotatedString { appendInlines(content, spans, cloze, sounds, math) }

private fun AnnotatedString.Builder.appendInlines(
    content: List<Inline>,
    spans: MarkdownSpans,
    cloze: ClozeDisplay?,
    sounds: SoundLinks?,
    math: MathInlines?,
) {
    for (inline in content) {
        when (inline) {
            is Inline.Text -> append(inline.text)
            is Inline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { appendInlines(inline.children, spans, cloze, sounds, math) }
            is Inline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { appendInlines(inline.children, spans, cloze, sounds, math) }
            is Inline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                appendInlines(inline.children, spans, cloze, sounds, math)
            }
            is Inline.Code -> withStyle(spans.code) { append(" ${inline.code} ") }
            is Inline.Link -> withLink(LinkAnnotation.Url(inline.url, spans.link)) { appendInlines(inline.children, spans, cloze, sounds, math) }
            // Images nested in emphasis or links, where they can't be laid out: their alt text.
            is Inline.Image -> if (inline.alt.isNotBlank()) append(inline.alt)
            // Android draws cards with math in a KaTeX WebView (CardFace); the desktop app draws the
            // formulas itself. Without a painter, or for TeX it can't draw, the source shows.
            is Inline.Math -> if (math == null || !math.append(this, inline.tex)) withStyle(spans.code) { append(inline.tex) }
            // A tappable speaker; the sound also plays on its own if auto-play is on.
            is Inline.Sound -> if (sounds == null) {
                append("🔊")
            } else {
                withLink(LinkAnnotation.Clickable("sound", spans.link) { sounds.onPlay(inline.src) }) { append("🔊 ${sounds.label}") }
            }
            is Inline.Cloze -> when {
                cloze == null || inline.ordinal != cloze.ordinal -> appendInlines(inline.answer, spans, cloze, sounds, math)
                cloze.revealed -> withStyle(spans.clozeRevealed) { appendInlines(inline.answer, spans, cloze, sounds, math) }
                else -> withStyle(spans.clozeHidden) { append("[${inline.hint ?: "…"}]") }
            }
        }
    }
}

private val HEADING_SCALE = listOf(1.4f, 1.25f, 1.1f)
