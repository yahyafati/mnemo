package com.yahyafati.mnemo.core.ui.card.samples

/**
 * Formulas that are hard to lay out (editing roadmap E0, ADR 0016): tall ones, deep ones, a descender, and ones
 * wider than a phone. Every platform's math renderer is checked against the same list: the desktop's screenshots
 * (`DesktopMathSamplesScreenshotTest`, `card_math_samples_*`) and the Android WebView's height check
 * (`app/src/androidTest/.../KatexHeightTest`, which compiles this file from here; keep it free of dependencies).
 *
 * Each sample's [card] puts the formula twice: inside a sentence with text after it, and as the very end of the
 * card, where a renderer that doesn't count the formula's depth cuts its bottom off.
 */
object MathSamples {
    class Sample(
        /** Names the screenshot (`card_math_samples_<id>`) and the failure message. */
        val id: String,
        /** The formula's TeX, without delimiters. */
        val tex: String,
        /** Display math (`\[…\]`), else inline (`\(…\)`). */
        val display: Boolean = false,
    ) {
        private val formula get() = if (display) "\\[$tex\\]" else "\\($tex\\)"

        /** Card text with the formula in the middle of a paragraph and again as the card's last line. */
        val card: String
            get() = if (display) {
                "Here it is on a line of its own:\n\n$formula\n\nThe text goes on below it.\n\nAnd at the end of the card:\n\n$formula"
            } else {
                "Here it is in a sentence: $formula, and the text goes on after it on the same line and wraps " +
                    "onto the next one.\n\nAt the end of the card: $formula"
            }

        override fun toString() = id
    }

    /** `\frac` at the end of a line, with the next line right under it. */
    val fractionAtLineEnd = Sample("fraction_line_end", "\\frac{a}{b}")
    val integral = Sample("integral", "\\int_a^b f(x)\\,dx")
    val sum = Sample("sum", "\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}")
    val product = Sample("product", "\\prod_{k=1}^{n} k = n!")
    val matrix = Sample("pmatrix", "\\begin{pmatrix} a & b \\\\ c & d \\\\ e & f \\end{pmatrix}", display = true)
    val underbrace = Sample("underbrace", "\\underbrace{1 + 2 + \\cdots + n}_{n \\text{ terms}}")
    val nestedRoot = Sample("sqrt_fraction", "\\sqrt{\\frac{a^2 + b^2}{c^2 + d^2}}")

    /** A plain letter with a descender and a subscript: the smallest depth that still gets cut. */
    val descender = Sample("descender", "g_y")

    /** Wider than a phone's card (about 330 dp of text column). */
    val longDisplay = Sample(
        "long_display",
        "f(x) = a_0 + a_1 x + a_2 x^2 + a_3 x^3 + a_4 x^4 + a_5 x^5 + a_6 x^6 + a_7 x^7 + a_8 x^8 + a_9 x^9 + a_{10} x^{10}",
        display = true,
    )

    /**
     * An inline formula that can't fit on one line of a phone's card. KaTeX breaks it after its operators, so on Android
     * it wraps; the desktop draws it as one picture, wider than the card.
     */
    val longInline = Sample(
        "long_inline",
        "\\left(\\sum_{k=0}^{n} \\binom{n}{k} x^k y^{n-k}\\right) = (x + y)^n = x^n + n x^{n-1} y + \\frac{n(n-1)}{2} x^{n-2} y^2 + \\cdots + y^n",
    )

    /**
     * An inline formula with a piece wider than a phone's card that KaTeX can't break (one `\underbrace`): before
     * roadmap E2 it made the whole Android page scroll sideways; since E2 it is a scrolling line of its own.
     */
    val wideInline = Sample(
        "wide_inline",
        "\\underbrace{a_0 + a_1 x + a_2 x^2 + a_3 x^3 + a_4 x^4 + a_5 x^5 + a_6 x^6 + a_7 x^7}_{\\text{eight terms}}",
    )

    val all: List<Sample> = listOf(
        fractionAtLineEnd, integral, sum, product, matrix, underbrace, nestedRoot, descender, longDisplay, longInline, wideInline,
    )
}
