package com.yahyafati.mnemo.card

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Log
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewAssetLoader
import com.yahyafati.mnemo.core.ui.card.samples.MathSamples
import com.yahyafati.mnemo.core.ui.card.web.CardHtml
import com.yahyafati.mnemo.core.ui.card.web.CardHtmlStyle
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/**
 * Does the KaTeX page report a height that holds every formula (editing roadmap E0, problem 4)? Robolectric can't run
 * a WebView, so this is the device check: each of [MathSamples] is loaded the way `KatexMathRenderer` loads it
 * (`CardHtml.document`, the app's assets, a phone's text column), and the height the page sends through the bridge,
 * which becomes the WebView's height in Compose, is checked four ways:
 * - against the lowest formula's TeX box: KaTeX gives each formula `.katex-strut`s (`.strut` before KaTeX 0.18) exactly
 *   as tall as its box (height + depth);
 * - each display formula against its own box, which has `overflow-y: hidden`;
 * - against the ink: the view is given the reported height and drawn, and no dark pixel may touch its bottom edge;
 * - against the page itself: in a view of the reported height it must not scroll down, nor sideways in its column
 *   (since roadmap E2 an inline formula too wide for its line is a scrolling line of its own, `.katex.wide`).
 *
 * As found in E0 (ADR 0016, emulator Pixel Fold API 35): the first two passed with 0–4 px to spare; the ink check
 * failed on the answer's `\underbrace`, whose label is drawn below its TeX box, because the page left no room under
 * the last line, and the page scrolled by the last block's collapsed-out margin (7–8 px). Since roadmap E1 (the
 * `#content` rules in `CardHtml`) all four pass, with at least 10 device pixels under the lowest ink.
 *
 * `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.yahyafati.mnemo.card.KatexHeightTest`
 * Every measurement is also logged under the tag `KatexHeightTest` (`adb logcat -s KatexHeightTest`), and the
 * pictures are kept on the device while the app is installed (see [inkMargin]).
 */
@RunWith(AndroidJUnit4::class)
class KatexHeightTest {
    @get:Rule
    val activity = ActivityScenarioRule(ComponentActivity::class.java)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private class Measurement(
        val reported: Int,
        val formulaBottom: Double,
        /**
         * How far each display formula, or inline formula laid out as one (`.katex.wide`, since E2), reaches outside its
         * own (clipping) box, in CSS pixels; empty if none does.
         */
        val displayOverflow: List<Double>,
        /** Display formulas wider than the column (they scroll sideways). */
        val wideDisplays: Int,
        /** The document's own size (CSS px): wider than the column means the page scrolls sideways. */
        val scrollHeight: Int,
        val scrollWidth: Int,
        /** How far the page scrolls down inside a view of the reported height, in CSS px (0 = it doesn't). */
        val scrolls: Double,
        /** Rows of the view, at the reported height, from the lowest drawn pixel to the bottom edge (0 = ink touches it). */
        val inkMargin: Int,
    ) {
        val cut get() = formulaBottom - reported
        override fun toString() =
            "reported=$reported formulaBottom=${"%.1f".format(formulaBottom)} displayOverflow=$displayOverflow " +
                "wideDisplays=$wideDisplays scroll=${scrollWidth}x$scrollHeight scrolls=$scrolls inkMargin=$inkMargin"
    }

    @Test
    fun theReportedHeightHoldsEveryFormulaOnThePrompt() = checkAll(PROMPT, "prompt")

    @Test
    fun theReportedHeightHoldsEveryFormulaOnTheAnswer() = checkAll(ANSWER, "answer")

