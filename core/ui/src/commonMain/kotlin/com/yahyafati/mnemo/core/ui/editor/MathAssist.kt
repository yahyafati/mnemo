package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.component.clickCursor
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.ui.card.web.LocalMathRenderer
import com.yahyafati.mnemo.core.ui.resources.Res
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_formula_preview
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_arrow
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_back
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_backslash
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_braces
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_capital
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_dot
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_fraction
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_greater_equal
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_greek
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_infinity
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_less_equal
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_not_equal
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_plus_minus
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_root
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_subscript
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_superscript
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbol_times
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_symbols
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The test tag of the math symbol row. */
const val MathSymbolRowTag = "mathSymbolRow"

/** The test tag of a card field's formula preview. */
const val FormulaPreviewTag = "formulaPreview"

/** A key of the symbol row: what it shows, the TeX it types ([MarkdownEdits.insertTex]) and what a screen reader says. */
internal class MathSymbol(val label: String, val tex: String, val description: StringResource)

/** A Greek letter of the symbol row's second page; a screen reader says its [name] ("Capital delta" for `\Delta`). */
internal class GreekLetter(val glyph: String, val name: String) {
    val tex get() = "\\$name"
    val capital get() = name.first().isUpperCase()
}

/**
 * The symbol row's keys (editing roadmap E7): what a phone keyboard hides on its second or third page and TeX needs
 * all the time, then the common operators. Greek letters are a second page.
 */
internal object MathSymbols {
    val main = listOf(
        MathSymbol("\\", "\\", Res.string.core_ui_editor_symbol_backslash),
        MathSymbol("{ }", "{}", Res.string.core_ui_editor_symbol_braces),
        MathSymbol("^", "^{}", Res.string.core_ui_editor_symbol_superscript),
        MathSymbol("_", "_{}", Res.string.core_ui_editor_symbol_subscript),
        MathSymbol("a/b", "\\frac{}{}", Res.string.core_ui_editor_symbol_fraction),
        MathSymbol("√", "\\sqrt{}", Res.string.core_ui_editor_symbol_root),
        MathSymbol("·", "\\cdot", Res.string.core_ui_editor_symbol_dot),
        MathSymbol("×", "\\times", Res.string.core_ui_editor_symbol_times),
        MathSymbol("±", "\\pm", Res.string.core_ui_editor_symbol_plus_minus),
        MathSymbol("≤", "\\le", Res.string.core_ui_editor_symbol_less_equal),
        MathSymbol("≥", "\\ge", Res.string.core_ui_editor_symbol_greater_equal),
        MathSymbol("≠", "\\ne", Res.string.core_ui_editor_symbol_not_equal),
        MathSymbol("∞", "\\infty", Res.string.core_ui_editor_symbol_infinity),
        MathSymbol("→", "\\to", Res.string.core_ui_editor_symbol_arrow),
    )

    val greek = listOf(
        GreekLetter("α", "alpha"), GreekLetter("β", "beta"), GreekLetter("γ", "gamma"), GreekLetter("δ", "delta"),
        GreekLetter("ε", "epsilon"), GreekLetter("θ", "theta"), GreekLetter("λ", "lambda"), GreekLetter("μ", "mu"),
        GreekLetter("π", "pi"), GreekLetter("σ", "sigma"), GreekLetter("φ", "phi"), GreekLetter("ω", "omega"),
        GreekLetter("Γ", "Gamma"), GreekLetter("Δ", "Delta"), GreekLetter("Θ", "Theta"), GreekLetter("Λ", "Lambda"),
        GreekLetter("Π", "Pi"), GreekLetter("Σ", "Sigma"), GreekLetter("Φ", "Phi"), GreekLetter("Ω", "Omega"),
    )
}

/**
 * The math symbol row (editing roadmap E7): `\`, braces, `^`, `_`, a fraction, a root and the common operators, and
 * the Greek letters on a second page. Each key types into [state] with [MarkdownEdits.insertTex], one step of undo, with
 * the cursor in the first empty brace. [MarkdownToolbar] shows it on a phone while the cursor is in a formula.
 *
 * Like the toolbar's buttons, the keys never take the focus: the field keeps its cursor and the phone its keyboard.
 */
@Composable
fun MathSymbolRow(state: TextFieldState, modifier: Modifier = Modifier) {
    var greek by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(Res.string.core_ui_editor_symbols)
    fun type(tex: String) = state.applyEdit { text, selection -> MarkdownEdits.insertTex(text, selection, tex) }
    Row(
        modifier = modifier
            .testTag(MathSymbolRowTag)
            .semantics {
                isTraversalGroup = true
                contentDescription = label
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The page switch stays put while the keys scroll, so it is always in a phone's view.
        if (greek) {
            SymbolKey("√±", stringResource(Res.string.core_ui_editor_symbol_back)) { greek = false }
        } else {
            SymbolKey("αβ", stringResource(Res.string.core_ui_editor_symbol_greek)) { greek = true }
        }
        VerticalDivider(Modifier.height(24.dp).padding(horizontal = 2.dp), color = MaterialTheme.colorScheme.outlineVariant)
        // Each page starts scrolled to its beginning.
        key(greek) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                if (greek) {
                    MathSymbols.greek.forEach { letter ->
                        val description = if (letter.capital) {
                            stringResource(Res.string.core_ui_editor_symbol_capital, letter.name.lowercase())
                        } else {
                            letter.name
                        }
                        SymbolKey(letter.glyph, description) { type(letter.tex) }
                    }
                } else {
                    MathSymbols.main.forEach { symbol ->
                        SymbolKey(symbol.label, stringResource(symbol.description)) { type(symbol.tex) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SymbolKey(label: String, description: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            // Before the clickable, whose focus target it governs: a tap must not take the focus from the field.
            .focusProperties { canFocus = false }
            .sizeIn(minWidth = 44.dp, minHeight = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(role = Role.Button, onClick = onClick)
            .clickCursor()
            .semantics { contentDescription = description }
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = MnemoTheme.fonts.jetBrainsMono),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * The live preview of the formula the cursor is in (editing roadmap E7), drawn by the platform's math renderer (KaTeX
 * on Android, JLaTeXMath on the desktop), so a TeX mistake shows while it is typed. A change shows once typing pauses
 * for [PREVIEW_DELAY_MS]: Android loads a page for every new formula. A formula wider than the field scrolls.
 */
@Composable
fun FormulaPreview(formula: Formula, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(formula.tex to formula.display) }
    LaunchedEffect(formula.tex, formula.display) {
        val next = formula.tex to formula.display
        if (next != shown) {
            delay(PREVIEW_DELAY_MS)
            shown = next
        }
    }
    val description = stringResource(Res.string.core_ui_editor_formula_preview)
    val renderer = LocalMathRenderer.current
    Box(
        modifier
            .testTag(FormulaPreviewTag)
            .semantics { contentDescription = description }
            .horizontalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
    ) {
        renderer.RenderFormula(
            tex = shown.first,
            display = shown.second,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier,
        )
    }
}

/** How long typing pauses before the formula preview shows the change. */
const val PREVIEW_DELAY_MS = 200L
