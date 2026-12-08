package com.yahyafati.mnemo.feature.create

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.model.NoteKind
import com.yahyafati.mnemo.core.testing.repository.FakeCardRepository
import com.yahyafati.mnemo.core.testing.repository.FakeDeckRepository
import com.yahyafati.mnemo.core.testing.repository.FakeMediaRepository
import com.yahyafati.mnemo.core.ui.editor.MarkdownToolbarTag
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The note editor on a phone (editing roadmap E6): the toolbar above the keyboard, the preview under the field. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class NoteEditorScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val decks = FakeDeckRepository()
    private val cards = FakeCardRepository()

    private val viewModel = run {
        runBlocking { decks.saveDeck("Bio") }
        NoteEditorViewModel(SavedStateHandle(), decks, cards, FakeMediaRepository())
    }

    private fun show() {
        composeRule.setContent {
            MnemoTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                NoteEditorScreen(state, viewModel::onAction)
            }
        }
    }

    @Test
    fun theToolbarShowsWhileACardFieldIsFocusedAndActsOnIt() {
        show()
        composeRule.onNodeWithTag(MarkdownToolbarTag).assertDoesNotExist()
        val front = composeRule.onNodeWithText("Front")
        front.performClick()
        composeRule.onNodeWithTag(MarkdownToolbarTag).assertIsDisplayed()

        front.performTextInput("mitochondria")
        front.performTextInputSelection(TextRange(0, 12))
        composeRule.onNodeWithContentDescription("Bold").performClick()
        assertEquals("**mitochondria**", viewModel.uiState.value.front.text.toString())
        composeRule.onNodeWithContentDescription("Undo").performClick()
        assertEquals("mitochondria", viewModel.uiState.value.front.text.toString())

        // The back field takes the toolbar over.
        val back = composeRule.onNodeWithText("Back")
        back.performClick()
        back.performTextInput("x")
        composeRule.onNodeWithContentDescription("Formula").performClick()
        assertEquals("x\\(\\)", viewModel.uiState.value.back.text.toString())
        assertEquals("mitochondria", viewModel.uiState.value.front.text.toString())
    }

    @Test
    fun thePreviewFollowsTheFieldBeingEditedAndFolds() {
        show()
        composeRule.onNodeWithText("LIVE PREVIEW · FRONT").assertExists()
        val back = composeRule.onNodeWithText("Back")
        back.performClick()
        back.performTextInput("ATP")
        composeRule.onNodeWithText("LIVE PREVIEW · FRONT").assertDoesNotExist()
        val title = composeRule.onNodeWithText("LIVE PREVIEW · BACK")
        title.performScrollTo()
        // In the field, and on the card below it.
        composeRule.onAllNodesWithText("ATP").assertCountEquals(2)

        // Folded, it stays folded under the next field.
        title.performClick()
        composeRule.onNodeWithText("Front").performClick()
        composeRule.onNodeWithText("LIVE PREVIEW · FRONT").assertExists()
        composeRule.onNodeWithContentDescription("Show the preview", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theClozeButtonIsOnTheToolbarForClozeNotes() {
        show()
        viewModel.onAction(NoteEditorAction.SelectKind(NoteKind.Cloze))
        val text = composeRule.onNodeWithText("Text")
        text.performClick()
        text.performTextInput("Paris is in France")
        text.performTextInputSelection(TextRange(12, 18))
        composeRule.onNodeWithContentDescription("Cloze deletion").performClick()
        assertEquals("Paris is in {{c1::France}}", viewModel.uiState.value.front.text.toString())
    }
}