    private fun checkAll(style: CardHtmlStyle, side: String) {
        val failures = MathSamples.all.mapNotNull { sample ->
            val m = measure(sample.card, style, "${side}_${sample.id}")
            Log.i(TAG, "$side ${sample.id}: $m")
            buildList {
                if (m.inkMargin == 0) add("${sample.id}: drawn at the reported height, the formula touches the bottom edge")
                if (m.scrolls > 0.5) add("${sample.id}: the page scrolls ${m.scrolls} px down inside its view of ${m.reported} px")
                if (m.scrollWidth > COLUMN_DP + SIDEWAYS_SLACK) add("${sample.id}: the page is ${m.scrollWidth} px wide, so it scrolls sideways in a column of $COLUMN_DP")
                if (m.cut > 0.5) add("${sample.id}: the page reports ${m.reported} px but the formula ends at ${"%.1f".format(m.formulaBottom)} px")
                m.displayOverflow.forEach { add("${sample.id}: a display formula reaches ${"%.1f".format(it)} px outside its box") }
            }.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }
        assertTrue("On the $side:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun measure(markdown: String, style: CardHtmlStyle, name: String): Measurement {
        val reported = AtomicInteger(-1)
        val loaded = CountDownLatch(1)
        val view = AtomicReference<WebView>()
        activity.scenario.onActivity { activity ->
            val loader = WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(activity))
                .build()
            // As cardWebView in KatexMathRenderer, without the media folder (the samples have no images).
            val webView = WebView(activity).apply {
                isVerticalScrollBarEnabled = false
                settings.javaScriptEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.blockNetworkLoads = true
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                        loader.shouldInterceptRequest(request.url)

                    override fun onPageFinished(view: WebView, url: String) = loaded.countDown()
                }
                addJavascriptInterface(Bridge { reported.set(it) }, CardHtml.BRIDGE)
            }
            val widthPx = (COLUMN_DP * activity.resources.displayMetrics.density).roundToInt()
            activity.setContentView(FrameLayout(activity).apply { addView(webView, FrameLayout.LayoutParams(widthPx, ViewGroup.LayoutParams.MATCH_PARENT)) })
            webView.loadDataWithBaseURL(CardHtml.ORIGIN + "/", CardHtml.document(markdown, null, true, style), "text/html", "utf-8", null)
            view.set(webView)
        }
        assertTrue("the page didn't load", loaded.await(20, TimeUnit.SECONDS))

