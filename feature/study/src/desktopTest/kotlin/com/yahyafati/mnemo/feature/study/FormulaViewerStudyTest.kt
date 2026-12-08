package com.yahyafati.mnemo.feature.study

import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.model.Card
import com.yahyafati.mnemo.core.model.Note
import com.yahyafati.mnemo.core.model.NoteKind
import com.yahyafati.mnemo.core.model.NoteType
import com.yahyafati.mnemo.core.model.Rating
import com.yahyafati.mnemo.core.model.StudyCard
import com.yahyafati.mnemo.core.ui.platform.desktop.ProvideDesktopPlatform
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The study screen and the formula viewer (editing roadmap E3, ADR 0016) on the desktop: the button at the end of a
 * formula wider than the card opens it without flipping the card, a click on the formula still flips it, F opens the
 * first long formula, the keys work again once the viewer closes, and a screen reader gets an action for it.
 */
@OptIn(ExperimentalTestApi::class, InternalComposeUiApi::class)
class FormulaViewerStudyTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val long = "f(x) = a_0 + a_1 x + a_2 x^2 + a_3 x^3 + a_4 x^4 + a_5 x^5 + a_6 x^6 + a_7 x^7 + a_8 x^8 + a_9 x^9 + a_{10} x^{10}"
    private val actions = mutableListOf<StudyAction>()
    private val edited = mutableListOf<String>()

    private fun ComposeUiTest.study(front: String, revealed: Boolean = false) {
        val now = Instant.parse("2026-12-06T09:00:00Z")
        val note = Note(
            id = "n", deckId = "d", noteTypeId = NoteType.Basic.id,
            fields = listOf(front, "The answer."),
            createdAt = now, updatedAt = now,
        )
        val card = Card(id = "c", noteId = "n", deckId = "d", templateOrd = 0, due = now, createdAt = now, updatedAt = now)
        setContent {
            ProvideDesktopPlatform(mediaDirectory = folder.newFolder()) {
                MnemoTheme(darkTheme = false) {
                    StudyScreen(
                        uiState = StudyUiState(
                            deckName = "Maths",
                            phase = StudyPhase.Reviewing(
                                card = StudyCard(card, note, NoteKind.Basic, "Maths"),
                                revealed = revealed,
                                intervals = Rating.entries.associateWith { Duration.ofDays(1) },
                                position = 1,
                                total = 3,
                                canUndo = false,
                            ),
                        ),
                        onAction = { actions += it },
                        onEditNote = { edited += it },
                        onDone = {},
                        doneLabel = "Done",
                    )
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.type(char: Char) {
        waitForIdle()
        onAllNodes(isRoot()).onFirst().performKeyPress(KeyEvent(key = Key.Unknown, type = KeyEventType.Unknown, codePoint = char.code))
        waitForIdle()
    }

    private fun ComposeUiTest.viewerIsOpen() = onAllNodes(hasContentDescription("Zoom in")).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theButtonOpensTheViewerWithoutFlippingTheCard() = runDesktopComposeUiTest(width = 420, height = 760) {
        study("Expand:\n\n\\[$long\\]")
        onNodeWithContentDescription("Show formula full screen").performClick()
        waitForIdle()

        assertTrue(viewerIsOpen(), "the viewer opened")
        assertTrue(StudyAction.Flip !in actions, "the click flipped the card: $actions")
        onNodeWithText("Formula").fetchSemanticsNode()
    }

    @Test
    fun aClickOnTheFormulaStillFlipsTheCard() = runDesktopComposeUiTest(width = 420, height = 760) {
        study("Expand:\n\n\\[$long\\]")
        onNodeWithContentDescription(long, useUnmergedTree = true).performMouseInput { click(Offset(120.dp.toPx(), centerY)) }
        waitForIdle()

        assertEquals(listOf<StudyAction>(StudyAction.Flip), actions)
        assertTrue(!viewerIsOpen())
    }

    @Test
    fun fOpensTheFirstLongFormulaAndTheKeysWorkAfterClosing() = runDesktopComposeUiTest(width = 420, height = 760) {
        study("Expand:\n\n\\[$long\\]")
        type('f')
        assertTrue(viewerIsOpen(), "F opened the viewer")

        onNodeWithContentDescription("Close").performClick()
        waitForIdle()
        assertTrue(!viewerIsOpen(), "the viewer closed")

        // The study screen has the keys again: E edits the note.
        type('e')
        assertEquals(listOf("n"), edited)
    }

    @Test
    fun fDoesNothingWhenEveryFormulaFits() = runDesktopComposeUiTest(width = 420, height = 760) {
        study("Short: \\(\\frac{a}{b}\\)\n\n\\[x^2 + y^2 = z^2\\]")
        type('f')
        assertTrue(!viewerIsOpen())
        assertEquals(0, onAllNodes(hasContentDescription("Show formula full screen")).fetchSemanticsNodes().size)
    }

    @Test
    fun aScreenReaderCanOpenTheFormula() = runDesktopComposeUiTest(width = 420, height = 760) {
        study("Expand:\n\n\\[$long\\]", revealed = true)
        val action = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
            .fetchSemanticsNodes().flatMap { it.config.getOrNull(SemanticsActions.CustomActions).orEmpty() }
        val labels = action.map { it.label }
        // The formula first, then the two answers a swipe gives.
        assertEquals(listOf("Show formula full screen", "Answer Again", "Answer Good"), labels)

        runOnUiThread { action.first { it.label == "Show formula full screen" }.action() }
        waitForIdle()
        assertTrue(viewerIsOpen())
    }
}
