package com.yahyafati.mnemo.core.ui.card.web.android

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.yahyafati.mnemo.core.model.MediaRef
import com.yahyafati.mnemo.core.ui.card.Formula
import com.yahyafati.mnemo.core.ui.card.FormulaButton
import com.yahyafati.mnemo.core.ui.card.LocalLongFormulas
import com.yahyafati.mnemo.core.ui.card.LongFormulas
import com.yahyafati.mnemo.core.ui.card.longFormulas
import com.yahyafati.mnemo.core.ui.card.swipeExclusion
import com.yahyafati.mnemo.core.ui.card.web.CardHtml
import com.yahyafati.mnemo.core.ui.card.web.CardHtmlStyle
import com.yahyafati.mnemo.core.ui.card.web.MathRenderer
import org.json.JSONArray
import java.io.File
import kotlin.math.abs

/**
 * Card math rendered by KaTeX in a WebView (ADR 0004). Only such cards pay for a WebView; the rest
 * render natively. The view sizes itself to its content, and revealing a cloze toggles the page
 * instead of reloading it.
 *
 * A formula or code block wider than the card scrolls sideways inside the page (editing roadmap E2, ADR 0016). The
 * page reports where they are; the view registers them with the card ([swipeExclusion]), so the card doesn't start a
 * swipe there, and [SidewaysDragClaim] keeps such a drag for the view once it is clearly sideways, so the card neither
 * scrolls nor flips when the finger lifts.
 *
 * On a card that has a formula viewer ([LocalLongFormulas], editing roadmap E3), the page keeps room at the end of each
 * long formula and reports them; the view registers them and draws a [FormulaButton] in that room. The button is a
 * Compose button over the page: a tap on the page itself reaches the card and flips it.
 */