        // Wait until KaTeX has drawn, the fonts are in and two readings a moment apart agree.
        var last: JSONObject? = null
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(250)
            val now = JSONObject(evaluate(view.get(), MEASURE))
            val settled = now.getString("fonts") == "loaded" && now.getInt("katex") > 0 &&
                last?.toString() == now.toString() && reported.get() == now.getInt("height")
            if (settled) {
                val overflow = now.getJSONArray("overflow")
                val ink = inkMargin(view.get(), reported.get(), name)
                // Now that the view is as tall as the reported height: how big is the document inside it?
                val atHeight = JSONObject(evaluate(view.get(), MEASURE))
                return Measurement(
                    reported = reported.get(),
                    formulaBottom = now.getDouble("bottom"),
                    displayOverflow = List(overflow.length()) { overflow.getDouble(it) },
                    wideDisplays = now.getInt("wide"),
                    scrollHeight = atHeight.getInt("scrollHeight"),
                    scrollWidth = atHeight.getInt("scrollWidth"),
                    scrolls = atHeight.getDouble("scrolls"),
                    inkMargin = ink,
                )
            }
            last = now
        }
        error("the page never settled: last reading $last, bridge ${reported.get()}")
    }

    /**
     * Gives the view the reported height, as `KatexMathRenderer` does, draws it on white and returns how many rows
     * lie between the lowest dark pixel and the bottom edge. The picture is kept in the app's external files
     * (`katex/<side>_<sample>.png`) to look at: `adb pull /sdcard/Android/data/com.yahyafati.mnemo/files/katex`.
     */
    private fun inkMargin(view: WebView, heightCss: Int, name: String): Int {
        val density = instrumentation.targetContext.resources.displayMetrics.density
        val heightPx = (heightCss * density).roundToInt()
        instrumentation.runOnMainSync {
            view.setBackgroundColor(Color.WHITE)
            view.layoutParams = view.layoutParams.apply { height = heightPx }
        }
        Thread.sleep(500)
        val bitmap = Bitmap.createBitmap(view.width, heightPx, Bitmap.Config.ARGB_8888)
        instrumentation.runOnMainSync { view.draw(Canvas(bitmap)) }
        File(instrumentation.targetContext.getExternalFilesDir("katex"), "$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val row = IntArray(bitmap.width)
        var lowest = -1
        for (y in bitmap.height - 1 downTo 0) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            if (row.any { Color.red(it) < 160 && Color.green(it) < 160 && Color.blue(it) < 160 }) {
                lowest = y
                break
            }
        }
        val height = bitmap.height
        bitmap.recycle()
        return height - 1 - lowest
    }

    private fun evaluate(view: WebView, script: String): String {
        val result = AtomicReference<String>()
        val done = CountDownLatch(1)
        instrumentation.runOnMainSync { view.evaluateJavascript(script) { result.set(it); done.countDown() } }
        assertTrue(done.await(5, TimeUnit.SECONDS))
        // evaluateJavascript returns the string as a JSON string literal.
        return JSONObject("{\"v\":${result.get()}}").getString("v")
    }

    private class Bridge(private val onHeight: (Int) -> Unit) {
        @JavascriptInterface
        fun onHeight(height: Int) = onHeight.invoke(height)
    }

    private companion object {
        const val TAG = "KatexHeightTest"

        /** A phone's card text column: a 412 dp screen less the screen's and the card's padding. */
        const val COLUMN_DP = 330

        /**
         * How much wider than the column the page may be. The answer's `\underbrace` sample reaches 2 px past it (a
         * box KaTeX positions, not a formula cut off); what E2 fixed was a page wider by a whole formula.
         */
        const val SIDEWAYS_SLACK = 4

        // The two styles CardFace gives MathText: the prompt (studyPromptCompact, serif) and the answer (bodyLarge).
        val PROMPT = style(fontSizePx = 22f, lineHeightPx = 30f, serif = true)
        val ANSWER = style(fontSizePx = 18f, lineHeightPx = 28f, serif = false)

        fun style(fontSizePx: Float, lineHeightPx: Float, serif: Boolean) = CardHtmlStyle(
            text = "black", muted = "gray", link = "blue", code = "#eee",
            clozeHidden = "blue", clozeHiddenBackground = "#eef", clozeRevealed = "green", clozeRevealedBackground = "#efe",
            fontSizePx = fontSizePx, lineHeightPx = lineHeightPx, serif = serif,
        )

        /** What `report()` measures, and where the formulas end, relative to the top of `#content`. */
        val MEASURE = """
            (function () {
              var c = document.getElementById('content');
              var top = c.getBoundingClientRect().top;
              var bottom = 0;
              c.querySelectorAll('.katex .katex-strut').forEach(function (s) {
                var r = s.getBoundingClientRect();
                if (r.height > 0) bottom = Math.max(bottom, r.bottom - top);
              });
              var overflow = [], wide = 0;
              c.querySelectorAll('.katex-display, .katex.wide').forEach(function (d) {
                var box = d.getBoundingClientRect();
                if (d.scrollWidth > d.clientWidth) wide++;
                d.querySelectorAll('.katex-strut').forEach(function (s) {
                  var r = s.getBoundingClientRect();
                  var out = Math.max(r.bottom - box.bottom, box.top - r.top);
                  if (out > 0.5) overflow.push(out);
                });
              });
              var scroller = document.scrollingElement;
              scroller.scrollTop = 100000;
              var scrolls = scroller.scrollTop;
              scroller.scrollTop = 0;
              return JSON.stringify({
                fonts: document.fonts.status,
                katex: c.querySelectorAll('.katex').length,
                height: Math.ceil(c.getBoundingClientRect().height),
                bottom: bottom, overflow: overflow, wide: wide,
                scrolls: scrolls,
                scrollHeight: document.documentElement.scrollHeight,
                scrollWidth: document.documentElement.scrollWidth
              });
            })()
        """.trimIndent()
    }
}
