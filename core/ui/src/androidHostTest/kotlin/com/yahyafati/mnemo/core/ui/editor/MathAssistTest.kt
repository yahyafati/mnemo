package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The symbol row and the live formula preview of a card field on a phone (editing roadmap E7). Robolectric has no
 * keyboard and mouse, so the row shows, and no math renderer, so the preview is the TeX itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class) // undoState
class MathAssistTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val state = TextFieldState()

    private fun setUp() {
        composeRule.setContent {
            MnemoTheme {
                Column {
                    MarkdownToolbar(state)
                    CardTextField(state, label = "Front")
                }
            }
        }
    }

    private fun preview(tex: String) = composeRule.onNode(hasText(tex) and hasAnyAncestor(hasTestTag(FormulaPreviewTag)), useUnmergedTree = true)

    @Test
    fun theRowAndThePreviewFollowTheCursorIntoAFormula() {
        setUp()
        val field = composeRule.onNodeWithText("Front")
        field.performClick()
        field.performTextInput("Area ")
        composeRule.onNodeWithTag(MathSymbolRowTag).assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Formula").performClick()
        assertEquals("Area \\(\\)", state.text.toString())
        // In the empty formula: the row is there, the preview waits for some TeX.
        composeRule.onNodeWithTag(MathSymbolRowTag).assertExists()
        composeRule.onNodeWithTag(FormulaPreviewTag).assertDoesNotExist()

        composeRule.onNodeWithContentDescription("Fraction").performClick()
        assertEquals("Area \\(\\frac{}{}\\)", state.text.toString())
        assertEquals(TextRange(13), state.selection, "the cursor is in the first brace")
        field.assertIsFocused()
        preview("\\frac{}{}").assertExists()

        field.performTextInput("a")
        composeRule.mainClock.advanceTimeBy(PREVIEW_DELAY_MS + 50)
        preview("\\frac{a}{}").assertExists()

        // Out of the formula, both go.
        field.performTextInputSelection(TextRange(2))
        composeRule.onNodeWithTag(MathSymbolRowTag).assertDoesNotExist()
        composeRule.onNodeWithTag(FormulaPreviewTag).assertDoesNotExist()
    }

    @Test
    fun theKeysTypeTexAsOneStepOfUndo() {
        setUp()
        val field = composeRule.onNodeWithText("Front")
        field.performClick()
        field.performTextInput("\\(2\\)")
        field.performTextInputSelection(TextRange(3))

        composeRule.onNodeWithContentDescription("Multiplication dot").performClick()
        assertEquals("\\(2\\cdot \\)", state.text.toString())
        composeRule.onNodeWithContentDescription("Greek letters").performClick()
        composeRule.onNodeWithContentDescription("pi").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Capital sigma").performScrollTo().performClick()
        assertEquals("\\(2\\cdot \\pi \\Sigma \\)", state.text.toString())
        field.assertIsFocused()

        composeRule.onNodeWithContentDescription("Back to symbols").performClick()
        composeRule.onNodeWithContentDescription("Superscript").performClick()
        assertEquals("\\(2\\cdot \\pi \\Sigma ^{}\\)", state.text.toString())

        composeRule.runOnIdle { state.undoState.undo() }
        assertEquals("\\(2\\cdot \\pi \\Sigma \\)", state.text.toString())
    }
}
