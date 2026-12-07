package com.yahyafati.mnemo.feature.create

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yahyafati.mnemo.core.data.repository.CardRepository
import com.yahyafati.mnemo.core.data.repository.DeckRepository
import com.yahyafati.mnemo.core.data.repository.MediaRepository
import com.yahyafati.mnemo.core.model.MediaRef
import com.yahyafati.mnemo.core.model.NoteType
import com.yahyafati.mnemo.core.ui.editor.MarkdownEdits
import com.yahyafati.mnemo.core.ui.editor.applyEdit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The manual card editor, for the Create tab and for the full-screen editor.
 *
 * [SavedStateHandle] keys (from `NoteEditorRoute`): `noteId` edits that note; `deckId` preselects
 * a deck for new notes. With neither, the first deck is preselected.
 *
 * The card fields are [androidx.compose.foundation.text.input.TextFieldState]s in the UI state (editing roadmap E6),
 * held here so their text and undo history live as long as the editor does.
 */
class NoteEditorViewModel(
    savedStateHandle: SavedStateHandle,
    private val deckRepository: DeckRepository,
    private val cardRepository: CardRepository,
    private val mediaRepository: MediaRepository,
) : ViewModel() {
    private val noteId: String? = savedStateHandle[NOTE_ID_KEY]
    private val initialDeckId: String? = savedStateHandle[DECK_ID_KEY]

    private val _uiState = MutableStateFlow(NoteEditorUiState(isEditing = noteId != null))
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val note = noteId?.let { cardRepository.getNote(it) }
            if (note != null) {
                val state = _uiState.value
                state.front.reset(note.field(0))
                state.back.reset(note.field(1))
                state.wrong.reset(note.field(2))
                _uiState.update {
                    it.copy(
                        deckId = note.deckId,
                        kind = NoteType.byId(note.noteTypeId)?.kind ?: it.kind,
                        hint = note.hint.orEmpty(),
                        tags = note.tags,
                    )
                }
            }
        }
        viewModelScope.launch {
            deckRepository.observeDeckSummaries().collect { summaries ->
                val options = summaries.map { DeckOption(it.deck.id, it.path) }.sortedBy { it.path.lowercase() }
                _uiState.update { state ->
                    val current = state.deckId?.takeIf { id -> options.any { it.id == id } }
                    val preferred = initialDeckId?.takeIf { id -> options.any { it.id == id } }
                    state.copy(
                        isLoading = false,
                        decks = options,
                        deckId = current ?: preferred ?: options.firstOrNull()?.id,
                    )
                }
            }
        }
    }

    fun onAction(action: NoteEditorAction) {
        when (action) {
            is NoteEditorAction.SelectDeck -> _uiState.update { it.copy(deckId = action.deckId) }
            is NoteEditorAction.SelectKind -> _uiState.update { if (it.isEditing) it else it.copy(kind = action.kind) }
            is NoteEditorAction.HintChanged -> _uiState.update { it.copy(hint = action.value) }
            is NoteEditorAction.FieldFocused -> _uiState.update { it.copy(target = action.field) }
            is NoteEditorAction.Attach -> attach(action.uri, action.kind)
            NoteEditorAction.InsertCloze -> _uiState.value.front.applyEdit(MarkdownEdits::cloze)
            is NoteEditorAction.TagInputChanged -> {
                // Space or comma ends a tag, as in Anki.
                val value = action.value
                if (value.endsWith(' ') || value.endsWith(',')) {
                    _uiState.update { it.copy(tagInput = value.dropLast(1)) }
                    commitTag()
                } else {
                    _uiState.update { it.copy(tagInput = value) }
                }
            }
            NoteEditorAction.CommitTag -> commitTag()
            is NoteEditorAction.RemoveTag -> _uiState.update { it.copy(tags = it.tags - action.tag) }
            NoteEditorAction.ShowDeckDialog -> _uiState.update { it.copy(showDeckDialog = true) }
            NoteEditorAction.DismissDeckDialog -> _uiState.update { it.copy(showDeckDialog = false) }
            is NoteEditorAction.CreateDeck -> {
                _uiState.update { it.copy(showDeckDialog = false) }
                viewModelScope.launch {
                    val id = deckRepository.saveDeck(action.path, action.description, action.category)
                    _uiState.update { it.copy(deckId = id) }
                }
            }
            NoteEditorAction.Save -> save()
        }
    }

    private fun attach(uri: String, kind: AttachmentKind) {
        _uiState.update { it.copy(attaching = true) }
        viewModelScope.launch {
            val media = mediaRepository.importUri(uri)
            if (media == null) {
                _uiState.update { it.copy(attaching = false, attachFailedEvent = it.attachFailedEvent + 1) }
                return@launch
            }
            val ref = MediaRef.of(media.id)
            val markup = when (kind) {
                AttachmentKind.Image -> "![${media.name.substringBeforeLast('.').replace(Regex("[\\[\\]]"), "")}]($ref)"
                AttachmentKind.Audio -> "[sound:$ref]"
            }
            val state = _uiState.value
            val field = state.stateOf(state.target)
            if (field != null) {
                field.applyEdit(MarkdownEdits.insertOnOwnLine(field.text, field.selection, markup))
                _uiState.update { it.copy(attaching = false) }
            } else {
                _uiState.update { it.copy(hint = listOf(it.hint.trimEnd(), markup).filter { part -> part.isNotEmpty() }.joinToString(" "), attaching = false) }
            }
        }
    }

    private fun commitTag() = _uiState.update { state ->
        val tag = state.tagInput.trim().replace(Regex("\\s+"), "-")
        if (tag.isEmpty() || state.tags.any { it.equals(tag, ignoreCase = true) }) {
            state.copy(tagInput = "")
        } else {
            state.copy(tags = state.tags + tag, tagInput = "")
        }
    }

    private fun save() {
        commitTag()
        val state = _uiState.value
        val deckId = state.deckId
        if (!state.canSave || deckId == null) return
        val fields = state.fields.map { it.trim() }
        val hint = state.hint.trim().ifEmpty { null }
        // Read before the fields are cleared: their text is live.
        val cardCount = state.cardCount
        viewModelScope.launch {
            if (noteId != null) {
                cardRepository.updateNote(noteId, deckId, fields, state.tags, hint)
                _uiState.update { it.copy(closeRequested = true) }
            } else {
                cardRepository.addNote(deckId, state.kind, fields, state.tags, hint)
                // Keep deck, type and tags for the next note, as Anki does; the next note starts with no history.
                state.front.reset("")
                state.back.reset("")
                state.wrong.reset("")
                _uiState.update {
                    it.copy(
                        hint = "",
                        target = EditorField.Front,
                        addEvent = it.addEvent + 1,
                        lastAddedCards = cardCount,
                    )
                }
            }
        }
    }

    companion object {
        const val NOTE_ID_KEY = "noteId"
        const val DECK_ID_KEY = "deckId"

        /** Puts [text] in the field with the cursor at its end, and forgets the field's undo history. */
        @OptIn(ExperimentalFoundationApi::class)
        private fun TextFieldState.reset(text: String) {
            setTextAndPlaceCursorAtEnd(text)
            undoState.clearHistory()
        }
    }
}
