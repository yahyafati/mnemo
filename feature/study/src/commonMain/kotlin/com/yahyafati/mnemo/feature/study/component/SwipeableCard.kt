package com.yahyafati.mnemo.feature.study.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.yahyafati.mnemo.core.ui.card.LocalLongFormulas
import com.yahyafati.mnemo.core.ui.card.LocalSwipeExclusions
import com.yahyafati.mnemo.core.ui.card.LongFormulas
import com.yahyafati.mnemo.core.ui.card.SwipeExclusions
import com.yahyafati.mnemo.core.ui.card.horizontalSwipe
import com.yahyafati.mnemo.feature.study.resources.Res
import com.yahyafati.mnemo.feature.study.resources.feature_study_swipe_again
import com.yahyafati.mnemo.feature.study.resources.feature_study_swipe_good
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Horizontal swipe to answer: left for Again, right for Good. Past 30% of the width the card flies
 * off and the callback fires; otherwise it springs back.
 *
 * The offset lives in an [Animatable] read only inside `graphicsLayer`, so dragging redraws the
 * card without recomposing it. [content] gets the same offset as a fraction of the width (-1…1)
 * for swipe hints. Key this composable by card so each card starts centered.
 *
 * A drag that starts on content that scrolls sideways itself (a formula or code block wider than the card, which
 * registers with [LocalSwipeExclusions]) is left to that content: it scrolls, and the card stays (editing roadmap E2).
 *
 * Swiping isn't available to screen readers, so the same two answers are offered as custom
 * accessibility actions, after [accessibilityActions] (the card's own: showing a long formula). The card provides
 * [longFormulas] to its content ([LocalLongFormulas], editing roadmap E3).
 */
@Composable
internal fun SwipeableCard(
    enabled: Boolean,
    onSwipeLeft: () -> Unit,
    onSwipeRight: () -> Unit,
    modifier: Modifier = Modifier,
    accessibilityActions: List<CustomAccessibilityAction> = emptyList(),
    longFormulas: LongFormulas? = null,
    content: @Composable BoxScope.(swipeFraction: () -> Float) -> Unit,
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableIntStateOf(1) }
    val left by rememberUpdatedState(onSwipeLeft)
    val right by rememberUpdatedState(onSwipeRight)
    val againLabel = stringResource(Res.string.feature_study_swipe_again)
    val goodLabel = stringResource(Res.string.feature_study_swipe_good)
    val exclusions = remember { SwipeExclusions() }

    Box(
        modifier = modifier
            .semantics {
                val swipes = if (enabled) {
                    listOf(
                        CustomAccessibilityAction(againLabel) { left(); true },
                        CustomAccessibilityAction(goodLabel) { right(); true },
                    )
                } else {
                    emptyList()
                }
                if (accessibilityActions.isNotEmpty() || swipes.isNotEmpty()) customActions = accessibilityActions + swipes
            }
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .graphicsLayer {
                translationX = offset.value
                rotationZ = offset.value / width * MAX_ROTATION
            }
            .horizontalSwipe(
                exclusions = exclusions,
                enabled = enabled,
                onDragEnd = {
                    scope.launch {
                        val threshold = width * SWIPE_THRESHOLD
                        when {
                            offset.value > threshold -> {
                                offset.animateTo(width * 1.5f, tween(FLY_OFF_MS))
                                right()
                            }
                            offset.value < -threshold -> {
                                offset.animateTo(-width * 1.5f, tween(FLY_OFF_MS))
                                left()
                            }
                            else -> offset.animateTo(0f, spring())
                        }
                    }
                },
                onDragCancel = { scope.launch { offset.animateTo(0f, spring()) } },
            ) { dragAmount ->
                scope.launch { offset.snapTo(offset.value + dragAmount) }
            },
    ) {
        CompositionLocalProvider(LocalSwipeExclusions provides exclusions, LocalLongFormulas provides longFormulas) {
            content { (offset.value / width).coerceIn(-1f, 1f) }
        }
    }
}

private const val SWIPE_THRESHOLD = 0.3f
private const val MAX_ROTATION = 8f
private const val FLY_OFF_MS = 160
