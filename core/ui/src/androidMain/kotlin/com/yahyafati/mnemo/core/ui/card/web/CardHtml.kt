package com.yahyafati.mnemo.core.ui.card.web

import com.yahyafati.mnemo.core.model.MediaRef
import com.yahyafati.mnemo.core.model.markdown.MarkdownHtml
import com.yahyafati.mnemo.core.model.markdown.MarkdownHtml.ClozeMode
import com.yahyafati.mnemo.core.ui.card.LongFormulas
import org.json.JSONObject

/** Colors and type for the math renderer, taken from the Compose theme. CSS color strings. */
data class CardHtmlStyle(
    val text: String,
    val muted: String,
    val link: String,
    val code: String,
    val clozeHidden: String,
    val clozeHiddenBackground: String,
    val clozeRevealed: String,
    val clozeRevealedBackground: String,
    val fontSizePx: Float,
    val lineHeightPx: Float,
    val serif: Boolean,
)

/**
 * The HTML document for one side of a card that contains math (ADR 0004). Everything is served
 * from the app ([ORIGIN]): KaTeX and the fonts from assets, images from media storage;
 * nothing is fetched from the network.
 *
 * For cloze cards the question is rendered twice, hidden and revealed, and the renderer toggles
 * between them with a class on `<body>`, so revealing doesn't reload the page.
 *
 * The page reports the height of `#content`, which becomes the view's height, so `#content` must hold all that is
 * drawn and no more (editing roadmap E1, ADR 0016): it is a block formatting context (`flow-root`), so no margin
 * collapses out of it, its last block has no bottom margin, its bottom padding leaves room for ink KaTeX draws a
 * little below a formula's box (an `\underbrace` label), and `overflow-y: clip` keeps KaTeX's invisible positioning
 * boxes from making the page taller than its view, where it would scroll by a few pixels. `KatexHeightTest`
 * (`app/src/androidTest`) checks all three on a device.
 *
 * What scrolls sideways (editing roadmap E2, ADR 0016): a display formula, a code block, and an inline formula with a
 * piece KaTeX can't break that is wider than its line, which `markWide` makes a scrolling line of its own (`.wide`).
 * The page sends their rectangles (CSS pixels from the view's top left, which are dp) to `onScrollers` whenever they
 * change, so the card doesn't take a sideways drag that starts on one, and fades the side of each that has more.
 *
 * Long formulas (editing roadmap E3, ADR 0016): with `formulaButtons`, a display formula or a `.wide` one that scrolls
 * sideways or is taller than [LongFormulas.TALL] gets the class `long`, which keeps room at its end for the button that
 * opens it full screen (the view draws the button there), and the page sends `onFormulas` each one's rectangle, whether
 * it is display math, and its TeX (from the MathML annotation KaTeX writes next to the formula).
 */
object CardHtml {
    const val ORIGIN = "https://appassets.androidplatform.net"
    const val BRIDGE = "MnemoCard"

    /** How wide the fade is at the edge of a formula that has more to show, in CSS pixels. */
    private const val FADE_PX = 24

    /** The room a long formula keeps at its end for the button that opens it full screen, in CSS pixels (dp). */
    const val BUTTON_ROOM_PX = 40

    /**
     * Where the design system's fonts are, among the app's assets: Compose Multiplatform packages
     * `composeResources/<package of Res>/font/…` (the page reads the same files the text does).
     */
    const val FONTS = "$ORIGIN/assets/composeResources/com.yahyafati.mnemo.core.designsystem.resources/font"

