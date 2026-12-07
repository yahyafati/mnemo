package com.yahyafati.mnemo.feature.create.spike

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mohamedrejeb.richeditor.model.rememberRichTextState
import com.mohamedrejeb.richeditor.ui.BasicRichTextEditor

/** Spike E5 only: proves the editor compiles for both targets. Not used by any screen. */
@Composable
internal fun RichEditorSpike(markdown: String, modifier: Modifier = Modifier) {
    val state = rememberRichTextState()
    state.setMarkdown(markdown)
    BasicRichTextEditor(state = state, modifier = modifier)
}
