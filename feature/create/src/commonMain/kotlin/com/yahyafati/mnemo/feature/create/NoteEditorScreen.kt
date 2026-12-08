package com.yahyafati.mnemo.feature.create

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.component.MnemoButton
import com.yahyafati.mnemo.core.designsystem.component.MnemoButtonStyle
import com.yahyafati.mnemo.core.designsystem.icon.MnemoIcons
import com.yahyafati.mnemo.core.designsystem.platform.LocalPlatformCapabilities
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.model.NoteKind
import com.yahyafati.mnemo.core.ui.adaptive.LocalWindowLayout
import com.yahyafati.mnemo.core.ui.adaptive.readingWidth
import com.yahyafati.mnemo.core.ui.card.CardFace
import com.yahyafati.mnemo.core.ui.deck.DeckEditorDialog
import com.yahyafati.mnemo.core.ui.editor.CardTextField
import com.yahyafati.mnemo.core.ui.editor.MarkdownToolbar
import com.yahyafati.mnemo.core.ui.files.rememberMediaPicker
import com.yahyafati.mnemo.core.ui.keyboard.Shortcuts
import com.yahyafati.mnemo.core.ui.keyboard.does
import com.yahyafati.mnemo.core.ui.keyboard.previewShortcuts
import com.yahyafati.mnemo.core.ui.scroll.ScrollbarFor
import com.yahyafati.mnemo.feature.create.component.DeckDropdown
import com.yahyafati.mnemo.feature.create.component.editorFieldColors
import com.yahyafati.mnemo.feature.create.resources.Res
import com.yahyafati.mnemo.feature.create.resources.feature_create_add
import com.yahyafati.mnemo.feature.create.resources.feature_create_add_hint
import com.yahyafati.mnemo.feature.create.resources.feature_create_add_tag
import com.yahyafati.mnemo.feature.create.resources.feature_create_added
import com.yahyafati.mnemo.feature.create.resources.feature_create_attach_audio
import com.yahyafati.mnemo.feature.create.resources.feature_create_attach_failed
import com.yahyafati.mnemo.feature.create.resources.feature_create_attach_image
import com.yahyafati.mnemo.feature.create.resources.feature_create_attach_target
import com.yahyafati.mnemo.feature.create.resources.feature_create_attaching
import com.yahyafati.mnemo.feature.create.resources.feature_create_back
import com.yahyafati.mnemo.feature.create.resources.feature_create_cloze
import com.yahyafati.mnemo.feature.create.resources.feature_create_cloze_hint
import com.yahyafati.mnemo.feature.create.resources.feature_create_correct_answer
import com.yahyafati.mnemo.feature.create.resources.feature_create_extra
import com.yahyafati.mnemo.feature.create.resources.feature_create_front
import com.yahyafati.mnemo.feature.create.resources.feature_create_hint
import com.yahyafati.mnemo.feature.create.resources.feature_create_hint_supporting
import com.yahyafati.mnemo.feature.create.resources.feature_create_markdown_hint
import com.yahyafati.mnemo.feature.create.resources.feature_create_preview
import com.yahyafati.mnemo.feature.create.resources.feature_create_preview_back
import com.yahyafati.mnemo.feature.create.resources.feature_create_preview_front
import com.yahyafati.mnemo.feature.create.resources.feature_create_preview_hide
import com.yahyafati.mnemo.feature.create.resources.feature_create_preview_show
import com.yahyafati.mnemo.feature.create.resources.feature_create_preview_side
import com.yahyafati.mnemo.feature.create.resources.feature_create_problem_back
import com.yahyafati.mnemo.feature.create.resources.feature_create_problem_cloze
import com.yahyafati.mnemo.feature.create.resources.feature_create_problem_front
import com.yahyafati.mnemo.feature.create.resources.feature_create_problem_no_deck
import com.yahyafati.mnemo.feature.create.resources.feature_create_problem_wrong
import com.yahyafati.mnemo.feature.create.resources.feature_create_question
import com.yahyafati.mnemo.feature.create.resources.feature_create_remove_tag
import com.yahyafati.mnemo.feature.create.resources.feature_create_save
import com.yahyafati.mnemo.feature.create.resources.feature_create_subtitle
import com.yahyafati.mnemo.feature.create.resources.feature_create_tags
import com.yahyafati.mnemo.feature.create.resources.feature_create_text
import com.yahyafati.mnemo.feature.create.resources.feature_create_title_edit
import com.yahyafati.mnemo.feature.create.resources.feature_create_title_new
import com.yahyafati.mnemo.feature.create.resources.feature_create_type_basic
import com.yahyafati.mnemo.feature.create.resources.feature_create_type_choice
import com.yahyafati.mnemo.feature.create.resources.feature_create_type_cloze
import com.yahyafati.mnemo.feature.create.resources.feature_create_type_reversed
import com.yahyafati.mnemo.feature.create.resources.feature_create_type_type_in
import com.yahyafati.mnemo.feature.create.resources.feature_create_typed_answer
import com.yahyafati.mnemo.feature.create.resources.feature_create_wrong_answers
import com.yahyafati.mnemo.feature.create.resources.feature_create_wrong_answers_hint
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The editor and its live preview. Stateless; shared by the Create tab and the full-screen editor.
 *
 * Editing roadmap E6: the card fields are [CardTextField]s and share one [MarkdownToolbar] that acts on the field
 * edited last. On a computer the toolbar sits above the fields; on a phone or tablet it rides above the keyboard while
 * a card field has the focus. A wide window shows the preview beside the editor, on the side of the field edited
 * last; a narrow one pins a collapsible preview of that side under that field.
 */