    fun document(markdown: String, clozeOrdinal: Int?, revealed: Boolean, style: CardHtmlStyle, formulaButtons: Boolean = false): String {
        fun render(mode: ClozeMode) = MarkdownHtml.render(
            markdown,
            MarkdownHtml.Options(
                cloze = mode,
                imageSrc = { src -> MediaRef.hashOf(src)?.let { "$ORIGIN/media/$it" } },
                sound = { "<span class=\"sound\">&#128266;</span>" },
            ),
        )
        val body = if (clozeOrdinal == null) {
            render(ClozeMode.Show(ordinal = 0, revealed = true))
        } else {
            "<div class=\"when-hidden\">${render(ClozeMode.Show(clozeOrdinal, revealed = false))}</div>" +
                "<div class=\"when-revealed\">${render(ClozeMode.Show(clozeOrdinal, revealed = true))}</div>"
        }
        val font = if (style.serif) "Newsreader, serif" else "HankenGrotesk, sans-serif"
        return """
            <!DOCTYPE html>
            <html><head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <link rel="stylesheet" href="$ORIGIN/assets/katex/katex.min.css">
            <style>
            @font-face { font-family: Newsreader; src: url('$FONTS/newsreader.ttf'); }
            @font-face { font-family: HankenGrotesk; src: url('$FONTS/hanken_grotesk.ttf'); }
            @font-face { font-family: JetBrainsMono; src: url('$FONTS/jetbrains_mono.ttf'); }
            html, body { margin: 0; padding: 0; background: transparent; }
            #content { display: flow-root; padding-bottom: 4px; overflow-y: clip; }
            #content > :last-child, .when-hidden > :last-child, .when-revealed > :last-child { margin-bottom: 0; }
            body { color: ${style.text}; font-family: $font; font-size: ${style.fontSizePx}px;
                   line-height: ${style.lineHeightPx}px; overflow-wrap: anywhere; }
            body > *:first-child, .when-hidden > *:first-child, .when-revealed > *:first-child { margin-top: 0; }
            p, ul, ol, pre, blockquote, h1, h2, h3, h4, h5, h6 { margin: 0 0 8px 0; }
            a { color: ${style.link}; }
            code, pre { font-family: JetBrainsMono, monospace; font-size: 0.85em; background: ${style.code}; border-radius: 2px; }
            pre { padding: 12px; overflow-x: auto; }
            blockquote { color: ${style.muted}; border-left: 3px solid ${style.muted}; padding-left: 12px; }
            img { max-width: 100%; max-height: 320px; display: block; }
            .cloze { color: ${style.clozeHidden}; background: ${style.clozeHiddenBackground}; font-weight: 600; }
            .cloze.revealed { color: ${style.clozeRevealed}; background: ${style.clozeRevealedBackground}; }
            .katex-display { margin: 8px 0; overflow-x: auto; overflow-y: hidden; }
            .katex.wide { display: block; margin: 4px 0; padding-bottom: 4px; overflow-x: auto; overflow-y: hidden; white-space: nowrap; }
            .katex-display.long, .katex.wide.long { margin-right: ${BUTTON_ROOM_PX}px; }
            .more-right { -webkit-mask-image: linear-gradient(to right, #000 calc(100% - ${FADE_PX}px), transparent);
                          mask-image: linear-gradient(to right, #000 calc(100% - ${FADE_PX}px), transparent); }
            .more-left { -webkit-mask-image: linear-gradient(to left, #000 calc(100% - ${FADE_PX}px), transparent);
                         mask-image: linear-gradient(to left, #000 calc(100% - ${FADE_PX}px), transparent); }
            .more-left.more-right {
              -webkit-mask-image: linear-gradient(to right, transparent, #000 ${FADE_PX}px, #000 calc(100% - ${FADE_PX}px), transparent);
              mask-image: linear-gradient(to right, transparent, #000 ${FADE_PX}px, #000 calc(100% - ${FADE_PX}px), transparent); }
            body.revealed .when-hidden, body:not(.revealed) .when-revealed { display: none; }
            </style>
            </head>
            <body class="${if (revealed) "revealed" else ""}">
            <div id="content">$body</div>
            <script src="$ORIGIN/assets/katex/katex.min.js"></script>
            <script src="$ORIGIN/assets/katex/auto-render.min.js"></script>
            <script>
            var content = document.getElementById('content');
            var sentScrollers = '';
            var sentFormulas = '';
            function report() {
              $BRIDGE.onHeight(Math.ceil(content.getBoundingClientRect().height));
              var rects = [];
              content.querySelectorAll('.katex-display, .katex.wide, pre').forEach(function (el) {
                fade(el);
                var r = el.getBoundingClientRect();
                if (el.scrollWidth > el.clientWidth + 1 && r.width > 0 && r.height > 0) rects.push([r.left, r.top, r.right, r.bottom]);
              });
              var json = JSON.stringify(rects);
              if (json !== sentScrollers && $BRIDGE.onScrollers) { sentScrollers = json; $BRIDGE.onScrollers(json); }
              var formulas = [];
              content.querySelectorAll('.long').forEach(function (el) {
                var r = el.getBoundingClientRect();
                if (r.width <= 0 || r.height <= 0) return;
                var tex = el.querySelector('annotation[encoding="application/x-tex"]');
                formulas.push([r.left, r.top, r.right, r.bottom, el.classList.contains('katex-display'), tex ? tex.textContent : '']);
              });
              json = JSON.stringify(formulas);
              if (json !== sentFormulas && $BRIDGE.onFormulas) { sentFormulas = json; $BRIDGE.onFormulas(json); }
            }
            function fade(el) {
              var more = el.scrollWidth - el.clientWidth;
              el.classList.toggle('more-left', more > 1 && el.scrollLeft > 1);
              el.classList.toggle('more-right', more > 1 && el.scrollLeft < more - 1);
            }
            function blockOf(el) {
              var b = el.parentElement;
              while (b && b !== content && getComputedStyle(b).display.indexOf('inline') === 0) b = b.parentElement;
              return b;
            }
            function markWide() {
              content.querySelectorAll('.katex').forEach(function (k) {
                if (k.closest('.katex-display')) return;
                var block = blockOf(k);
                if (!block) return;
                var cs = getComputedStyle(block);
                var room = block.clientWidth - parseFloat(cs.paddingLeft) - parseFloat(cs.paddingRight);
                if (room <= 0) return;
                var widest = 0;
                k.querySelectorAll('.katex-html > .katex-base, .katex-html > .base').forEach(function (b) { widest = Math.max(widest, b.getBoundingClientRect().width); });
                k.classList.toggle('wide', widest > room + 0.5);
              });
            }
            function markLong() {
              if (!$formulaButtons) return;
              content.querySelectorAll('.katex-display, .katex.wide').forEach(function (el) {
                el.classList.remove('long');
                var r = el.getBoundingClientRect();
                el.classList.toggle('long', r.width > 0 && (el.scrollWidth > el.clientWidth + 1 || r.height > ${LongFormulas.TALL.value}));
              });
              content.querySelectorAll('.katex.long:not(.wide)').forEach(function (k) { k.classList.remove('long'); });
            }
            function relayout() { markWide(); markLong(); report(); }
            function setRevealed(r) { document.body.classList.toggle('revealed', r); relayout(); }
            try {
              renderMathInElement(content, {
                delimiters: [{left: '\\[', right: '\\]', display: true}, {left: '\\(', right: '\\)', display: false}],
                throwOnError: false
              });
            } catch (e) {}
            document.addEventListener('scroll', function (e) { if (e.target.classList) fade(e.target); }, true);
            new ResizeObserver(report).observe(content);
            window.addEventListener('resize', relayout);
            document.fonts.ready.then(relayout);
            relayout();
            </script>
            </body></html>
        """.trimIndent()
    }

