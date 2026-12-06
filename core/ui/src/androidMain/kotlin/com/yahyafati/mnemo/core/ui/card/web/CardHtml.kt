package com.yahyafati.mnemo.core.ui.card.web

import com.yahyafati.mnemo.core.model.MediaRef
import com.yahyafati.mnemo.core.model.markdown.MarkdownHtml
import com.yahyafati.mnemo.core.model.markdown.MarkdownHtml.ClozeMode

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
 */
object CardHtml {
    const val ORIGIN = "https://appassets.androidplatform.net"
    const val BRIDGE = "MnemoCard"

    /** How wide the fade is at the edge of a formula that has more to show, in CSS pixels. */
    private const val FADE_PX = 24

    /**
     * Where the design system's fonts are, among the app's assets: Compose Multiplatform packages
     * `composeResources/<package of Res>/font/…` (the page reads the same files the text does).
     */
    const val FONTS = "$ORIGIN/assets/composeResources/com.yahyafati.mnemo.core.designsystem.resources/font"

    fun document(markdown: String, clozeOrdinal: Int?, revealed: Boolean, style: CardHtmlStyle): String {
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
            function relayout() { markWide(); report(); }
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
}
