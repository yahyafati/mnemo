package com.yahyafati.mnemo.feature.study.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.ui.card.swipeExclusion
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * `SwipeableCard` leaves a drag that starts in a registered swipe exclusion to the content there (editing roadmap E2,
 * ADR 0016), and swipes on every other drag. The places here register the way `MarkdownText`'s sideways scrollers
 * (the whole element) and `KatexMathRenderer` (rectangles inside the view) do.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class SwipeableCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var left = 0
    private val scrolls = mutableStateOf(true)

    /** A 300 × 400 dp card: a scroller across the top 100 dp, a view below it whose left half (in its pixels) is one. */
    private fun show() = composeRule.setContent {
        MnemoTheme {
            SwipeableCard(
                enabled = true,
                onSwipeLeft = { left++ },
                onSwipeRight = {},
                modifier = Modifier.size(300.dp, 400.dp).testTag(CARD),
            ) {
                Column {
                    Box(Modifier.fillMaxWidth().height(100.dp).testTag(SCROLLER).swipeExclusion(enabled = scrolls.value))
                    Box(Modifier.fillMaxWidth().height(100.dp).testTag(VIEW).swipeExclusion(rects = listOf(Rect(0f, 0f, 150f * DENSITY, 100f * DENSITY))))
                }
            }
        }
    }

    @Test
    fun aDragThatStartsInAnExclusionDoesNotSwipe() {
        show()
        composeRule.onNodeWithTag(SCROLLER).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        assertEquals(0, left)
    }

    @Test
    fun aDragThatStartsInsideARegisteredRectangleDoesNotSwipe() {
        show()
        composeRule.onNodeWithTag(VIEW).performTouchInput { swipe(Offset(140.dp.toPx(), centerY), Offset(0f, centerY)) }
        composeRule.waitForIdle()

        assertEquals(0, left)
    }

    @Test
    fun aDragOutsideTheRectanglesSwipes() {
        show()
        composeRule.onNodeWithTag(VIEW).performTouchInput { swipe(Offset(right - 2f, centerY), Offset(0f, centerY)) }
        composeRule.waitForIdle()

        assertEquals(1, left)
    }

    @Test
    fun aDragBelowThePlacesSwipes() {
        show()
        composeRule.onNodeWithTag(CARD).performTouchInput { swipe(Offset(right - 2f, bottom - 20f), Offset(0f, bottom - 20f)) }
        composeRule.waitForIdle()

        assertEquals(1, left)
    }

    @Test
    fun aPlaceThatNoLongerScrollsSwipesAgain() {
        show()
        scrolls.value = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(SCROLLER).performTouchInput { swipe(Offset(right - 2f, centerY), Offset(0f, centerY)) }
        composeRule.waitForIdle()

        assertEquals(1, left)
    }

    private companion object {
        const val CARD = "card"
        const val SCROLLER = "scroller"
        const val VIEW = "view"

        /** xxhdpi. */
        const val DENSITY = 3f
    }
}
