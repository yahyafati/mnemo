package com.yahyafati.mnemo.card

import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.ui.card.LocalSwipeExclusions
import com.yahyafati.mnemo.core.ui.card.SwipeExclusions
import com.yahyafati.mnemo.core.ui.card.horizontalSwipe
import com.yahyafati.mnemo.core.ui.card.samples.MathSamples
import com.yahyafati.mnemo.core.ui.card.web.android.KatexMathRenderer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

/**
 * Who gets a drag that starts on a formula wider than the card (editing roadmap E0–E2, problem 3)? The real
 * `KatexMathRenderer` sits in a card built the way the study screen builds one: the swipe (`horizontalSwipe`, as
 * `SwipeableCard` uses it, with the card's `SwipeExclusions`), a tap that flips the card (`FlashCard`'s `clickable`) and
 * a face that scrolls down (`verticalScroll`). Wanted, since E2:
 * - a sideways drag on a long display formula, or on a long inline formula (which the page makes a scrolling line of its
 *   own), scrolls the formula; the card doesn't move and doesn't flip when the finger lifts;
 * - a sideways drag on the text still swipes the card;
 * - a drag down that starts on a formula scrolls the card's face.
 *
 * As found in E0 (emulator Pixel Fold API 35, with the swipe detector of the time): the card moved 212 dp and the
 * formula 0.8 px. Every run logs what happened under the tag `KatexSwipeTest`.
 *
 * `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.yahyafati.mnemo.card.KatexSwipeTest`
 */
@RunWith(AndroidJUnit4::class)
class KatexSwipeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var cardMoved = 0f
    private var flips = 0
    private val face = ScrollState(0)
    private val density get() = compose.activity.resources.displayMetrics.density

    @Test
    fun aSidewaysDragOnAWideDisplayFormulaScrollsItInsteadOfTheCard() = dragSidewaysOn(DISPLAY)

    @Test
    fun aSidewaysDragOnAWideInlineFormulaScrollsItInsteadOfTheCard() = dragSidewaysOn(WIDE_INLINE)

    @Test
    fun aSidewaysDragOnTheTextStillSwipes() {
        show()
        val text = locate(FIRST_PARAGRAPH)
        val y = (text.top + text.bottom) / 2
        drag(Offset(text.right - 20 * density, y), Offset(text.right - 240 * density, y))
        Log.i(TAG, "text: cardMoved=${cardMoved / density} dp flips=$flips")
        assertTrue("the drag on the text moved the card by ${cardMoved / density} dp", abs(cardMoved) > 150 * density)
    }

    @Test
    fun aDragDownThatStartsOnAFormulaScrollsTheCard() {
        show()
        val formula = locate(DISPLAY)
        val x = (formula.left + formula.right) / 2
        val y = (formula.top + formula.bottom) / 2
        drag(Offset(x, y), Offset(x, y - 200 * density))
        Log.i(TAG, "down: faceScrolled=${face.value / density} dp cardMoved=${cardMoved / density} dp flips=$flips")
        assertTrue("the card's face scrolled by ${face.value / density} dp", face.value > 100 * density)
        assertTrue("the card moved by ${cardMoved / density} dp", abs(cardMoved) < 10 * density)
        assertEquals("the drag flipped the card", 0, flips)
    }

    private fun dragSidewaysOn(selector: String) {
        show()
        val formula = locate(selector)
        val y = (formula.top + formula.bottom) / 2
        val startX = formula.right - 40 * density
        drag(Offset(startX, y), Offset(startX - 220 * density, y))
        val scrolled = JSONObject(evaluate(webView()!!, measure(selector))).getDouble("scrollLeft")
        Log.i(TAG, "$selector: formula=$formula cardMoved=${cardMoved / density} dp formulaScrolled=$scrolled px flips=$flips")
        assertTrue(
            "the drag moved the card by ${cardMoved / density} dp and scrolled the formula by $scrolled px",
            scrolled > 50 && abs(cardMoved) < 10 * density,
        )
        assertEquals("lifting the finger flipped the card", 0, flips)
    }

    private fun show() {
        val exclusions = SwipeExclusions()
        compose.setContent {
            MnemoTheme {
                Box(
                    Modifier
                        .testTag(CARD)
                        .size(360.dp, 420.dp)
                        .horizontalSwipe(exclusions) { cardMoved += it },
                ) {
                    CompositionLocalProvider(LocalSwipeExclusions provides exclusions) {
                        Box(Modifier.fillMaxSize().clickable { flips++ }) {
                            Column(Modifier.verticalScroll(face)) {
                                KatexMathRenderer.Render(
                                    markdown = CARD_TEXT,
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
            }
        }
        compose.waitUntil(20_000) {
            val view = webView() ?: return@waitUntil false
            view.height > 0 && JSONObject(evaluate(view, measure(WIDE_INLINE))).getInt("count") > 0
        }
        Thread.sleep(1_000) // the fonts, the height and the scrolling rectangles that follow them
        compose.waitForIdle()
    }

    /** Where the first element matching [selector] is, in the card's pixels. */
    private fun locate(selector: String): android.graphics.RectF {
        val view = webView()!!
        val box = JSONObject(evaluate(view, measure(selector)))
        assertTrue("no $selector on the card", box.getInt("count") > 0)
        val inWindow = IntArray(2).also { location -> compose.runOnUiThread { view.getLocationInWindow(location) } }
        val card = compose.onNodeWithTag(CARD).fetchSemanticsNode().positionInWindow
        // CSS pixels are dp here (the page's viewport is the device width).
        fun x(css: Double) = (css * density).toFloat() + inWindow[0] - card.x
        fun y(css: Double) = (css * density).toFloat() + inWindow[1] - card.y
        return android.graphics.RectF(x(box.getDouble("left")), y(box.getDouble("top")), x(box.getDouble("right")), y(box.getDouble("bottom")))
    }

    private fun drag(from: Offset, to: Offset) {
        compose.onNodeWithTag(CARD).performTouchInput { swipe(start = from, end = to, durationMillis = 400) }
        compose.waitForIdle()
        Thread.sleep(500)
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

    private fun evaluate(view: WebView, script: String): String {
        val result = AtomicReference<String>()
        val done = CountDownLatch(1)
        compose.runOnUiThread { view.evaluateJavascript(script) { result.set(it); done.countDown() } }
        assertTrue(done.await(5, TimeUnit.SECONDS))
        return JSONObject("{\"v\":${result.get()}}").getString("v")
    }

    private companion object {
        const val TAG = "KatexSwipeTest"
        const val CARD = "card"
        const val DISPLAY = ".katex-display"
        const val WIDE_INLINE = ".katex.wide"
        const val FIRST_PARAGRAPH = "#content > p"

        /** A long display formula and a long inline one, and text enough for the card's face to scroll. */
        val CARD_TEXT = MathSamples.longDisplay.card + "\n\n" + MathSamples.wideInline.card + "\n\n" +
            List(12) { "More text, so that the card is taller than its view and scrolls down." }.joinToString("\n\n")

        /** The first element matching [selector]: its box in the WebView (CSS pixels) and how far it has scrolled. */
        fun measure(selector: String) = """
            (function () {
              var d = document.querySelector('$selector');
              if (!d) return JSON.stringify({count: 0});
              var r = d.getBoundingClientRect();
              return JSON.stringify({count: 1, top: r.top, bottom: r.bottom, left: r.left, right: r.right,
                scrollWidth: d.scrollWidth, clientWidth: d.clientWidth, scrollLeft: d.scrollLeft});
            })()
        """.trimIndent()
    }
}
