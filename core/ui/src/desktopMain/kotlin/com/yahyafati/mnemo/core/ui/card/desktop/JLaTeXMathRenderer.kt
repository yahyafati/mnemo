package com.yahyafati.mnemo.core.ui.card.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import com.yahyafati.mnemo.core.ui.card.markdown.ClozeDisplay
import com.yahyafati.mnemo.core.ui.card.markdown.MarkdownText
import com.yahyafati.mnemo.core.ui.card.markdown.MathPainter
import com.yahyafati.mnemo.core.ui.card.web.MathRenderer

/**
 * The desktop [MathRenderer]: the card's Markdown drawn natively by `MarkdownText`, with each
 * formula drawn by [painter] and laid out in the text. A formula the painter can't draw shows its
 * TeX source, like the fallback.
 */
class JLaTeXMathRenderer(private val painter: MathPainter) : MathRenderer {
    @Composable
    override fun Render(
        markdown: String,
        style: TextStyle,
        serif: Boolean,
        modifier: Modifier,
        clozeOrdinal: Int?,
        revealed: Boolean,
    ) {
        // `serif` picks the font for the WebView's HTML; here the style already carries the card's font.
        MarkdownText(
            markdown = markdown,
            style = style,
            cloze = clozeOrdinal?.let { ClozeDisplay(it, revealed) },
            math = painter,
            modifier = modifier,
        )
    }

    /**
     * The formula viewer's picture (editing roadmap E3): painted at [OVERSAMPLE] times the size it is shown at, so it
     * stays sharp while the viewer zooms it in that far.
     */
    @Composable
    override fun RenderFormula(tex: String, display: Boolean, style: TextStyle, color: Color, modifier: Modifier) {
        val density = LocalDensity.current
        val sizePx = with(density) { style.fontSize.toPx() }
        val image = remember(tex, display, sizePx, color) { painter.paint(tex, display, sizePx * OVERSAMPLE, color) }
        if (image == null) {
            MathRenderer.RawTex.RenderFormula(tex, display, style, color, modifier)
            return
        }
        Image(
            bitmap = image.bitmap,
            contentDescription = tex,
            modifier = modifier
                .wrapContentSize(unbounded = true)
                .size(with(density) { (image.widthPx / OVERSAMPLE).toDp() }, with(density) { (image.heightPx / OVERSAMPLE).toDp() }),
        )
    }

    private companion object {
        const val OVERSAMPLE = 2f
    }
}
