package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.yahyafati.mnemo.core.designsystem.platform.LocalPlatformCapabilities
import com.yahyafati.mnemo.core.ui.keyboard.Shortcuts
import com.yahyafati.mnemo.core.ui.keyboard.does
import com.yahyafati.mnemo.core.ui.keyboard.previewShortcuts

/**
 * A field for card text (editing roadmap E6): the note editor's fields and Smart Extract's queue edit. The text stays
 * the Markdown of ADR 0002; the field highlights it ([MarkdownHighlight]: clozes, TeX, markers, media), keeps an undo
 * history ([TextFieldState.undoState], which [MarkdownToolbar] offers as buttons), continues a list on Enter, takes the
 * format keys ([Shortcuts.Bold], [Shortcuts.Italic], [Shortcuts.InlineMath], [Shortcuts.DisplayMath]) and, on a phone,
 * turns sentence capitalisation off where TeX or code is typed.
 *
 * While the field has the focus and its cursor is in a formula, a live preview of that formula ([FormulaPreview],
 * editing roadmap E7) shows under it, above [supportingText]; [formulaPreview] turns it off.
 *
 * [continueLists] is off for fields where every line is its own thing (a multiple choice card's wrong answers).
 */
@Composable
fun CardTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = LocalTextStyle.current,
    supportingText: String? = null,
    minLines: Int = 2,
    continueLists: Boolean = true,
    formulaPreview: Boolean = true,
    enabled: Boolean = true,
    shape: Shape = MaterialTheme.shapes.small,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val styles = rememberHighlightStyles()
    val highlight = remember(styles) { MarkdownHighlight(styles) }
    // A computer's keyboard capitalises nothing by itself, and changing the options restarts the input session.
    val phone = !LocalPlatformCapabilities.current.keyboardAndMouse
    val inTex by remember(state) { derivedStateOf { MarkdownEdits.isTexOrCode(state.text, state.selection.start) } }
    val formula by remember(state) { derivedStateOf { MarkdownEdits.formulaAt(state.text, state.selection.start) } }
    // The cursor stays where it was when the focus leaves: only the focused field shows its formula.
    var focused by remember { mutableStateOf(false) }
    val preview = formula?.takeIf { formulaPreview && focused && it.tex.isNotBlank() }
    OutlinedTextField(
        state = state,
        label = { Text(label) },
        // In the supporting text's slot, so the caller's modifier (focus, width) stays on the field itself.
        supportingText = if (preview == null && supportingText == null) {
            null
        } else {
            {
                Column {
                    if (preview != null) FormulaPreview(preview)
                    if (supportingText != null) Text(supportingText)
                }
            }
        },
        textStyle = textStyle,
        enabled = enabled,
        inputTransformation = if (continueLists) ListContinuation else null,
        outputTransformation = highlight,
        keyboardOptions = KeyboardOptions(
            capitalization = if (phone && inTex) KeyboardCapitalization.None else KeyboardCapitalization.Sentences,
        ),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = minLines),
        shape = shape,
        colors = colors,
        modifier = modifier
            .formatKeys(state)
            .onFocusChanged { focused = it.isFocused },
    )
}

/** The format keys of a card field, before the field sees them (the desktop types nothing for them, but a phone might). */
fun Modifier.formatKeys(state: TextFieldState): Modifier = previewShortcuts(
    Shortcuts.Bold does { state.applyEdit(MarkdownEdits::bold) },
    Shortcuts.Italic does { state.applyEdit(MarkdownEdits::italic) },
    Shortcuts.InlineMath does { state.applyEdit(MarkdownEdits::inlineMath) },
    Shortcuts.DisplayMath does { state.applyEdit(MarkdownEdits::displayMath) },
)

/**
 * A [TextFieldState] for a card text kept as a string elsewhere (Smart Extract's queue holds its cards' text in its UI
 * state): it starts from [value], reports each change to [onValueChange], and takes a new [value] that it didn't
 * produce itself (a regenerated card) as its text. The undo history lives as long as the state.
 */
@Composable
fun rememberCardTextState(value: String, onValueChange: (String) -> Unit): TextFieldState {
    val state = rememberTextFieldState(value)
    val latestValue by rememberUpdatedState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { if (it != latestValue) latestOnChange(it) }
    }
    LaunchedEffect(value) {
        if (value != state.text.toString()) state.setTextAndPlaceCursorAtEnd(value)
    }
    return state
}

/** Enter in a list item starts the next item; Enter on an empty item ends the list ([MarkdownEdits.continueList]). */
internal object ListContinuation : InputTransformation {
    @OptIn(ExperimentalFoundationApi::class) // the change list
    override fun TextFieldBuffer.transformInput() {
        if (changes.changeCount != 1) return
        val range = changes.getRange(0)
        if (range.length != 1 || asCharSequence()[range.start] != '\n') return
        val edit = MarkdownEdits.continueList(asCharSequence(), range.start) ?: return
        applyEdit(edit)
    }
}
