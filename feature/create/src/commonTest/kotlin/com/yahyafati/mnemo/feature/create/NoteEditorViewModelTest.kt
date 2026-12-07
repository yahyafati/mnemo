package com.yahyafati.mnemo.feature.create

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import com.yahyafati.mnemo.core.model.NoteKind
import com.yahyafati.mnemo.core.testing.MainDispatcherRule
import com.yahyafati.mnemo.core.testing.repository.FakeCardRepository
import com.yahyafati.mnemo.core.testing.repository.FakeDeckRepository
import com.yahyafati.mnemo.core.testing.repository.FakeMediaRepository
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NoteEditorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val decks = FakeDeckRepository()
    private val cards = FakeCardRepository()
    private val media = FakeMediaRepository()

    private fun viewModel(vararg args: Pair<String, String>) =
        NoteEditorViewModel(SavedStateHandle(mapOf(*args)), decks, cards, media)

    /** Types [text] into a field as the user would: the field's state is the editor's own (editing roadmap E6). */
    private fun TextFieldState.type(text: String, selection: TextRange? = null) {
        setTextAndPlaceCursorAtEnd(text)
        if (selection != null) edit { this.selection = selection }
    }

    @Test
    fun addsABasicNoteAndKeepsDeckAndTags() = runTest {
        val deck = decks.saveDeck("Bio")
        val vm = viewModel()
        assertEquals(deck, vm.uiState.value.deckId)

        vm.uiState.value.front.type("Q")
        vm.uiState.value.back.type("A")
        vm.onAction(NoteEditorAction.TagInputChanged("cells "))
        vm.onAction(NoteEditorAction.Save)

        val note = cards.notes.value.values.single()
        assertEquals(listOf("Q", "A"), note.fields)
        assertEquals(listOf("cells"), note.tags)
        with(vm.uiState.value) {
            assertEquals("", front.text.toString())
            assertEquals(listOf("cells"), tags)
            assertEquals(1, addEvent)
            assertEquals(1, lastAddedCards)
            assertEquals(deck, deckId)
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun theNextNoteStartsWithoutTheLastOnesUndoHistory() = runTest {
        decks.saveDeck("Bio")
        val vm = viewModel()
        vm.uiState.value.front.type("Q")
        vm.uiState.value.back.type("A")
        assertTrue(vm.uiState.value.front.undoState.canUndo)
        vm.onAction(NoteEditorAction.Save)
        assertFalse(vm.uiState.value.front.undoState.canUndo)
    }

    @Test
    fun reversedNotesNeedBothSidesAndMakeTwoCards() = runTest {
        decks.saveDeck("Words")
        val vm = viewModel()
        vm.onAction(NoteEditorAction.SelectKind(NoteKind.Reversed))
        vm.uiState.value.front.type("perro")
        assertEquals(EditorProblem.EmptyBack, vm.uiState.value.problem)
        vm.uiState.value.back.type("dog")
        assertEquals(2, vm.uiState.value.cardCount)
        vm.onAction(NoteEditorAction.Save)
        assertEquals(2, cards.cards.value.size)
        assertEquals(2, vm.uiState.value.lastAddedCards)
    }

    @Test
    fun clozeShortcutWrapsSelectionWithTheNextNumber() = runTest {
        decks.saveDeck("Geo")
        val vm = viewModel()
        vm.onAction(NoteEditorAction.SelectKind(NoteKind.Cloze))
        val front = vm.uiState.value.front
        front.type("{{c1::Paris}} is in France", TextRange(20, 26))
        vm.onAction(NoteEditorAction.InsertCloze)
        assertEquals("{{c1::Paris}} is in {{c2::France}}", front.text.toString())
        assertEquals(TextRange(front.text.length), front.selection)

        front.type("x ")
        vm.onAction(NoteEditorAction.InsertCloze)
        assertEquals("x {{c1::}}", front.text.toString())
        assertEquals(TextRange(8), front.selection)
    }

    @Test
    fun clozeNotesNeedADeletion() = runTest {
        decks.saveDeck("Geo")
        val vm = viewModel()
        vm.onAction(NoteEditorAction.SelectKind(NoteKind.Cloze))
        vm.uiState.value.front.type("Paris is in France", TextRange(12, 18))
        assertEquals(EditorProblem.NoCloze, vm.uiState.value.problem)
        vm.onAction(NoteEditorAction.InsertCloze)
        assertTrue(vm.uiState.value.canSave)
        assertEquals(2, vm.uiState.value.previewSides.clozeOrdinal?.plus(1))
    }

    @Test
    fun noDeckMeansNoSave() = runTest {
        val vm = viewModel()
        vm.uiState.value.front.type("Q")
        assertEquals(EditorProblem.NoDeck, vm.uiState.value.problem)
        assertFalse(vm.uiState.value.canSave)

        vm.onAction(NoteEditorAction.CreateDeck("New", "", ""))
        assertTrue(vm.uiState.value.canSave)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun editingLoadsTheNoteAndClosesAfterSaving() = runTest {
        val deck = decks.saveDeck("Deck")
        val note = cards.addNote(deck, NoteKind.Basic, listOf("old q", "old a"), listOf("t"))
        val vm = viewModel(NoteEditorViewModel.NOTE_ID_KEY to note.id)
        with(vm.uiState.value) {
            assertTrue(isEditing)
            assertEquals("old q", front.text.toString())
            assertEquals(listOf("t"), tags)
            // Undo can't take the loaded note away.
            assertFalse(front.undoState.canUndo)
        }
        // The note type can't change while editing.
        vm.onAction(NoteEditorAction.SelectKind(NoteKind.Cloze))
        assertEquals(NoteKind.Basic, vm.uiState.value.kind)

        vm.uiState.value.front.type("new q")
        vm.onAction(NoteEditorAction.Save)
        assertEquals("new q", cards.getNote(note.id)?.fields?.first())
        assertTrue(vm.uiState.value.closeRequested)
    }

    @Test
    fun typeInAndMultipleChoiceNotesWithHints() = runTest {
        decks.saveDeck("Quiz")
        val vm = viewModel()
        vm.onAction(NoteEditorAction.SelectKind(NoteKind.TypeIn))
        vm.uiState.value.front.type("Capital of Peru?")
        assertEquals(EditorProblem.EmptyBack, vm.uiState.value.problem)
        vm.uiState.value.back.type("Lima")
        vm.onAction(NoteEditorAction.HintChanged("Starts with L"))
        vm.onAction(NoteEditorAction.Save)
        val typed = cards.notes.value.values.single()
        assertEquals("Starts with L", typed.hint)
        assertEquals("", vm.uiState.value.hint)

        vm.onAction(NoteEditorAction.SelectKind(NoteKind.MultipleChoice))
        vm.uiState.value.front.type("2 + 2?")
        vm.uiState.value.back.type("4")
        assertEquals(EditorProblem.NoWrongAnswers, vm.uiState.value.problem)
        vm.uiState.value.wrong.type("- 3\n- 5\n4")
        assertTrue(vm.uiState.value.canSave)
        assertEquals(listOf("3", "4", "5"), vm.uiState.value.previewSides.choices?.sorted())
        vm.onAction(NoteEditorAction.Save)
        val choice = cards.notes.value.values.last()
        assertEquals(listOf("2 + 2?", "4", "- 3\n- 5\n4"), choice.fields)
    }

    @Test
    fun attachmentsGoIntoTheFocusedField() = runTest {
        decks.saveDeck("Media")
        media.files["content://image"] = "cell.png" to byteArrayOf(1, 2, 3)
        media.files["content://sound"] = "hola.mp3" to byteArrayOf(4, 5)
        media.files["content://wrong"] = "cat.png" to byteArrayOf(6)
        val vm = viewModel()
        vm.uiState.value.front.type("What is this?")
        vm.onAction(NoteEditorAction.Attach("content://image", AttachmentKind.Image))
        val image = media.stored.values.single { it.name == "cell.png" }
        assertEquals("What is this?\n![cell](media:${image.id})", vm.uiState.value.front.text.toString())

        vm.onAction(NoteEditorAction.FieldFocused(EditorField.Back))
        vm.onAction(NoteEditorAction.Attach("content://sound", AttachmentKind.Audio))
        val sound = media.stored.values.single { it.name == "hola.mp3" }
        assertEquals("[sound:media:${sound.id}]", vm.uiState.value.back.text.toString())

        // A multiple choice card's wrong answers take attachments too.
        vm.onAction(NoteEditorAction.FieldFocused(EditorField.Wrong))
        vm.onAction(NoteEditorAction.Attach("content://wrong", AttachmentKind.Image))
        assertTrue(vm.uiState.value.wrong.text.startsWith("![cat](media:"))

        vm.onAction(NoteEditorAction.Attach("content://missing", AttachmentKind.Audio))
        assertEquals(1, vm.uiState.value.attachFailedEvent)
        assertFalse(vm.uiState.value.attaching)
    }
}
