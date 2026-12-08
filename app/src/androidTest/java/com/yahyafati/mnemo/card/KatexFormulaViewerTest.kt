package com.yahyafati.mnemo.card

import android.graphics.Bitmap
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.ui.card.Formula
import com.yahyafati.mnemo.core.ui.card.FormulaViewerContent
import com.yahyafati.mnemo.core.ui.card.LocalLongFormulas
import com.yahyafati.mnemo.core.ui.card.LongFormulas
import com.yahyafati.mnemo.core.ui.card.samples.MathSamples
import com.yahyafati.mnemo.core.ui.card.web.LocalMathRenderer
import com.yahyafati.mnemo.core.ui.card.web.android.KatexMathRenderer
import com.yahyafati.mnemo.core.ui.zoom.ZoomState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The formula viewer on Android (editing roadmap E3, ADR 0016), with the real `KatexMathRenderer`:
 * - a card that has a viewer reports its long formulas (the long display one and the wide inline one, not the matrix,
 *   which fits) with their TeX, puts a button at the end of each, and the button opens that formula;
 * - the viewer's own WebView takes the formula's size, fits it in the window and draws it, also zoomed in.
 *
 * `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.yahyafati.mnemo.card.KatexFormulaViewerTest`
 */
@RunWith(AndroidJUnit4::class)
class KatexFormulaViewerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val density get() = compose.activity.resources.displayMetrics.density

    @Test
    fun aCardReportsItsLongFormulasAndTheirButtonsOpenThem() {
        val formulas = LongFormulas()
        val opened = mutableListOf<Formula>()
        formulas.onOpen = { opened += it }
        compose.setContent {
            MnemoTheme {
                CompositionLocalProvider(LocalLongFormulas provides formulas) {
                    Column(Modifier.size(360.dp, 800.dp).verticalScroll(rememberScrollState())) {
                        KatexMathRenderer.Render(
                            markdown = MathSamples.longDisplay.card + "\n\n" + MathSamples.wideInline.card + "\n\n" + MathSamples.matrix.card,
                            style = TextStyle(fontSize = 18.sp, lineHeight = 28.sp),
                            serif = false,
                            modifier = Modifier.width(330.dp),
                            clozeOrdinal = null,
                            revealed = true,
                        )
                    }
                }
            }
        }
        compose.waitUntil(20_000) { compose.runOnIdle { formulas.isNotEmpty() } }
        compose.waitUntil(5_000) { buttons() == 4 }
        Thread.sleep(500)
        compose.waitForIdle()
        Log.i(TAG, "buttons=${buttons()} first=${formulas.first()}")

        // Each sample has its formula twice: in a sentence and at the end of the card. The matrix fits.
        assertEquals(4, buttons())
        assertEquals(Formula(MathSamples.longDisplay.tex, display = true), formulas.first())
        compose.onAllNodesWithContentDescription(OPEN)[2].performClick()
        assertEquals(listOf(Formula(MathSamples.wideInline.tex, display = false)), opened)
    }

    @Test
    fun theViewerSizesItsPageToTheFormulaAndDrawsItFittedAndZoomed() {
        val zoom = ZoomState()
        compose.setContent {
            // Light, whatever the device is set to: ink() looks for dark pixels on a light surface.
            MnemoTheme(darkTheme = false) {
                CompositionLocalProvider(LocalMathRenderer provides KatexMathRenderer) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                        Box(Modifier.size(400.dp, 600.dp).testTag(VIEWER)) {
                            FormulaViewerContent(Formula(MathSamples.longDisplay.tex, display = true), onDismiss = {}, zoom = zoom)
                        }
                    }
                }
            }
        }
        compose.waitUntil(20_000) { (webView()?.width ?: 0) > 400 * density }
        Thread.sleep(1_000) // the fonts
        compose.waitForIdle()
        val view = webView()!!
        Log.i(TAG, "viewer page ${view.width / density} x ${view.height / density} dp")
        // As wide as the formula at the viewer's size, much wider than the window, and one line high.
        assertTrue("the page is ${view.width / density} dp wide", view.width > 600 * density)
        assertTrue("the page is ${view.height / density} dp high", view.height in (30 * density).toInt()..(120 * density).toInt())

        val fitted = ink()
        assertTrue("the fitted formula spans ${fitted.width()} of ${400 * density} px", fitted.width() > 300 * density)

        compose.runOnIdle { zoom.zoom(4f) }
        compose.waitForIdle()
        Thread.sleep(1_000)
        val zoomed = ink()
        Log.i(TAG, "ink fitted=$fitted zoomed=$zoomed")
        assertTrue("zoomed in, the formula is taller: $fitted, then $zoomed", zoomed.height() > fitted.height() * 3)
    }

    private fun buttons() = compose.onAllNodesWithContentDescription(OPEN).fetchSemanticsNodes().size

    /** Where the viewer's formula area has dark pixels (the formula), in the viewer's pixels. */
    private fun ink(): android.graphics.Rect {
        val bitmap = compose.onNodeWithTag(VIEWER).captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        // Below the top bar and the hint.
        val top = (120 * density).toInt()
        var left = bitmap.width
        var right = -1
        var up = bitmap.height
        var down = -1
        for (y in top until bitmap.height) for (x in 0 until bitmap.width) {
            val pixel = bitmap.getPixel(x, y)
            val luminance = (android.graphics.Color.red(pixel) + android.graphics.Color.green(pixel) + android.graphics.Color.blue(pixel)) / 3
            if (luminance < 100) {
                left = minOf(left, x); right = maxOf(right, x); up = minOf(up, y); down = maxOf(down, y)
            }
        }
        return android.graphics.Rect(left, up, right, down)
    }

    private fun webView(): WebView? {
        fun find(view: View): WebView? = when (view) {
            is WebView -> view
            is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
            else -> null
        }
        var found: WebView? = null
        compose.runOnUiThread { found = find(compose.activity.window.decorView) }
        return found
    }

    private companion object {
        const val TAG = "KatexFormulaViewerTest"
        const val OPEN = "Show formula full screen"
        const val VIEWER = "viewer"
    }
}
