package com.yahyafati.mnemo.feature.study.component

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.dragAndDrop
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.model.CardSides
import com.yahyafati.mnemo.core.ui.card.CardFace
import com.yahyafati.mnemo.core.ui.platform.desktop.ProvideDesktopPlatform
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Who gets a sideways drag that starts on a display formula wider than the card, on the desktop (editing roadmap E0,
 * problem 3)? `DisplayMath` scrolls sideways (`horizontalScroll`) inside `SwipeableCard`. A touch drag and a touchpad
 * (or Shift + wheel) scroll reach the innermost scrollable first, so they scroll the formula and the card stays. A
 * **mouse** drag doesn't: Compose's scrollables on the desktop ignore mouse drags, so the card's drag detector takes it
 * and the card is rated (the ignored test, until roadmap E2). A drag on the text swipes, as it should.
 */
@OptIn(ExperimentalTestApi::class)
class SwipeOnFormulaTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val tex = "f(x) = a_0 + a_1 x + a_2 x^2 + a_3 x^3 + a_4 x^4 + a_5 x^5 + a_6 x^6 + a_7 x^7 + a_8 x^8 + a_9 x^9 + a_{10} x^{10}"

    private class Swipes {
        var left = 0
        var largestFraction = 0f
    }

    private fun ComposeUiTest.card(swipes: Swipes) {
        setContent {
            ProvideDesktopPlatform(mediaDirectory = folder.newFolder()) {
                MnemoTheme {
                    SwipeableCard(enabled = true, onSwipeLeft = { swipes.left++ }, onSwipeRight = {}, modifier = Modifier.fillMaxSize()) { fraction ->
                        swipes.largestFraction = maxOf(swipes.largestFraction, abs(fraction()))
                        CardFace(
                            sides = CardSides(front = "Drag on these words.\n\n\\[$tex\\]", back = ""),
                            revealed = false,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.formulaLeft() = onNodeWithContentDescription(tex).getUnclippedBoundsInRoot().left

    @Ignore("Editing roadmap E2: today a mouse drag on a wide formula rates the card (problem 3)")
    @Test
    fun aMouseDragOnAWideFormulaLeavesTheCard() = runDesktopComposeUiTest(width = 400, height = 500) {
        val swipes = Swipes()
        card(swipes)
        onNodeWithContentDescription(tex).performMouseInput {
            dragAndDrop(Offset(300.dp.toPx(), centerY), Offset(60.dp.toPx(), centerY), durationMillis = 400)
        }
        waitForIdle()

        assertEquals(0, swipes.left)
    }

    @Test
    fun aTouchDragOnAWideFormulaScrollsItAndLeavesTheCard() = runDesktopComposeUiTest(width = 400, height = 500) {
        val swipes = Swipes()
        card(swipes)
        val before = formulaLeft()
        onNodeWithContentDescription(tex).performTouchInput {
            swipe(Offset(300.dp.toPx(), centerY), Offset(60.dp.toPx(), centerY), durationMillis = 400)
        }
        waitForIdle()

        assertEquals(0, swipes.left)
        assertTrue(formulaLeft() < before - 100.dp, "the formula scrolled: ${formulaLeft()} < $before")
    }

    @Test
    fun aTouchpadScrollOnAWideFormulaScrollsIt() = runDesktopComposeUiTest(width = 400, height = 500) {
        val swipes = Swipes()
        card(swipes)
        val before = formulaLeft()
        onNodeWithContentDescription(tex).performMouseInput {
            moveTo(Offset(200.dp.toPx(), centerY))
            repeat(5) { scroll(3f, ScrollWheel.Horizontal) }
        }
        waitForIdle()

        assertEquals(0, swipes.left)
        assertEquals(0f, swipes.largestFraction)
        assertTrue(formulaLeft() < before, "the formula scrolled: ${formulaLeft()} < $before")
    }

    @Test
    fun aMouseDragOnTheTextStillSwipes() = runDesktopComposeUiTest(width = 400, height = 500) {
        val swipes = Swipes()
        card(swipes)
        onNodeWithText("Drag on these words.").performMouseInput {
            dragAndDrop(Offset(right - 10f, centerY), Offset(right - 10f - 300.dp.toPx(), centerY), durationMillis = 400)
        }
        waitForIdle()

        assertEquals(1, swipes.left)
    }
}
