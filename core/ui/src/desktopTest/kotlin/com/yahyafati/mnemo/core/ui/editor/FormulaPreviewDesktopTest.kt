package com.yahyafati.mnemo.core.ui.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.ui.platform.desktop.ProvideDesktopPlatform
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals

/**
 * The live formula preview on a computer (editing roadmap E7): drawn by JLaTeXMath under the field while the cursor is
 * in a formula. A computer's keyboard has every symbol, so the symbol row stays hidden.
 *
 * Record:  ./gradlew :core:ui:recordRoborazziDesktop --tests "*FormulaPreviewDesktopTest*"
 */
@OptIn(ExperimentalTestApi::class)
class FormulaPreviewDesktopTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun theFormulaAtTheCursorIsDrawnUnderTheField() = runDesktopComposeUiTest(width = 480, height = 360) {
        val state = TextFieldState()
        setContent {
            ProvideDesktopPlatform(mediaDirectory = folder.newFolder("media")) {
                MnemoTheme(darkTheme = false) {
                    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                        Column(Modifier.padding(16.dp)) {
                            MarkdownToolbar(state)
                            CardTextField(state, label = "Back", supportingText = "Markdown, \$math\$", modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        waitForIdle()
        val field = onNodeWithText("Back")
        field.performClick()
        field.performTextInput("The roots are ")
        // As the Formula button does, without its tooltip in the picture.
        runOnIdle { state.applyEdit(MarkdownEdits::inlineMath) }
        field.performTextInput("x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}")
        mainClock.advanceTimeBy(PREVIEW_DELAY_MS + 50)
        waitForIdle()

        onNodeWithTag(MathSymbolRowTag).assertDoesNotExist()
        val tex = "x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}"
        // The renderer's picture, described by its TeX.
        onNode(hasContentDescription(tex) and hasAnyAncestor(hasTestTag(FormulaPreviewTag)), useUnmergedTree = true).assertExists()
        onAllNodes(isRoot()).onFirst().captureRoboImage("src/desktopTest/screenshots/editor_formula_preview_light.png")

        field.performTextInputSelection(TextRange(3))
        waitForIdle()
        onNodeWithTag(FormulaPreviewTag).assertDoesNotExist()
        assertEquals("The roots are \\($tex\\)", state.text.toString())
    }
}