    /**
     * The page of the full-screen formula viewer (editing roadmap E3, ADR 0016): [tex] alone, as wide as it is (nothing
     * wraps), with a margin for ink drawn outside KaTeX's box. It sends `onSize` its width and height in CSS pixels (dp),
     * which become the view's size; the viewer zooms the view, not the page.
     */
    fun formula(tex: String, display: Boolean, style: CardHtmlStyle): String {
        val font = if (style.serif) "Newsreader, serif" else "HankenGrotesk, sans-serif"
        return """
            <!DOCTYPE html>
            <html><head>
            <meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <link rel="stylesheet" href="$ORIGIN/assets/katex/katex.min.css">
            <style>
            @font-face { font-family: Newsreader; src: url('$FONTS/newsreader.ttf'); }
            @font-face { font-family: HankenGrotesk; src: url('$FONTS/hanken_grotesk.ttf'); }
            html, body { margin: 0; padding: 0; background: transparent; overflow: hidden; }
            body { color: ${style.text}; font-family: $font; font-size: ${style.fontSizePx}px; }
            #formula { display: inline-block; width: max-content; padding: ${FORMULA_MARGIN_PX}px; white-space: nowrap; }
            #formula .katex-display { margin: 0; }
            </style>
            </head>
            <body>
            <div id="formula"></div>
            <script src="$ORIGIN/assets/katex/katex.min.js"></script>
            <script>
            var formula = document.getElementById('formula');
            var sent = '';
            function report() {
              var r = formula.getBoundingClientRect();
              var size = Math.ceil(r.width) + ',' + Math.ceil(r.height);
              if (size !== sent) { sent = size; $BRIDGE.onSize(Math.ceil(r.width), Math.ceil(r.height)); }
            }
            try {
              katex.render(${JSONObject.quote(tex)}, formula, { displayMode: $display, throwOnError: false });
            } catch (e) { formula.textContent = ${JSONObject.quote(tex)}; }
            new ResizeObserver(report).observe(formula);
            document.fonts.ready.then(report);
            report();
            </script>
            </body></html>
        """.trimIndent()
    }

    /** Room around a formula in the viewer's page, for ink KaTeX draws outside its box, in CSS pixels. */
    private const val FORMULA_MARGIN_PX = 12
}