object KatexMathRenderer : MathRenderer {
    @Composable
    override fun Render(
        markdown: String,
        style: TextStyle,
        serif: Boolean,
        modifier: Modifier,
        clozeOrdinal: Int?,
        revealed: Boolean,
    ) {
        val colors = MaterialTheme.colorScheme
        var heightPx by remember { mutableIntStateOf(0) }
        // In the view's pixels.
        var scrollers by remember { mutableStateOf(emptyList<Rect>()) }
        // In CSS pixels, which are dp.
        var formulas by remember { mutableStateOf(emptyList<LongFormulas.Placed>()) }
        val density = LocalDensity.current.density
        val buttons = LocalLongFormulas.current != null
        val cssStyle = remember(colors, style, serif) { cssStyle(colors, style, serif) }
        // The document doesn't depend on `revealed`, so revealing never reloads it.
        val html = remember(markdown, clozeOrdinal, cssStyle, buttons) { CardHtml.document(markdown, clozeOrdinal, revealed, cssStyle, buttons) }
        val registered = remember(formulas, density) { formulas.map { it.copy(rect = it.rect?.times(density)) } }
        Box(modifier.fillMaxWidth()) {
            AndroidView(
                factory = { context ->
                    cardWebView(
                        context,
                        onHeight = { heightPx = it },
                        onFormulas = { formulas = it },
                    ) { rects ->
                        scrollers = rects.map { it.times(density) }
                        scrollers
                    }
                },
                update = { view ->
                    if (view.tag != html) {
                        view.tag = html
                        view.loadDataWithBaseURL(CardHtml.ORIGIN + "/", html, "text/html", "utf-8", null)
                    } else {
                        view.evaluateJavascript("setRevealed($revealed)", null)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heightPx.dp)
                    .swipeExclusion(enabled = scrollers.isNotEmpty(), rects = scrollers)
                    .longFormulas(registered),
            )
            // In the room the page keeps at the end of each long formula.
            formulas.forEach { placed ->
                val rect = placed.rect ?: return@forEach
                FormulaButton(
                    formula = placed.formula,
                    modifier = Modifier.offset((rect.right + BUTTON_GAP).dp, rect.top.dp),
                )
            }
        }
    }

    /** One formula in a WebView of its own, sized to the formula (the full-screen viewer zooms the view). */
    @Composable
    override fun RenderFormula(tex: String, display: Boolean, style: TextStyle, color: Color, modifier: Modifier) {
        val colors = MaterialTheme.colorScheme
        // CSS pixels, which are dp; zero until the page has measured the formula.
        var size by remember { mutableStateOf(IntSize.Zero) }
        val cssStyle = remember(colors, style, color) { cssStyle(colors, style, serif = false).copy(text = color.css()) }
        val html = remember(tex, display, cssStyle) { CardHtml.formula(tex, display, cssStyle) }
        AndroidView(
            factory = { context ->
                formulaWebView(context) { width, height -> size = IntSize(width, height) }
            },
            update = { view ->
                if (view.tag != html) {
                    view.tag = html
                    view.loadDataWithBaseURL(CardHtml.ORIGIN + "/", html, "text/html", "utf-8", null)
                }
            },
            modifier = modifier
                .wrapContentSize(unbounded = true)
                // The page needs a view to lay out in before it can say how big the formula is.
                .size(size.width.coerceAtLeast(1).dp, size.height.coerceAtLeast(1).dp),
        )
    }
}

private fun Rect.times(factor: Float) = Rect(left * factor, top * factor, right * factor, bottom * factor)

/** Between the end of a long formula's box and its button, in dp (the page keeps [CardHtml.BUTTON_ROOM_PX] for both). */
private const val BUTTON_GAP = 2f

/**
 * Makes a WebView for a card. [onScrollers] gets the rectangles that scroll sideways, in CSS pixels, and returns them
 * in the view's own pixels; [onFormulas] gets the long formulas, in CSS pixels.
 */
@SuppressLint("ClickableViewAccessibility")
private fun cardWebView(
    context: Context,
    onHeight: (Int) -> Unit,
    onFormulas: (List<LongFormulas.Placed>) -> Unit,
    onScrollers: (List<Rect>) -> List<Rect>,
): WebView = mathWebView(context).apply {
    val claim = SidewaysDragClaim(ViewConfiguration.get(context).scaledTouchSlop)
    setOnTouchListener(claim)
    addJavascriptInterface(
        CardBridge(
            onHeight = { height -> post { onHeight(height) } },
            onScrollers = { rects -> post { claim.rects = onScrollers(rects).map { RectF(it.left, it.top, it.right, it.bottom) } } },
            onFormulas = { formulas -> post { onFormulas(formulas) } },
        ),
        CardHtml.BRIDGE,
    )
}

/**
 * Makes the WebView of the formula viewer. It takes no touches: the viewer's own gestures are drawn over it.
 * [onSize] gets the formula's size in CSS pixels.
 */
@SuppressLint("ClickableViewAccessibility")
private fun formulaWebView(context: Context, onSize: (Int, Int) -> Unit): WebView = mathWebView(context).apply {
    isHorizontalScrollBarEnabled = false
    setOnTouchListener { _, _ -> true }
    addJavascriptInterface(FormulaBridge { width, height -> post { onSize(width, height) } }, CardHtml.BRIDGE)
}

/** A WebView for KaTeX pages: assets and media from the app, no network, no navigation. */
@SuppressLint("SetJavaScriptEnabled")
private fun mathWebView(context: Context): WebView {
    val loader = WebViewAssetLoader.Builder()
        .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        .addPathHandler(
            "/media/",
            WebViewAssetLoader.InternalStoragePathHandler(context, File(context.filesDir, MediaRef.DIRECTORY)),
        )
        .build()
    return WebView(context).apply {
        setBackgroundColor(Color.Transparent.toArgb())
        isVerticalScrollBarEnabled = false
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        // Everything is served by the asset loader; cards never reach the network.
        settings.blockNetworkLoads = true
        webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            // Links on cards don't navigate the renderer away.
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true

            // A crashed or reclaimed renderer must not take the app down: drop this view (the math
            // stops showing on this card) and let the next card create a fresh one.
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
                return true
            }
        }
    }
}

