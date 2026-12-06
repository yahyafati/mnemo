package com.yahyafati.mnemo.core.ui.zoom

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

/**
 * How far a large view is zoomed and moved: a PDF page (PDF P8) or a formula (editing roadmap E3). [scale] counts from
 * the view's own fit (1, the whole thing in the window) up to [MAX_ZOOM]; [offset] is in pixels and only moves a view
 * that is zoomed in. Hoisted so that the keys ([onKey]), the buttons, the wheel and a pinch ([zoomGestures]) all drive
 * the same state.
 */
@Stable
class ZoomState {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set

    val canZoomIn: Boolean get() = scale < MAX_ZOOM
    val canZoomOut: Boolean get() = scale > 1f

    fun zoom(factor: Float) {
        scale = (scale * factor).coerceIn(1f, MAX_ZOOM)
        if (scale == 1f) offset = Offset.Zero
    }

    fun pan(by: Offset) {
        if (scale > 1f) offset += by
    }

    /** Back to the fit: the whole view in the window. */
    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    /**
     * The zoom keys: + and − zoom, 0 fits, and Shift + an arrow moves a view that is zoomed in ([arrowsPan]: the arrows
     * without Shift too). Returns false for any other key, and for an arrow that has nothing to move, so the caller can
     * give it another meaning (the PDF viewer turns pages with ← and →).
     */
    fun onKey(event: KeyEvent, arrowsPan: Boolean = false): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val pan = event.key.pan()
        when {
            pan != null -> if ((event.isShiftPressed || arrowsPan) && scale > 1f) pan(pan) else return false
            event.key in ZOOM_IN_KEYS -> zoom(KEY_ZOOM)
            event.key in ZOOM_OUT_KEYS -> zoom(1f / KEY_ZOOM)
            event.key == Key.Zero || event.key == Key.NumPad0 -> reset()
            else -> return false
        }
        return true
    }

    companion object {
        const val MAX_ZOOM = 5f

        /** How much + and − (and the viewers' zoom buttons) zoom by. */
        const val KEY_ZOOM = 1.25f
        internal const val WHEEL_STEP = 1.15f
        internal const val KEY_PAN = 80f
    }
}

/** The way an arrow key moves a zoomed view, or null for any other key. */
private fun Key.pan(): Offset? = when (this) {
    Key.DirectionLeft -> Offset(ZoomState.KEY_PAN, 0f)
    Key.DirectionRight -> Offset(-ZoomState.KEY_PAN, 0f)
    Key.DirectionUp -> Offset(0f, ZoomState.KEY_PAN)
    Key.DirectionDown -> Offset(0f, -ZoomState.KEY_PAN)
    else -> null
}

private val ZOOM_IN_KEYS = setOf(Key.Plus, Key.Equals, Key.NumPadAdd)
private val ZOOM_OUT_KEYS = setOf(Key.Minus, Key.NumPadSubtract)

/**
 * Pinch to zoom and drag to move [zoom], the mouse wheel zooms (on the desktop, where a pinch is rare), and a double
 * tap goes back to the fit. Draw the content with [zoom]'s scale and offset (`graphicsLayer`).
 */
fun Modifier.zoomGestures(zoom: ZoomState): Modifier = this
    .pointerInput(zoom) { detectTapGestures(onDoubleTap = { zoom.reset() }) }
    .pointerInput(zoom) {
        detectTransformGestures { _, pan, factor, _ ->
            zoom.zoom(factor)
            zoom.pan(pan)
        }
    }
    .pointerInput(zoom) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Scroll) {
                    val delta = event.changes.first().scrollDelta.y
                    if (delta != 0f) zoom.zoom(if (delta < 0) ZoomState.WHEEL_STEP else 1f / ZoomState.WHEEL_STEP)
                    event.changes.forEach { it.consume() }
                }
            }
        }
    }
