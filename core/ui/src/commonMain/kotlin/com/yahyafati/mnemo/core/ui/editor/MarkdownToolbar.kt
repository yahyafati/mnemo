package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.component.MnemoIconButton
import com.yahyafati.mnemo.core.designsystem.icon.MnemoIcons
import com.yahyafati.mnemo.core.designsystem.platform.LocalPlatformCapabilities
import com.yahyafati.mnemo.core.ui.keyboard.Shortcut
import com.yahyafati.mnemo.core.ui.keyboard.Shortcuts
import com.yahyafati.mnemo.core.ui.resources.Res
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_bold
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_bullets
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_cloze
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_code
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_display_math
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_image
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_inline_math
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_italic
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_link
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_numbers
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_redo
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_sound
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_toolbar
import com.yahyafati.mnemo.core.ui.resources.core_ui_editor_undo
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The test tag of the toolbar's row. */
const val MarkdownToolbarTag = "markdownToolbar"

/**
 * The card editor's formatting toolbar (editing roadmap E6): undo and redo, a cloze ([onCloze], cloze notes), inline and
 * display math, bold, italic, the two lists, code, a link, an image ([onImage]) and a sound ([onSound]). Each acts on
 * [state], the field edited last, wrapping the selection or inserting at the cursor.
 *
 * The buttons never take the focus, so the field keeps its cursor, selection and keyboard while they are pressed.
 * The format keys are on the field itself ([formatKeys]); the toolbar's tooltips name them on a computer.
 *
 * With [mathSymbols] (on a phone, by default: a computer's keyboard has every symbol), a [MathSymbolRow] shows under
 * the buttons while [state]'s cursor is in a formula (editing roadmap E7).
 */
@Composable
fun MarkdownToolbar(
    state: TextFieldState?,
    modifier: Modifier = Modifier,
    onCloze: (() -> Unit)? = null,
    onImage: (() -> Unit)? = null,
    onSound: (() -> Unit)? = null,
    mathSymbols: Boolean = !LocalPlatformCapabilities.current.keyboardAndMouse,
) {
    val inFormula by remember(state) {
        derivedStateOf { state != null && MarkdownEdits.formulaAt(state.text, state.selection.start) != null }
    }
    Column(modifier) {
        FormattingRow(state, onCloze, onImage, onSound)
        if (mathSymbols && inFormula && state != null) MathSymbolRow(state)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FormattingRow(
    state: TextFieldState?,
    onCloze: (() -> Unit)?,
    onImage: (() -> Unit)?,
    onSound: (() -> Unit)?,
) {
    val label = stringResource(Res.string.core_ui_editor_toolbar)
    Row(
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .testTag(MarkdownToolbarTag)
            .semantics {
                isTraversalGroup = true
                contentDescription = label
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        fun edit(action: (CharSequence, TextRange) -> TextEdit?) = { state?.applyEdit(action); Unit }
        ToolbarButton(MnemoIcons.Undo, Res.string.core_ui_editor_undo, { state?.undoState?.undo() }, state?.undoState?.canUndo == true, Shortcuts.Undo)
        ToolbarButton(MnemoIcons.Redo, Res.string.core_ui_editor_redo, { state?.undoState?.redo() }, state?.undoState?.canRedo == true, REDO)
        Divider()
        // What card text needs most comes first, so a phone shows it without scrolling the row.
        if (onCloze != null) ToolbarButton(MnemoIcons.Cloze, Res.string.core_ui_editor_cloze, onCloze, true, Shortcuts.Cloze)
        ToolbarButton(MnemoIcons.Formula, Res.string.core_ui_editor_inline_math, edit(MarkdownEdits::inlineMath), state != null, Shortcuts.InlineMath)
        ToolbarButton(MnemoIcons.DisplayFormula, Res.string.core_ui_editor_display_math, edit(MarkdownEdits::displayMath), state != null, Shortcuts.DisplayMath)
        ToolbarButton(MnemoIcons.Bold, Res.string.core_ui_editor_bold, edit(MarkdownEdits::bold), state != null, Shortcuts.Bold)
        ToolbarButton(MnemoIcons.Italic, Res.string.core_ui_editor_italic, edit(MarkdownEdits::italic), state != null, Shortcuts.Italic)
        Divider()
        ToolbarButton(MnemoIcons.BulletList, Res.string.core_ui_editor_bullets, edit(MarkdownEdits::bulletList), state != null)
        ToolbarButton(MnemoIcons.NumberedList, Res.string.core_ui_editor_numbers, edit(MarkdownEdits::numberedList), state != null)
        ToolbarButton(MnemoIcons.Code, Res.string.core_ui_editor_code, edit(MarkdownEdits::code), state != null)
        Divider()
        ToolbarButton(MnemoIcons.Link, Res.string.core_ui_editor_link, edit(MarkdownEdits::link), state != null)
        if (onImage != null) ToolbarButton(MnemoIcons.Image, Res.string.core_ui_editor_image, onImage, true)
        if (onSound != null) ToolbarButton(MnemoIcons.AudioFile, Res.string.core_ui_editor_sound, onSound, true)
    }
}

@Composable
private fun ToolbarButton(icon: ImageVector, description: StringResource, onClick: () -> Unit, enabled: Boolean, shortcut: Shortcut? = null) {
    MnemoIconButton(
        icon = icon,
        contentDescription = stringResource(description),
        onClick = onClick,
        enabled = enabled,
        shortcut = shortcut?.label(),
        // A click must not move the focus out of the field: the cursor and the phone's keyboard stay.
        modifier = Modifier.focusProperties { canFocus = false },
    )
}

@Composable
private fun Divider() {
    VerticalDivider(
        Modifier
            .height(24.dp)
            .padding(horizontal = 2.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/** What a field takes as redo: ⇧⌘Z on macOS, Ctrl+Shift+Z elsewhere (where Ctrl+Y works too). */
private val REDO = Shortcut(Key.Z, primary = true, shift = true)
