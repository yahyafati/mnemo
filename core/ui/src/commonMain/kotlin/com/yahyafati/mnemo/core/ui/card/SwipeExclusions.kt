package com.yahyafati.mnemo.core.ui.card

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo

/**
 * Where a sideways drag belongs to the content instead of to the card it is on (editing roadmap E2, ADR 0016): a
 * formula or a code block wider than the card scrolls sideways under the finger, so a swipe that starts on it must
 * not rate the card. Content marks those places with [swipeExclusion]; the card, which provides the registry through
 * [LocalSwipeExclusions], detects its swipe with [horizontalSwipe] and doesn't start one for a drag that begins in
 * one of them. A vertical drag is the card's scroll either way.
 *
 * Plain state on purpose: the places are asked for when a finger goes down, never read while composing, so
 * scrolling the card recomposes nothing. Each place is kept as its node's [LayoutCoordinates] and looked up then, in
 * window coordinates and clipped to what is visible ([boundsInWindow]).
 */
class SwipeExclusions {
    private val places = LinkedHashMap<Any, Place>()

    private class Place(val coordinates: LayoutCoordinates, val rects: List<Rect>?)

    internal fun put(owner: Any, coordinates: LayoutCoordinates, rects: List<Rect>?) {
        places[owner] = Place(coordinates, rects)
    }

    internal fun remove(owner: Any) {
        places.remove(owner)
    }

    /** Whether a drag that starts at [windowPosition] belongs to the content there. */
    fun contains(windowPosition: Offset): Boolean = places.values.any { place ->
        val coordinates = place.coordinates
        if (!coordinates.isAttached) return@any false
        val visible = coordinates.boundsInWindow()
        if (!visible.contains(windowPosition)) return@any false
        val rects = place.rects ?: return@any true
        val local = coordinates.windowToLocal(windowPosition)
        rects.any { it.contains(local) }
    }
}

/** The registry of the card this content is on; null where nothing swipes (the editor's preview, the browser). */
val LocalSwipeExclusions = staticCompositionLocalOf<SwipeExclusions?> { null }

/**
 * Marks this element, or the [rects] inside it (in its own pixels), as a place where a sideways drag belongs to it
 * and not to the card (see [SwipeExclusions]). Pass [enabled] = false when nothing scrolls, so that a formula that
 * fits doesn't keep the card from swiping.
 */
fun Modifier.swipeExclusion(enabled: Boolean = true, rects: List<Rect>? = null): Modifier =
    this then SwipeExclusionElement(enabled, rects)

private data class SwipeExclusionElement(val enabled: Boolean, val rects: List<Rect>?) : ModifierNodeElement<SwipeExclusionNode>() {
    override fun create() = SwipeExclusionNode(enabled, rects)

    override fun update(node: SwipeExclusionNode) {
        node.enabled = enabled
        node.rects = rects
        node.refresh()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "swipeExclusion"
        properties["enabled"] = enabled
        properties["rects"] = rects
    }
}

private class SwipeExclusionNode(var enabled: Boolean, var rects: List<Rect>?) :
    Modifier.Node(), LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var registry: SwipeExclusions? = null
    private var coordinates: LayoutCoordinates? = null

    override fun onAttach() {
        registry = currentValueOf(LocalSwipeExclusions)
    }

    override fun onDetach() {
        registry?.remove(this)
        registry = null
        coordinates = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        refresh()
    }

    fun refresh() {
        val registry = registry ?: return
        val coordinates = coordinates
        if (enabled && coordinates != null) registry.put(this, coordinates, rects) else registry.remove(this)
    }
}

/**
 * Detects a horizontal drag on this element as `detectHorizontalDragGestures` does (every change of a drag consumed,
 * [onDrag] with the distance moved), except that a drag that starts in one of [exclusions]' places is left alone: none
 * of its events is consumed, so the content there (a `horizontalScroll`, a WebView) keeps it.
 */
fun Modifier.horizontalSwipe(
    exclusions: SwipeExclusions?,
    enabled: Boolean = true,
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (Float) -> Unit,
): Modifier = if (!enabled) this else this then HorizontalSwipeElement(exclusions, onDragEnd, onDragCancel, onDrag)

private data class HorizontalSwipeElement(
    val exclusions: SwipeExclusions?,
    val onDragEnd: () -> Unit,
    val onDragCancel: () -> Unit,
    val onDrag: (Float) -> Unit,
) : ModifierNodeElement<HorizontalSwipeNode>() {
    override fun create() = HorizontalSwipeNode(exclusions, onDragEnd, onDragCancel, onDrag)

    override fun update(node: HorizontalSwipeNode) {
        node.exclusions = exclusions
        node.onDragEnd = onDragEnd
        node.onDragCancel = onDragCancel
        node.onDrag = onDrag
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "horizontalSwipe"
    }
}

private class HorizontalSwipeNode(
    var exclusions: SwipeExclusions?,
    var onDragEnd: () -> Unit,
    var onDragCancel: () -> Unit,
    var onDrag: (Float) -> Unit,
) : DelegatingNode(), LayoutAwareModifierNode {
    private var coordinates: LayoutCoordinates? = null

    init {
        delegate(SuspendingPointerInputModifierNode { detect() })
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    private suspend fun PointerInputScope.detect() = awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val coordinates = coordinates?.takeIf { it.isAttached }
        // The pointer's position is in this element's own space, after the card's graphicsLayer.
        if (coordinates != null && exclusions?.contains(coordinates.localToWindow(down.position)) == true) return@awaitEachGesture
        var overSlop = 0f
        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            change.consume()
            overSlop = over
        } ?: return@awaitEachGesture
        onDrag(overSlop)
        val finished = horizontalDrag(drag.id) { change ->
            onDrag(change.positionChange().x)
            change.consume()
        }
        if (finished) onDragEnd() else onDragCancel()
    }
}
