package com.yahyafati.mnemo.card

import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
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
import com.yahyafati.mnemo.core.ui.card.samples.MathSamples
import com.yahyafati.mnemo.core.ui.card.web.android.KatexMathRenderer
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Who gets a sideways drag that starts on a formula wider than the card (editing roadmap E0, problem 3)? The real
 * `KatexMathRenderer` sits inside a parent that detects horizontal drags the way `SwipeableCard` does; a finger drags
 * from the right part of the long display formula to the left. Wanted: the formula scrolls and the card doesn't
 * move. Fails until roadmap E2. Every run logs what happened under the tag `KatexSwipeTest`.
 *
 * `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.yahyafati.mnemo.card.KatexSwipeTest`
 */
@RunWith(AndroidJUnit4::class)
class KatexSwipeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun aSidewaysDragOnAWideFormulaScrollsItInsteadOfTheCard() {
        var cardMoved = 0f
        compose.setContent {
            MnemoTheme {
                Box(
                    Modifier
                        .testTag(CARD)
                        .pointerInput(Unit) {
                            // As SwipeableCard does it.
                            detectHorizontalDragGestures { change, amount ->
                                change.consume()
                                cardMoved += amount
                            }
                        },
                ) {
                    KatexMathRenderer.Render(
                        markdown = MathSamples.longDisplay.card,
                        style = TextStyle(fontSize = 18.sp, lineHeight = 28.sp),
                        serif = false,
                        modifier = Modifier.width(330.dp),
                        clozeOrdinal = null,
                        revealed = true,
                    )
                }
            }
        }
        compose.waitUntil(20_000) {
            val view = webView() ?: return@waitUntil false
            view.height > 0 && JSONObject(evaluate(view, FORMULA)).getInt("count") > 0
        }
        Thread.sleep(1_000) // the fonts, and the height that follows them
        val formula = JSONObject(evaluate(webView()!!, FORMULA))
        val density = compose.activity.resources.displayMetrics.density
        // CSS pixels are dp here (the page's viewport is the device width).
        val y = ((formula.getDouble("top") + formula.getDouble("bottom")) / 2 * density).toFloat()
        val startX = ((formula.getDouble("right") - 40) * density).toFloat()
        compose.onNodeWithTag(CARD).performTouchInput {
            swipe(start = Offset(startX, y), end = Offset(startX - 220 * density, y), durationMillis = 400)
        }
        compose.waitForIdle()
        Thread.sleep(500)
        val scrolled = JSONObject(evaluate(webView()!!, FORMULA)).getDouble("scrollLeft")
        Log.i(TAG, "formula=$formula cardMoved=${cardMoved / density} dp formulaScrolled=$scrolled px")
        assertTrue(
            "the drag moved the card by ${cardMoved / density} dp and scrolled the formula by $scrolled px",
            scrolled > 50 && kotlin.math.abs(cardMoved) < 10 * density,
        )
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

        /** The first display formula's box in the WebView (CSS pixels) and how far it has scrolled. */
        val FORMULA = """
            (function () {
              var d = document.querySelector('.katex-display');
              if (!d) return JSON.stringify({count: 0});
              var r = d.getBoundingClientRect();
              return JSON.stringify({count: 1, top: r.top, bottom: r.bottom, left: r.left, right: r.right,
                scrollWidth: d.scrollWidth, clientWidth: d.clientWidth, scrollLeft: d.scrollLeft});
            })()
        """.trimIndent()
    }
}
