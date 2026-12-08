package com.yahyafati.mnemo.core.ui.card.markdown

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import org.junit.Test
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * An inline formula's depth counts in the line's layout (editing roadmap E1, ADR 0016): a deep formula on the last line
 * is inside the text's bounds (so a clipping card doesn't cut it), one in the middle of a paragraph doesn't reach into
 * the next line, its baseline is the text's, and a formula that is no deeper than the letters leaves the line as it was.
 * A fake painter gives pictures of known sizes; `DesktopMathSamplesScreenshotTest` shows real ones.
 */
@OptIn(ExperimentalTestApi::class)
class InlineMathLayoutTest {
    /**
     * Draws every formula as a blank picture [ASCENT] px above the baseline and as deep as its TeX says (`d<px>`),
     * [WIDTH] px wide, or wider than the text with a `w` at the end. What follows the digits is only there to make the
     * source long, as a real formula's is.
     */
    private val painter = object : MathPainter {
        override fun paint(tex: String, display: Boolean, sizePx: Float, color: Color): MathImage {
            val depth = tex.removePrefix("d").takeWhile(Char::isDigit).toInt()
            return MathImage(ImageBitmap(if (tex.endsWith("w")) 1_000 else WIDTH, ASCENT + depth), depthPx = depth)
        }
    }

    @Test
    fun aDeepFormulaOnTheLastLineIsInsideTheText() = runDesktopComposeUiTest(width = 400, height = 400) {
        show("At the end: \\(d30\\)")

        val text = onNodeWithTag(TAG).fetchSemanticsNode().bounds()
        val formula = formulaBounds("d30")
        assertTrue(formula.bottom <= text.bottom + 0.5f, "the formula ends at ${formula.bottom}, the text at ${text.bottom}")
    }

    @Test
    fun aDeepFormulaInAParagraphDoesNotReachTheNextLine() = runDesktopComposeUiTest(width = 400, height = 400) {
        show("\\($LONG\\) and then enough words to fill the first line and wrap onto a second one below it")

        val layout = textLayout()
        assertTrue(layout.lineCount >= 2)
        val formula = formulaBounds(LONG)
        val textTop = textBounds().top
        assertTrue(
            formula.bottom - textTop <= layout.getLineTop(1) + 0.5f,
            "the formula ends at ${formula.bottom - textTop}, the second line starts at ${layout.getLineTop(1)}",
        )
    }

    @Test
    fun theFormulaSitsOnTheBaseline() = runDesktopComposeUiTest(width = 400, height = 400) {
        show("Before \\(d30\\) after")

        val formula = formulaBounds("d30")
        val baseline = textBounds().top + textLayout().getLineBaseline(0)
        assertTrue(abs(formula.top + ASCENT - baseline) <= 1f, "the formula's baseline is ${formula.top + ASCENT}, the text's $baseline")
    }

    @Test
    fun aShallowFormulaLeavesTheLineAsItWas() = runDesktopComposeUiTest(width = 400, height = 400) {
        val markdown = show("Before \\(d2\\) after\n\nand a second paragraph")
        val withFormula = textBounds().height

        markdown.value = "Before x after\n\nand a second paragraph"
        waitForIdle()
        assertEquals(textBounds().height, withFormula)
    }

    @Test
    fun aDeepFormulaWiderThanTheTextAddsNoEmptyLine() = runDesktopComposeUiTest(width = 400, height = 400) {
        // Inside emphasis a wide formula stays in the text (only a top-level one gets a line of its own, E2).
        show("**Before \\(d30w\\)**")

        // "Before", then the formula on a line of its own; its strut, which would wrap onto a third line, is dropped.
        assertEquals(2, textLayout().lineCount)
    }

    /** Editing roadmap E2: an inline formula wider than the text is laid out like display math, and scrolls sideways. */
    @Test
    fun aFormulaWiderThanTheTextGetsAScrollingLineOfItsOwn() = runDesktopComposeUiTest(width = 400, height = 400) {
        show("Before \\(d30w\\) after")

        val scroller = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).fetchSemanticsNode()
        assertTrue(scroller.config[SemanticsProperties.HorizontalScrollAxisRange].maxValue() > 0f)
        assertTrue(scroller.size.width <= 300.dp.value * density.density + 0.5f, "the scroller is ${scroller.size.width} px wide")
        val formula = formulaBounds("d30w")
        assertTrue(formula.top >= textBounds().bottom, "the formula is below the text before it")
        // The text around it is two pieces, a line each.
        val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes()
        assertEquals(listOf("Before", "after"), texts.map { it.config[SemanticsProperties.Text].joinToString().trim() })
    }

    @Test
    fun aFormulaThatFitsStaysInTheLine() = runDesktopComposeUiTest(width = 400, height = 400) {
        show("Before \\(d30\\) after")

        assertEquals(0, onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).fetchSemanticsNodes().size)
        assertEquals(1, textLayout().lineCount)
    }

    /** A quote measures its content's intrinsic height (the bar beside it), which some layouts can't answer. */
    @Test
    fun aFormulaInAQuoteIsLaidOut() = runDesktopComposeUiTest(width = 400, height = 400) {
        show("Intro \\(d30\\)\n\n> quoted \\(d30\\) text")

        assertEquals(2, onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("d30"))).fetchSemanticsNodes().size)
    }

    /** The quote asks for intrinsic sizes with other widths than its real one; only the real one splits a formula out. */
    @Test
    fun aWideFormulaInAQuoteIsLaidOut() = runDesktopComposeUiTest(width = 400, height = 400) {
        show("> quoted \\(d30w\\) text")

        assertEquals(1, onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("d30w"))).fetchSemanticsNodes().size)
        assertEquals(1, onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)).fetchSemanticsNodes().size)
    }

    private fun ComposeUiTest.show(initial: String): MutableState<String> {
        val markdown = mutableStateOf(initial)
        setContent {
            MnemoTheme(darkTheme = false) {
                MarkdownText(markdown.value, Modifier.width(300.dp).testTag(TAG), style = STYLE, math = painter)
            }
        }
        waitForIdle()
        return markdown
    }

    private fun ComposeUiTest.formulaBounds(tex: String): Rect =
        onNodeWithContentDescription(tex).fetchSemanticsNode().bounds()

    /** The first paragraph's `Text`. */
    private fun ComposeUiTest.textNode() =
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).fetchSemanticsNodes().first()

    private fun ComposeUiTest.textBounds(): Rect = textNode().bounds()

    private fun ComposeUiTest.textLayout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        textNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.first()
    }

    /** Where the node is laid out, not clipped by its parents (a picture that hangs out of its text is not). */
    private fun SemanticsNode.bounds() = Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat()))

    private companion object {
        const val TAG = "markdown"
        const val WIDTH = 40
        const val ASCENT = 12
        val STYLE = TextStyle(fontSize = 18.sp, lineHeight = 28.sp)

        /** A deep formula with a long source: the text stands it in with its source, the layout with one character. */
        const val LONG = "d30 + \\underbrace{1 + 2 + \\cdots + n}_{n \\text{ terms}}"
    }
}