@Composable
internal fun NoteEditorScreen(
    uiState: NoteEditorUiState,
    onAction: (NoteEditorAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = MnemoTheme.spacing
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(uiState.addEvent) {
        if (uiState.addEvent > 0) {
            snackbar.showSnackbar(
                getPluralString(Res.plurals.feature_create_added, uiState.lastAddedCards, uiState.lastAddedCards),
            )
        }
    }
    LaunchedEffect(uiState.attachFailedEvent) {
        if (uiState.attachFailedEvent > 0) snackbar.showSnackbar(getString(Res.string.feature_create_attach_failed))
    }

    // On a computer the cursor starts in the front field, and goes back there after a card is added,
    // so a batch of cards can be typed without the mouse. A phone would pop its keyboard up instead.
    val frontFocus = remember { FocusRequester() }
    val keyboard = LocalPlatformCapabilities.current.keyboardAndMouse
    LaunchedEffect(uiState.isLoading, uiState.addEvent) {
        if (keyboard && !uiState.isLoading) runCatching { frontFocus.requestFocus() }
    }
    val wide = LocalWindowLayout.current.wide
    // The card field that has the focus now, if any: a phone shows the toolbar above its keyboard only then.
    var focused by remember { mutableStateOf<EditorField?>(null) }
    // Folded or not, the pinned preview stays so as it moves from field to field.
    var previewOpen by rememberSaveable { mutableStateOf(true) }
    val pickImage = rememberMediaPicker("image/*") { onAction(NoteEditorAction.Attach(it, AttachmentKind.Image)) }
    val pickAudio = rememberMediaPicker("audio/*") { onAction(NoteEditorAction.Attach(it, AttachmentKind.Audio)) }
    val toolbar = @Composable { toolbarModifier: Modifier ->
        MarkdownToolbar(
            state = uiState.stateOf(uiState.target),
            onCloze = if (uiState.kind == NoteKind.Cloze) ({ onAction(NoteEditorAction.InsertCloze) }) else null,
            onImage = if (uiState.attaching) null else ({ pickImage.launch() }),
            onSound = if (uiState.attaching) null else ({ pickAudio.launch() }),
            modifier = toolbarModifier,
        )
    }
    val fields = EditorFields(
        frontFocus = frontFocus,
        inlineToolbar = if (keyboard) toolbar else null,
        pinnedPreview = !wide,
        previewOpen = previewOpen,
        onTogglePreview = { previewOpen = !previewOpen },
        onFocus = { field, isFocused ->
            if (isFocused) {
                focused = field
                onAction(NoteEditorAction.FieldFocused(field))
            } else if (focused == field) {
                focused = null
            }
        },
        onAttachImage = { pickImage.launch() },
        onAttachAudio = { pickAudio.launch() },
    )
    val toolbarAboveKeyboard = !keyboard && focused != null && focused != EditorField.Hint
    val scroll = rememberScrollState()
    Box(
        modifier
            .fillMaxSize()
            // Before the focused field sees the key: a multi-line field would insert a line break for Ctrl+Enter.
            .previewShortcuts(
                Shortcuts.Save does { if (uiState.canSave) onAction(NoteEditorAction.Save) },
                Shortcuts.Cloze does { if (uiState.kind == NoteKind.Cloze) onAction(NoteEditorAction.InsertCloze) },
            ),
    ) {
        // The toolbar sits under the scrolling part, not over it, so it never covers a field or the Add button.
        Column(Modifier.fillMaxSize().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (wide) {
                    Row(
                        Modifier
                            .fillMaxHeight()
                            .readingWidth()
                            .padding(horizontal = spacing.screenMargin),
                        horizontalArrangement = Arrangement.spacedBy(spacing.lg),
                    ) {
                        Column(
                            Modifier
                                .weight(1f)
                                .verticalScroll(scroll)
                                .padding(vertical = spacing.md),
                        ) {
                            EditorCard(uiState, onAction, fields)
                        }
                        SidePreview(
                            uiState,
                            Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = spacing.md),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scroll)
                            .padding(horizontal = spacing.screenMargin, vertical = spacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        EditorCard(uiState, onAction, fields, Modifier.widthIn(max = 680.dp))
                    }
                }
                ScrollbarFor(scroll)
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
            if (toolbarAboveKeyboard) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    toolbar(Modifier.padding(horizontal = spacing.xs))
                }
            }
        }
    }

    if (uiState.showDeckDialog) {
        DeckEditorDialog(
            onConfirm = { onAction(NoteEditorAction.CreateDeck(it.path, it.category, it.description)) },
            onDismiss = { onAction(NoteEditorAction.DismissDeckDialog) },
        )
    }
}

