package com.yahyafati.mnemo.core.ui.card

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.model.CardSides
import com.yahyafati.mnemo.core.ui.card.samples.MathSamples
import com.yahyafati.mnemo.core.ui.platform.desktop.ProvideDesktopPlatform
import com.yahyafati.mnemo.core.ui.zoom.ZoomState
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The full-screen formula viewer (editing roadmap E3, ADR 0016) on the desktop: its buttons and keys zoom and move the
 * formula, a double click fits it again, and Close closes it. Also the buttons a card puts at the end of its long
 * formulas, and only where the card has a viewer.
 *
 * Record:  ./gradlew :core:ui:recordRoborazziDesktop --tests "*FormulaViewerTest*"
 */
@OptIn(ExperimentalTestApi::class)
class FormulaViewerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val long = Formula(MathSamples.longDisplay.tex, display = true)

    private fun ComposeUiTest.viewer(zoom: ZoomState, formula: Formula = long, onDismiss: () -> Unit = {}) {
        setContent {
            ProvideDesktopPlatform(mediaDirectory = folder.newFolder()) {
                MnemoTheme(darkTheme = false) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                        FormulaViewerContent(formula, onDismiss, zoom = zoom)
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.press(key: Key, shift: Boolean = false) {
        waitForIdle()
        onAllNodes(isRoot()).onFirst().performKeyInput {
            if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key)
        }
        waitForIdle()
    }

    @Test
    fun theButtonsZoomAndFit() = runDesktopComposeUiTest(width = 480, height = 640) {
        val zoom = ZoomState()
        viewer(zoom)
        onNodeWithContentDescription("Zoom out").assertIsNotEnabled()
        onNodeWithContentDescription("Fit to window").assertIsNotEnabled()

        onNodeWithContentDescription("Zoom in").performClick()
        onNodeWithContentDescription("Zoom in").performClick()
        waitForIdle()
        assertEquals(ZoomState.KEY_ZOOM * ZoomState.KEY_ZOOM, zoom.scale, 0.001f)
        onNodeWithContentDescription("Zoom out").assertIsEnabled()

        onNodeWithContentDescription("Zoom out").performClick()
        waitForIdle()
        assertEquals(ZoomState.KEY_ZOOM, zoom.scale, 0.001f)

        onNodeWithContentDescription("Fit to window").performClick()
        waitForIdle()
        assertEquals(1f, zoom.scale)
        onNodeWithContentDescription("Fit to window").assertIsNotEnabled()
    }

    @Test
    fun theKeysZoomMoveAndFit() = runDesktopComposeUiTest(width = 480, height = 640) {
        val zoom = ZoomState()
        viewer(zoom)
        press(Key.Equals)
        press(Key.Equals)
        assertEquals(ZoomState.KEY_ZOOM * ZoomState.KEY_ZOOM, zoom.scale, 0.001f)
        press(Key.Minus)
        assertEquals(ZoomState.KEY_ZOOM, zoom.scale, 0.001f)

        // The arrows move it, with or without Shift (there are no pages to turn here).
        press(Key.DirectionRight)
        press(Key.DirectionDown, shift = true)
        assertTrue(zoom.offset.x < 0f && zoom.offset.y < 0f, "moved: ${zoom.offset}")

        press(Key.Zero)
        assertEquals(1f, zoom.scale)
        assertEquals(Offset.Zero, zoom.offset)
    }

    @Test
    fun aDoubleClickFitsAgain() = runDesktopComposeUiTest(width = 480, height = 640) {
        val zoom = ZoomState()
        viewer(zoom)
        zoom.zoom(3f)
        onNodeWithTag(FORMULA_VIEWER_GESTURES).performMouseInput { doubleClick() }
        waitForIdle()
        assertEquals(1f, zoom.scale)
    }

    @Test
    fun closeCloses() = runDesktopComposeUiTest(width = 480, height = 640) {
        var closed = 0
        viewer(ZoomState(), onDismiss = { closed++ })
        onNodeWithContentDescription("Close").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun aLongFormulaFitsTheWindow() = runDesktopComposeUiTest(width = 480, height = 640) {
        viewer(ZoomState())
        onRoot().captureRoboImage("src/desktopTest/screenshots/formula_viewer_long.png")
    }

    @Test
    fun aZoomedFormulaIsSharp() = runDesktopComposeUiTest(width = 480, height = 640) {
        val zoom = ZoomState()
        viewer(zoom)
        zoom.zoom(4f)
        waitForIdle()
        onRoot().captureRoboImage("src/desktopTest/screenshots/formula_viewer_zoomed.png")
    }

    @Test
    fun aTallFormulaIsDrawnLarge() = runDesktopComposeUiTest(width = 480, height = 640) {
        viewer(ZoomState(), formula = Formula(MathSamples.matrix.tex, display = true))
        onRoot().captureRoboImage("src/desktopTest/screenshots/formula_viewer_matrix.png")
    }

    @Test
    fun aCardWithAViewerPutsAButtonAtTheEndOfEachLongFormula() = runDesktopComposeUiTest(width = 400, height = 760) {
        val formulas = LongFormulas()
        val opened = mutableListOf<Formula>()
        formulas.onOpen = { opened += it }
        card(formulas, MathSamples.longDisplay.card + "\n\n" + MathSamples.fractionAtLineEnd.card)
        onRoot().captureRoboImage("src/desktopTest/screenshots/card_math_formula_buttons.png")

        // The sample has the formula twice; the fraction fits and gets none.
        val buttons = onAllNodesWithContentDescription("Show formula full screen")
        assertEquals(2, buttons.fetchSemanticsNodes().size)
        assertTrue(formulas.isNotEmpty())
        buttons.onFirst().performClick()
        assertEquals(listOf(long), opened)

        assertTrue(formulas.openFirst())
        assertEquals(listOf(long, long), opened)
    }

    @Test
    fun aCardWithoutAViewerHasNoButtons() = runDesktopComposeUiTest(width = 400, height = 760) {
        card(formulas = null, MathSamples.longDisplay.card)
        assertEquals(0, onAllNodesWithContentDescription("Show formula full screen").fetchSemanticsNodes().size)
    }

    @Test
    fun aCardWhoseFormulasFitHasNone() = runDesktopComposeUiTest(width = 400, height = 760) {
        val formulas = LongFormulas()
        card(formulas, MathSamples.fractionAtLineEnd.card + "\n\n" + MathSamples.sum.card)
        assertEquals(0, onAllNodesWithContentDescription("Show formula full screen").fetchSemanticsNodes().size)
        assertTrue(!formulas.isNotEmpty())
        assertTrue(!formulas.openFirst())
    }

    private fun ComposeUiTest.card(formulas: LongFormulas?, text: String) {
        setContent {
            ProvideDesktopPlatform(mediaDirectory = folder.newFolder()) {
                MnemoTheme(darkTheme = false) {
                    CompositionLocalProvider(LocalLongFormulas provides formulas) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                            CardFace(sides = CardSides(front = text, back = ""), revealed = false, modifier = Modifier.padding(24.dp))
                        }
                    }
                }
            }
        }
        waitForIdle()
    }
}
