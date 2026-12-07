package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import com.yahyafati.mnemo.core.designsystem.platform.LocalPlatformCapabilities
import com.yahyafati.mnemo.core.designsystem.platform.PlatformCapabilities
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import org.junit.Test
import kotlin.test.assertEquals

/** The card field's keys and toolbar on a computer (editing roadmap E6). */
@OptIn(ExperimentalTestApi::class)
class CardTextFieldKeysTest {
    private val primaryKey = if (System.getProperty("os.name").startsWith("Mac")) Key.MetaLeft else Key.CtrlLeft

    private fun runWithField(test: androidx.compose.ui.test.ComposeUiTest.(TextFieldState) -> Unit) = runDesktopComposeUiTest(width = 800, height = 600) {
        val state = TextFieldState()
        setContent {
            MnemoTheme {
                CompositionLocalProvider(LocalPlatformCapabilities provides PlatformCapabilities(keyboardAndMouse = true)) {
                    Column {
                        MarkdownToolbar(state)
                        CardTextField(state, label = "Front")
                    }
                }
            }
        }
        waitForIdle()
        test(state)
    }

    private fun androidx.compose.ui.test.ComposeUiTest.press(key: Key, shift: Boolean = false) {
        onAllNodes(isRoot()).onFirst().performKeyInput {
            withKeyDown(primaryKey) {
                if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key)
            }
        }
        waitForIdle()
    }

    @Test
    fun formatKeysWrapTheSelection() = runWithField { state ->
        val field = onNodeWithText("Front")
        field.performTextInput("one two")
        field.performTextInputSelection(TextRange(0, 3))
        press(Key.B)
        assertEquals("**one** two", state.text.toString())
        press(Key.B)
        assertEquals("one two", state.text.toString())

        field.performTextInputSelection(TextRange(4, 7))
        press(Key.I)
        assertEquals("one *two*", state.text.toString())

        field.performTextInputSelection(TextRange(0, 3))
        press(Key.M, shift = true)
        assertEquals("\\(one\\) *two*", state.text.toString())
        press(Key.D, shift = true)
        assertEquals("\\(\\[one\\]\\) *two*", state.text.toString())
    }

    @Test
    fun undoAndRedoByKeyAndByButton() = runWithField { state ->
        val field = onNodeWithText("Front")
        field.performTextInput("word")
        field.performTextInputSelection(TextRange(0, 4))
        onNodeWithContentDescription("Bold").performClick()
        waitForIdle()
        assertEquals("**word**", state.text.toString())

        // The button didn't take the focus: the field's own undo key still works.
        press(Key.Z)
        assertEquals("word", state.text.toString())
        press(Key.Z, shift = true)
        assertEquals("**word**", state.text.toString())

        onNodeWithContentDescription("Undo").performClick()
        waitForIdle()
        assertEquals("word", state.text.toString())
        onNodeWithContentDescription("Redo").performClick()
        waitForIdle()
        assertEquals("**word**", state.text.toString())
    }

    @Test
    fun enterContinuesAList() = runWithField { state ->
        val field = onNodeWithText("Front")
        field.performTextInput("- milk")
        onAllNodes(isRoot()).onFirst().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        field.performTextInput("eggs")
        assertEquals("- milk\n- eggs", state.text.toString())
        // Enter on the empty item ends the list.
        onAllNodes(isRoot()).onFirst().performKeyInput {
            pressKey(Key.Enter)
            pressKey(Key.Enter)
        }
        waitForIdle()
        assertEquals("- milk\n- eggs\n", state.text.toString())
    }
}
