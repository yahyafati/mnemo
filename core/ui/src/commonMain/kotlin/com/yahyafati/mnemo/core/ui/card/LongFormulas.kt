package com.yahyafati.mnemo.core.ui.card

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.dp

/** One formula, as the card's text has it: its TeX and whether it is display math (`\[…\]`, `$$…$$`). */
@Immutable
data class Formula(val tex: String, val display: Boolean) {
    companion object {
        /** For `rememberSaveable`: an open viewer stays open when the phone turns. */
        val Saver: Saver<Formula?, Any> = Saver(
            save = { formula -> formula?.let { listOf(it.tex, it.display) } },
            restore = { saved -> (saved as List<*>).let { Formula(it[0] as String, it[1] as Boolean) } },
        )
    }
}

/**
 * The formulas on the card showing now that are too big for it: wider than their space (they scroll sideways) or
 * taller than [TALL]. Each gets a button that opens it in the full-screen viewer (editing roadmap E3, ADR 0016), and the
 * study screen opens the first of them with a key ([openFirst]) or an accessibility action ([isNotEmpty]).
 *
 * Content registers its long formulas with [longFormulas]; the study screen provides the registry through
 * [LocalLongFormulas] and shows the viewer when [onOpen] is called. Where nothing provides it (the editor's preview,
 * the browser), formulas get no button.
 *
 * The list of formulas is snapshot state, so the card's accessibility action can follow it; it is written only when
 * the formulas change, never while the card scrolls. Their places are kept as plain [LayoutCoordinates] and only read
 * to find the first one.
 */
class LongFormulas {
    private val formulas = mutableStateMapOf<Any, List<Placed>>()
    private val places = HashMap<Any, LayoutCoordinates>()

    /** What opening a formula does: the study screen shows its viewer. */
    var onOpen: (Formula) -> Unit = {}

    /** A long formula and where it is inside its element, in that element's pixels (null: the whole element). */
    @Immutable
    data class Placed(val formula: Formula, val rect: Rect? = null)

    fun open(formula: Formula) = onOpen(formula)

    /** Whether the card shows a long formula now. Reading it in composition follows the changes. */
    fun isNotEmpty(): Boolean = formulas.values.any { it.isNotEmpty() }

    /** The first long formula in reading order (from the top, then from the start of the line), or null. */
    fun first(): Formula? {
        var best: Formula? = null
        var bestAt = Offset(Float.MAX_VALUE, Float.MAX_VALUE)
        formulas.forEach { (owner, placed) ->
            val coordinates = places[owner]?.takeIf { it.isAttached }
            placed.forEach { item ->
                val at = coordinates?.localToWindow(item.rect?.topLeft ?: Offset.Zero) ?: Offset(Float.MAX_VALUE / 2, Float.MAX_VALUE / 2)
                if (at.y < bestAt.y || (at.y == bestAt.y && at.x < bestAt.x)) {
                    best = item.formula
                    bestAt = at
                }
            }
        }
        return best
    }

    /** Opens [first]; false if there is no long formula. */
    fun openFirst(): Boolean {
        val formula = first() ?: return false
        open(formula)
        return true
    }

    /** Where [owner] is now: plain state, so placing it again (the card scrolls) changes nothing that is observed. */
    internal fun place(owner: Any, coordinates: LayoutCoordinates) {
        places[owner] = coordinates
    }

    internal fun put(owner: Any, placed: List<Placed>) {
        if (placed.isEmpty()) {
            if (owner in formulas) formulas.remove(owner)
        } else if (formulas[owner] != placed) {
            formulas[owner] = placed
        }
    }

    internal fun remove(owner: Any) {
        places.remove(owner)
        if (owner in formulas) formulas.remove(owner)
    }

    companion object {
        /** A formula taller than this is long even when it fits the width (a big matrix, a tall fraction). */
        val TALL = 120.dp
    }
}

/** The registry of the card this content is on; null where formulas get no viewer (see [LongFormulas]). */
val LocalLongFormulas = staticCompositionLocalOf<LongFormulas?> { null }

/** Registers [formulas], the long formulas this element shows, with the card's [LongFormulas] (if any). */
fun Modifier.longFormulas(formulas: List<LongFormulas.Placed>): Modifier = this then LongFormulasElement(formulas)

private data class LongFormulasElement(val formulas: List<LongFormulas.Placed>) : ModifierNodeElement<LongFormulasNode>() {
    override fun create() = LongFormulasNode(formulas)

    override fun update(node: LongFormulasNode) {
        node.formulas = formulas
        node.refresh()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "longFormulas"
        properties["formulas"] = formulas
    }
}

private class LongFormulasNode(var formulas: List<LongFormulas.Placed>) :
    Modifier.Node(), LayoutAwareModifierNode, CompositionLocalConsumerModifierNode {
    private var registry: LongFormulas? = null

    override fun onAttach() {
        registry = currentValueOf(LocalLongFormulas)
        refresh()
    }

    override fun onDetach() {
        registry?.remove(this)
        registry = null
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        registry?.place(this, coordinates)
    }

    fun refresh() {
        registry?.put(this, formulas)
    }
}