/**
 * Receives from the page the rendered content height and the rectangles that scroll sideways (CSS pixels, which match
 * dp). Called on the WebView's JavaBridge thread.
 */
internal class CardBridge(
    private val onHeight: (Int) -> Unit,
    private val onScrollers: (List<Rect>) -> Unit,
    private val onFormulas: (List<LongFormulas.Placed>) -> Unit = {},
) {
    @JavascriptInterface
    fun onHeight(height: Int) = onHeight.invoke(height)

    /** [json] is `[[left, top, right, bottom], …]`. */
    @JavascriptInterface
    fun onScrollers(json: String) {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return
        onScrollers.invoke(
            List(array.length()) { i ->
                val r = array.getJSONArray(i)
                Rect(r.getDouble(0).toFloat(), r.getDouble(1).toFloat(), r.getDouble(2).toFloat(), r.getDouble(3).toFloat())
            },
        )
    }

    /** [json] is `[[left, top, right, bottom, display, tex], …]`, the long formulas (editing roadmap E3). */
    @JavascriptInterface
    fun onFormulas(json: String) {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return
        onFormulas.invoke(
            List(array.length()) { i ->
                val r = array.getJSONArray(i)
                LongFormulas.Placed(
                    formula = Formula(tex = r.getString(5), display = r.getBoolean(4)),
                    rect = Rect(r.getDouble(0).toFloat(), r.getDouble(1).toFloat(), r.getDouble(2).toFloat(), r.getDouble(3).toFloat()),
                )
            }.filter { it.formula.tex.isNotBlank() },
        )
    }
}

/** Receives from the viewer's page the formula's size in CSS pixels. Called on the WebView's JavaBridge thread. */
internal class FormulaBridge(private val onSize: (Int, Int) -> Unit) {
    @JavascriptInterface
    fun onSize(width: Int, height: Int) = onSize.invoke(width, height)
}

/**
 * Keeps a sideways drag that starts on one of [rects] (a formula that scrolls) for the WebView. Compose hands a touch to
 * an `AndroidView` without letting it keep it: the parents still see every move, and the card's `verticalScroll` or the
 * tap that flips it could take the drag. Once the finger has moved past the touch slop, more sideways than down, the
 * view asks its parents not to intercept, as a native scrolling view does, and Compose then consumes the rest of the
 * drag for it. Returns false, so the WebView still handles every event itself.
 */
private class SidewaysDragClaim(private val touchSlop: Int) : View.OnTouchListener {
    var rects: List<RectF> = emptyList()
    private var startX = 0f
    private var startY = 0f
    private var tracking = false

    override fun onTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = event.x
                startY = event.y
                tracking = rects.any { it.contains(event.x, event.y) }
            }
            MotionEvent.ACTION_MOVE -> if (tracking) {
                val dx = abs(event.x - startX)
                val dy = abs(event.y - startY)
                if (dx > touchSlop && dx > dy) {
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    tracking = false
                } else if (dy > touchSlop) {
                    tracking = false
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> tracking = false
        }
        return false
    }
}

private fun cssStyle(colors: ColorScheme, style: TextStyle, serif: Boolean) = CardHtmlStyle(
    text = colors.onSurface.css(),
    muted = colors.onSurfaceVariant.css(),
    link = colors.primary.css(),
    code = colors.surfaceContainerHigh.css(),
    clozeHidden = colors.primary.css(),
    clozeHiddenBackground = colors.primary.copy(alpha = 0.10f).css(),
    clozeRevealed = colors.secondary.css(),
    clozeRevealedBackground = colors.secondaryContainer.copy(alpha = 0.35f).css(),
    fontSizePx = style.fontSize.value,
    lineHeightPx = style.lineHeight.value.takeIf { !it.isNaN() } ?: (style.fontSize.value * 1.4f),
    serif = serif,
)

private fun Color.css(): String = "rgba(${(red * 255).toInt()}, ${(green * 255).toInt()}, ${(blue * 255).toInt()}, $alpha)"