/** What the screen hands the form for its fields. */
private class EditorFields(
    val frontFocus: FocusRequester,
    /** The toolbar above the card fields (a computer), or null when it rides above the keyboard. */
    val inlineToolbar: (@Composable (Modifier) -> Unit)?,
    /** Show the preview under the field edited last (a narrow window). */
    val pinnedPreview: Boolean,
    val previewOpen: Boolean,
    val onTogglePreview: () -> Unit,
    val onFocus: (EditorField, Boolean) -> Unit,
    val onAttachImage: () -> Unit,
    val onAttachAudio: () -> Unit,
)

@Composable
private fun EditorCard(
    uiState: NoteEditorUiState,
    onAction: (NoteEditorAction) -> Unit,
    fields: EditorFields,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = MnemoTheme.spacing
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerLow,
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(spacing.md), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = MaterialTheme.shapes.small, color = colors.primary, contentColor = colors.onPrimary) {
                    Icon(MnemoIcons.Edit, null, Modifier.padding(8.dp).size(20.dp))
                }
                Column(Modifier.padding(start = spacing.sm)) {
                    Text(
                        text = stringResource(Res.string.feature_create_subtitle).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                    )
                    Text(
                        text = stringResource(if (uiState.isEditing) Res.string.feature_create_title_edit else Res.string.feature_create_title_new),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
            }

            DeckDropdown(
                decks = uiState.decks,
                selectedId = uiState.deckId,
                onSelect = { onAction(NoteEditorAction.SelectDeck(it)) },
                onNewDeck = { onAction(NoteEditorAction.ShowDeckDialog) },
            )
            if (!uiState.isEditing) KindPicker(uiState.kind) { onAction(NoteEditorAction.SelectKind(it)) }

            val kind = uiState.kind
            fields.inlineToolbar?.invoke(Modifier.fillMaxWidth())
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                EditorField(
                    state = uiState.front,
                    field = EditorField.Front,
                    fields = fields,
                    label = stringResource(frontLabel(kind)),
                    textStyle = MnemoTheme.typography.studyPromptCompact,
                    focusRequester = fields.frontFocus,
                )
                if (kind == NoteKind.Cloze) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MnemoButton(
                            text = stringResource(Res.string.feature_create_cloze),
                            onClick = { onAction(NoteEditorAction.InsertCloze) },
                            style = MnemoButtonStyle.Secondary,
                            leadingIcon = MnemoIcons.Cloze,
                        )
                        Text(
                            text = stringResource(Res.string.feature_create_cloze_hint),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(start = spacing.sm),
                        )
                    }
                }
                if (fields.pinnedPreview && uiState.target == EditorField.Front) PinnedPreview(uiState, fields)
            }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                EditorField(
                    state = uiState.back,
                    field = EditorField.Back,
                    fields = fields,
                    label = stringResource(backLabel(kind)),
                    supportingText = stringResource(Res.string.feature_create_markdown_hint).takeIf { kind != NoteKind.MultipleChoice },
                    textStyle = MaterialTheme.typography.bodyLarge,
                )
                if (fields.pinnedPreview && uiState.target == EditorField.Back) PinnedPreview(uiState, fields)
            }
            if (kind == NoteKind.MultipleChoice) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                    EditorField(
                        state = uiState.wrong,
                        field = EditorField.Wrong,
                        fields = fields,
                        label = stringResource(Res.string.feature_create_wrong_answers),
                        supportingText = stringResource(Res.string.feature_create_wrong_answers_hint),
                        textStyle = MaterialTheme.typography.bodyLarge,
                        minLines = 3,
                        // One answer per line: Enter starts the next answer, never a list item.
                        continueLists = false,
                    )
                    if (fields.pinnedPreview && uiState.target == EditorField.Wrong) PinnedPreview(uiState, fields)
                }
            }
            HintEditor(uiState, onAction, fields)
            AttachRow(uiState, fields)
            TagEditor(uiState, onAction)

            MnemoButton(
                text = if (uiState.isEditing) {
                    stringResource(Res.string.feature_create_save)
                } else {
                    val count = uiState.cardCount.coerceAtLeast(1)
                    pluralStringResource(Res.plurals.feature_create_add, count, count)
                },
                onClick = { onAction(NoteEditorAction.Save) },
                enabled = uiState.canSave,
                leadingIcon = if (uiState.isEditing) MnemoIcons.Check else MnemoIcons.Add,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            )
            uiState.problem?.takeIf { !uiState.isLoading && (it == EditorProblem.NoDeck || uiState.front.text.isNotEmpty()) }?.let {
                Text(
                    text = stringResource(
                        when (it) {
                            EditorProblem.NoDeck -> Res.string.feature_create_problem_no_deck
                            EditorProblem.EmptyFront -> Res.string.feature_create_problem_front
                            EditorProblem.EmptyBack -> Res.string.feature_create_problem_back
                            EditorProblem.NoCloze -> Res.string.feature_create_problem_cloze
                            EditorProblem.NoWrongAnswers -> Res.string.feature_create_problem_wrong
                        },
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

private fun frontLabel(kind: NoteKind) = when (kind) {
    NoteKind.Cloze -> Res.string.feature_create_text
    NoteKind.MultipleChoice -> Res.string.feature_create_question
    else -> Res.string.feature_create_front
}

private fun backLabel(kind: NoteKind) = when (kind) {
    NoteKind.Cloze -> Res.string.feature_create_extra
    NoteKind.TypeIn -> Res.string.feature_create_typed_answer
    NoteKind.MultipleChoice -> Res.string.feature_create_correct_answer
    else -> Res.string.feature_create_back
}

@Composable
private fun KindPicker(kind: NoteKind, onSelect: (NoteKind) -> Unit) {
    val options = listOf(
        NoteKind.Basic to Res.string.feature_create_type_basic,
        NoteKind.Reversed to Res.string.feature_create_type_reversed,
        NoteKind.Cloze to Res.string.feature_create_type_cloze,
        NoteKind.TypeIn to Res.string.feature_create_type_type_in,
        NoteKind.MultipleChoice to Res.string.feature_create_type_choice,
    )
    // Five types don't fit a segmented row on a phone; chips scroll instead.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(MnemoTheme.spacing.sm),
    ) {
        options.forEach { (option, label) ->
            FilterChip(
                selected = kind == option,
                onClick = { onSelect(option) },
                label = { Text(stringResource(label), maxLines = 1) },
                leadingIcon = if (kind == option) {
                    { Icon(MnemoIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                } else {
                    null
                },
                modifier = Modifier.semantics { role = Role.RadioButton },
            )
        }
    }
}

@Composable
private fun EditorField(
    state: TextFieldState,
    field: EditorField,
    fields: EditorFields,
    label: String,
    textStyle: TextStyle,
    supportingText: String? = null,
    minLines: Int = 2,
    continueLists: Boolean = true,
    focusRequester: FocusRequester? = null,
) {
    CardTextField(
        state = state,
        label = label,
        supportingText = supportingText,
        textStyle = textStyle,
        minLines = minLines,
        continueLists = continueLists,
        colors = editorFieldColors(),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .onFocusChanged { fields.onFocus(field, it.isFocused) },
    )
}

/** The optional hint: a button until there is one, then its field. */
@Composable
private fun HintEditor(uiState: NoteEditorUiState, onAction: (NoteEditorAction) -> Unit, fields: EditorFields) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    if (!expanded && uiState.hint.isEmpty()) {
        TextButton(onClick = { expanded = true }) {
            Icon(MnemoIcons.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(Res.string.feature_create_add_hint), modifier = Modifier.padding(start = MnemoTheme.spacing.xs))
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(MnemoTheme.spacing.xs)) {
        OutlinedTextField(
            value = uiState.hint,
            onValueChange = { onAction(NoteEditorAction.HintChanged(it)) },
            label = { Text(stringResource(Res.string.feature_create_hint)) },
            supportingText = { Text(stringResource(Res.string.feature_create_hint_supporting)) },
            leadingIcon = { Icon(MnemoIcons.Lightbulb, contentDescription = null) },
            shape = MaterialTheme.shapes.small,
            colors = editorFieldColors(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { fields.onFocus(EditorField.Hint, it.isFocused) },
        )
        if (fields.pinnedPreview && uiState.target == EditorField.Hint) PinnedPreview(uiState, fields)
    }
}

/** Attach an image or a sound to the field focused last. Files are copied into the app. */
@Composable
private fun AttachRow(uiState: NoteEditorUiState, fields: EditorFields) {
    val target = stringResource(
        when (uiState.target) {
            EditorField.Front -> frontLabel(uiState.kind)
            EditorField.Back -> if (uiState.kind == NoteKind.Cloze) Res.string.feature_create_extra else Res.string.feature_create_back
            EditorField.Wrong -> Res.string.feature_create_wrong_answers
            EditorField.Hint -> Res.string.feature_create_hint
        },
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(MnemoTheme.spacing.sm),
        verticalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        MnemoButton(
            text = stringResource(Res.string.feature_create_attach_image),
            onClick = fields.onAttachImage,
            style = MnemoButtonStyle.Secondary,
            leadingIcon = MnemoIcons.Image,
            enabled = !uiState.attaching,
        )
        MnemoButton(
            text = stringResource(Res.string.feature_create_attach_audio),
            onClick = fields.onAttachAudio,
            style = MnemoButtonStyle.Secondary,
            leadingIcon = MnemoIcons.AudioFile,
            enabled = !uiState.attaching,
        )
        Text(
            text = if (uiState.attaching) stringResource(Res.string.feature_create_attaching) else stringResource(Res.string.feature_create_attach_target, target),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TagEditor(uiState: NoteEditorUiState, onAction: (NoteEditorAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MnemoTheme.spacing.xs)) {
        if (uiState.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                uiState.tags.forEach { tag ->
                    val description = stringResource(Res.string.feature_create_remove_tag, tag)
                    InputChip(
                        selected = false,
                        onClick = { onAction(NoteEditorAction.RemoveTag(tag)) },
                        label = { Text("#$tag", style = MnemoTheme.typography.metricSm) },
                        trailingIcon = { Icon(MnemoIcons.Close, description, Modifier.size(14.dp)) },
                    )
                }
            }
        }
        OutlinedTextField(
            value = uiState.tagInput,
            onValueChange = { onAction(NoteEditorAction.TagInputChanged(it)) },
            placeholder = { Text(stringResource(Res.string.feature_create_add_tag)) },
            leadingIcon = { Icon(MnemoIcons.Tag, stringResource(Res.string.feature_create_tags)) },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            colors = editorFieldColors(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAction(NoteEditorAction.CommitTag) }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The side of the card that the field edited last belongs to: the back for the back field, else the front. */
private val NoteEditorUiState.showsBack: Boolean get() = target == EditorField.Back

/**
 * A narrow window's preview (the owner's choice in E0, ADR 0016): under the field being edited, the side that field
 * belongs to, folded away with a tap on its title.
 */
@Composable
private fun PinnedPreview(uiState: NoteEditorUiState, fields: EditorFields) {
    val colors = MaterialTheme.colorScheme
    val open = fields.previewOpen
    val side = stringResource(if (uiState.showsBack) Res.string.feature_create_preview_back else Res.string.feature_create_preview_front)
    Column(verticalArrangement = Arrangement.spacedBy(MnemoTheme.spacing.xs)) {
        val toggle = stringResource(if (open) Res.string.feature_create_preview_hide else Res.string.feature_create_preview_show)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = toggle, onClick = fields.onTogglePreview)
                .padding(vertical = 4.dp),
        ) {
            Text(
                text = stringResource(Res.string.feature_create_preview_side, stringResource(Res.string.feature_create_preview), side).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(if (open) MnemoIcons.ExpandLess else MnemoIcons.ExpandMore, contentDescription = null, tint = colors.onSurfaceVariant)
        }
        if (open) PreviewCard(uiState, uiState.showsBack)
    }
}

/** A wide window's preview, beside the editor: it turns to the side of the field edited last, and can be turned by hand. */
@Composable
private fun SidePreview(uiState: NoteEditorUiState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val spacing = MnemoTheme.spacing
    var showBack by remember { mutableStateOf(uiState.showsBack) }
    LaunchedEffect(uiState.target) { showBack = uiState.showsBack }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizontalDivider(Modifier.weight(1f), color = colors.surfaceContainerHighest)
            Text(
                text = stringResource(Res.string.feature_create_preview).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant,
            )
            HorizontalDivider(Modifier.weight(1f), color = colors.surfaceContainerHighest)
        }
        SingleChoiceSegmentedButtonRow(Modifier.align(Alignment.CenterHorizontally)) {
            listOf(false to Res.string.feature_create_preview_front, true to Res.string.feature_create_preview_back)
                .forEachIndexed { index, (back, label) ->
                    SegmentedButton(
                        selected = showBack == back,
                        onClick = { showBack = back },
                        shape = SegmentedButtonDefaults.itemShape(index, 2),
                        label = { Text(stringResource(label)) },
                    )
                }
        }
        PreviewCard(uiState, showBack)
    }
}

@Composable
private fun PreviewCard(uiState: NoteEditorUiState, showBack: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        CardFace(
            sides = uiState.previewSides,
            revealed = showBack,
            hint = uiState.hint.takeIf { it.isNotBlank() },
            modifier = Modifier
                .padding(MnemoTheme.spacing.lg)
                .heightIn(min = 96.dp),
        )
    }
}

@Preview(showBackground = true, heightDp = 1200)
@Composable
private fun NoteEditorScreenPreview() {
    MnemoTheme {
        NoteEditorScreen(
            uiState = NoteEditorUiState(
                isLoading = false,
                decks = listOf(DeckOption("d", "Neuroscience")),
                deckId = "d",
                kind = NoteKind.Cloze,
                front = TextFieldState("The {{c1::amygdala}} drives fear conditioning."),
                back = TextFieldState("Basolateral complex"),
                tags = listOf("limbic-system"),
            ),
            onAction = {},
        )
    }
}
