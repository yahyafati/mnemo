package com.yahyafati.mnemo.core.ui.card

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yahyafati.mnemo.core.designsystem.component.MnemoIconButton
import com.yahyafati.mnemo.core.designsystem.icon.MnemoIcons
import com.yahyafati.mnemo.core.designsystem.platform.LocalPlatformCapabilities
import com.yahyafati.mnemo.core.designsystem.theme.MnemoTheme
import com.yahyafati.mnemo.core.ui.card.web.LocalMathRenderer
import com.yahyafati.mnemo.core.ui.resources.Res
import com.yahyafati.mnemo.core.ui.resources.core_ui_formula_close
import com.yahyafati.mnemo.core.ui.resources.core_ui_formula_fit
import com.yahyafati.mnemo.core.ui.resources.core_ui_formula_gestures
import com.yahyafati.mnemo.core.ui.resources.core_ui_formula_keys
import com.yahyafati.mnemo.core.ui.resources.core_ui_formula_open
import com.yahyafati.mnemo.core.ui.resources.core_ui_formula_title
import com.yahyafati.mnemo.core.ui.resources.core_ui_formula_zoom_in
import com.yahyafati.mnemo.core.ui.resources.core_ui_formula_zoom_out
import com.yahyafati.mnemo.core.ui.zoom.ZoomState
import com.yahyafati.mnemo.core.ui.zoom.zoomGestures
import org.jetbrains.compose.resources.stringResource
import kotlin.math.min

/**
 * The button at the end of a long formula that shows it full screen (editing roadmap E3, ADR 0016). Nothing where the
 * card has no viewer ([LocalLongFormulas] is null).
 */
@Composable
fun FormulaButton(formula: Formula, modifier: Modifier = Modifier) {
    val formulas = LocalLongFormulas.current ?: return
    val colors = MaterialTheme.colorScheme
    MnemoIconButton(
        icon = MnemoIcons.OpenInFull,
        contentDescription = stringResource(Res.string.core_ui_formula_open),
        onClick = { formulas.open(formula) },
        modifier = modifier.size(FORMULA_BUTTON_SIZE),
        iconModifier = Modifier.size(18.dp),
        colors = IconButtonDefaults.iconButtonColors(containerColor = colors.surfaceContainerLow, contentColor = colors.onSurfaceVariant),
    )
}

/** How big [FormulaButton] is. */
val FORMULA_BUTTON_SIZE = 36.dp

/**
 * A formula full screen, in a window of its own (editing roadmap E3, ADR 0016): it starts fitted to the window (never
 * larger than [FORMULA_SIZE]), and pinch, drag, the wheel, a double tap, the buttons and the keys (+ / − / 0, the
 * arrows) zoom and move it. Esc, Back or the button close it.
 */
@Composable
fun FormulaViewer(formula: Formula, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            FormulaViewerContent(formula, onDismiss)
        }
    }
}

/** The viewer without its window, so it can be shown (and tested) on its own. */
@Composable
fun FormulaViewerContent(
    formula: Formula,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    zoom: ZoomState = remember(formula) { ZoomState() },
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalPlatformCapabilities.current.keyboardAndMouse
    // The keys work wherever the focus is in this window; it starts on the formula so they work at once.
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(modifier.fillMaxSize().onKeyEvent { zoom.onKey(it, arrowsPan = true) }) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MnemoTheme.spacing.sm, vertical = MnemoTheme.spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MnemoIconButton(
                icon = MnemoIcons.Close,
                contentDescription = stringResource(Res.string.core_ui_formula_close),
                onClick = onDismiss,
                shortcut = "Esc",
            )
            Text(
                text = stringResource(Res.string.core_ui_formula_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f).padding(start = MnemoTheme.spacing.sm),
            )
            MnemoIconButton(
                icon = MnemoIcons.ZoomOut,
                contentDescription = stringResource(Res.string.core_ui_formula_zoom_out),
                onClick = { zoom.zoom(1f / ZoomState.KEY_ZOOM) },
                enabled = zoom.canZoomOut,
                shortcut = "−",
            )
            MnemoIconButton(
                icon = MnemoIcons.FitScreen,
                contentDescription = stringResource(Res.string.core_ui_formula_fit),
                onClick = { zoom.reset() },
                enabled = zoom.canZoomOut,
                shortcut = "0",
            )
            MnemoIconButton(
                icon = MnemoIcons.ZoomIn,
                contentDescription = stringResource(Res.string.core_ui_formula_zoom_in),
                onClick = { zoom.zoom(ZoomState.KEY_ZOOM) },
                enabled = zoom.canZoomIn,
                shortcut = "+",
            )
        }
        Text(
            text = stringResource(if (keyboard) Res.string.core_ui_formula_keys else Res.string.core_ui_formula_gestures),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = MnemoTheme.spacing.md),
        )
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .focusRequester(focus)
                .focusable(),
        ) {
            FittedFormula(formula, zoom, Modifier.fillMaxSize().padding(MnemoTheme.spacing.lg))
            // Over the formula, so that a WebView under it never takes the touches.
            Box(Modifier.matchParentSize().testTag(FORMULA_VIEWER_GESTURES).zoomGestures(zoom))
        }
    }
}

/** The test tag of the area that takes the viewer's gestures. */
const val FORMULA_VIEWER_GESTURES = "formulaViewerGestures"

/** How large the viewer draws a formula before it is fitted to the window or zoomed. */
val FORMULA_SIZE = 30.sp

/**
 * The formula at [FORMULA_SIZE], as wide as it is, made smaller to fit the space if it is larger ([ZoomState] counts from
 * there), centered, then zoomed and moved by [zoom]. Scaling happens in the drawing layer, so zooming lays out nothing.
 */
@Composable
private fun FittedFormula(formula: Formula, zoom: ZoomState, modifier: Modifier) {
    val renderer = LocalMathRenderer.current
    val color = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = FORMULA_SIZE, lineHeight = FORMULA_SIZE * 1.4f)
    Layout(
        content = { renderer.RenderFormula(formula.tex, formula.display, style, color, Modifier) },
        modifier = modifier,
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(Constraints())
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val fit = if (placeable.width <= 0 || placeable.height <= 0) {
            1f
        } else {
            min(1f, min(width.toFloat() / placeable.width, height.toFloat() / placeable.height))
        }
        layout(width, height) {
            placeable.placeWithLayer((width - placeable.width) / 2, (height - placeable.height) / 2) {
                scaleX = fit * zoom.scale
                scaleY = fit * zoom.scale
                translationX = zoom.offset.x
                translationY = zoom.offset.y
            }
        }
    }
}
