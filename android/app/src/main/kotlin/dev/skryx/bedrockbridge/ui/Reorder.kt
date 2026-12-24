package dev.skryx.bedrockbridge.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.toOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The card held down and moved around the list. Its place changes as soon as it is above another one. */
class Reorder(private val grid: LazyGridState, private val scope: CoroutineScope, private val edge: Float) {
    /** The key of the lifted card. */
    var lifted by mutableStateOf<String?>(null)
        private set

    /** Where the lifted card is drawn: it follows the finger, not its place in the list. */
    private val position = Animatable(Offset.Zero, Offset.VectorConverter)
    private var moved = false

    private fun card(key: String?): LazyGridItemInfo? = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    /** How far from its place the card is drawn. */
    fun shift(key: String): Offset {
        if (key != lifted) return Offset.Zero
        return card(key)?.let { position.value - it.offset.toOffset() } ?: Offset.Zero
    }

    fun lift(key: String) {
        val card = card(key) ?: return
        moved = false
        lifted = key
        scope.launch { position.snapTo(card.offset.toOffset()) }
    }

    fun drag(amount: Offset, onMove: (from: String, to: String) -> Unit) {
        moved = true
        scope.launch {
            position.snapTo(position.value + amount)
            settle(onMove)
        }
    }

    private fun settle(onMove: (from: String, to: String) -> Unit) {
        val key = lifted ?: return
        val card = card(key) ?: return
        val x = position.value.x + card.size.width / 2
        val y = position.value.y + card.size.height / 2
        val below = grid.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != key && it.key is String && x.toInt() in it.offset.x..it.offset.x + it.size.width &&
                y.toInt() in it.offset.y..it.offset.y + it.size.height
        } ?: return
        // Otherwise the list would scroll to follow the first card, if that is the one moving.
        grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
        onMove(key, below.key as String)
    }

    /** Returns false if the card never moved: it was only held down. */
    fun drop(): Boolean {
        val key = lifted
        scope.launch {
            card(key)?.let { position.animateTo(it.offset.toOffset()) }
            if (lifted == key) lifted = null
        }
        return moved
    }

    /** Near the edges the list scrolls by itself. */
    suspend fun scrollAtTheEdges(onMove: (from: String, to: String) -> Unit) {
        while (true) {
            withFrameNanos {}
            val card = card(lifted) ?: continue
            if (!moved) continue
            val top = position.value.y - grid.layoutInfo.viewportStartOffset
            val bottom = grid.layoutInfo.viewportEndOffset - position.value.y - card.size.height
            val pull = if (top < edge) top - edge else if (bottom < edge) edge - bottom else continue
            if (grid.scrollBy((pull / 8).coerceIn(-edge / 4, edge / 4)) != 0f) settle(onMove)
        }
    }
}

@Composable
fun rememberReorder(grid: LazyGridState, edge: Float, onMove: (from: String, to: String) -> Unit): Reorder {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val reorder = remember(grid, edge) { Reorder(grid, scope, edge) }
    LaunchedEffect(reorder, reorder.lifted != null) {
        if (reorder.lifted != null) reorder.scrollAtTheEdges { from, to -> move(from, to) }
    }
    return reorder
}

/** Held down, the card lifts and can be moved; if it is let go where it was, [onHold] follows. */
@Composable
fun Modifier.liftable(key: String, reorder: Reorder, onMove: (from: String, to: String) -> Unit, onHold: () -> Unit): Modifier {
    val touch = LocalHapticFeedback.current
    val move by rememberUpdatedState(onMove)
    val hold by rememberUpdatedState(onHold)
    return pointerInput(key, reorder) {
        detectDragGesturesAfterLongPress(
            onDragStart = {
                touch.performHapticFeedback(HapticFeedbackType.LongPress)
                reorder.lift(key)
            },
            onDrag = { change, amount ->
                change.consume()
                reorder.drag(amount) { from, to -> move(from, to) }
            },
            onDragEnd = { if (!reorder.drop()) hold() },
            onDragCancel = { reorder.drop() },
        )
    }
}
