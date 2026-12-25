package io.github.testertanim.pulsewave.ui.common

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.zIndex
import io.github.testertanim.pulsewave.R

/** The fastest the list scrolls, in pixels a frame, while a row is held at its edge. */
private const val MAX_SCROLL_STEP = 24f

/** What a row needs so that it can be moved. */
class MoveHandle(
    /** Put on the part of the row that is dragged. */
    val drag: Modifier,
    /** The same moves for TalkBack, which cannot drag. Put on the row itself. */
    val actions: List<CustomAccessibilityAction>,
)

/**
 * A list whose rows can be dragged into another order. [onMove] is called once, when a row
 * has been let go somewhere else.
 */
@Composable
fun <T : Any> ReorderableList(
    items: List<T>,
    /** Must be different for every row, and something a Bundle can hold. */
    key: (T) -> Any,
    onMove: (item: T, toIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    header: (@Composable () -> Unit)? = null,
    row: @Composable (item: T, move: MoveHandle) -> Unit,
) {
    // The order as it looks while a row is being dragged.
    val shown = remember(items) { mutableStateOf(items) }
    val reorder = remember(state) { Reorder<T>(state) }
    SideEffect { reorder.bind(items, shown, key, onMove) }

    LaunchedEffect(reorder.dragged) {
        while (reorder.dragged != null) {
            withFrameNanos {}
            reorder.scrollAtTheEdge()
        }
    }

    // Looked up once, as a queue can hold thousands of songs.
    val places = remember(items) {
        items.withIndex().associate { (index, item) -> key(item) to index }
    }
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    LazyColumn(modifier, state) {
        if (header != null) item { header() }
        items(shown.value, key = key) { item ->
            val itemKey = key(item)
            val index = places[itemKey] ?: -1
            val move = MoveHandle(
                drag = Modifier.pointerInput(itemKey) {
                    detectVerticalDragGestures(
                        onDragStart = { reorder.start(itemKey) },
                        onDragEnd = reorder::drop,
                        onDragCancel = reorder::cancel,
                    ) { change, amount ->
                        change.consume()
                        reorder.dragBy(amount)
                    }
                },
                actions = buildList {
                    if (index > 0) {
                        add(CustomAccessibilityAction(up) { onMove(item, index - 1); true })
                    }
                    if (index in 0 until items.lastIndex) {
                        add(CustomAccessibilityAction(down) { onMove(item, index + 1); true })
                    }
                },
            )
            Box(
                if (reorder.dragged == itemKey) {
                    Modifier
                        .zIndex(1f)
                        .graphicsLayer { translationY = reorder.offset }
                } else {
                    Modifier.animateItem()
                },
            ) {
                row(item, move)
            }
        }
    }
}

/** The state of one drag. */
private class Reorder<T : Any>(private val list: LazyListState) {
    private var items: List<T> = emptyList()
    private lateinit var shown: MutableState<List<T>>
    private lateinit var key: (T) -> Any
    private lateinit var onMove: (T, Int) -> Unit

    var dragged by mutableStateOf<Any?>(null)
        private set

    /** How far the dragged row is drawn from the place it takes in the list. */
    var offset by mutableFloatStateOf(0f)
        private set

    /** The row's place after the last swap, until the list has been laid out again. */
    private var awaiting = -1

    fun bind(
        items: List<T>,
        shown: MutableState<List<T>>,
        key: (T) -> Any,
        onMove: (T, Int) -> Unit,
    ) {
        this.items = items
        this.shown = shown
        this.key = key
        this.onMove = onMove
    }

    fun start(row: Any) {
        dragged = row
        offset = 0f
        awaiting = -1
    }

    fun dragBy(amount: Float) {
        offset += amount
        swapIfOverAnother()
    }

    fun drop() {
        val row = dragged ?: return
        val from = items.indexOfFirst { key(it) == row }
        val to = shown.value.indexOfFirst { key(it) == row }
        end()
        if (from >= 0 && to >= 0 && from != to) onMove(items[from], to)
    }

    fun cancel() {
        shown.value = items
        end()
    }

    suspend fun scrollAtTheEdge() {
        val own = info(dragged) ?: return
        val layout = list.layoutInfo
        val top = own.offset + offset
        val bottom = top + own.size
        val end = layout.viewportEndOffset - layout.afterContentPadding
        val beyond = when {
            top < layout.viewportStartOffset -> top - layout.viewportStartOffset
            bottom > end -> bottom - end
            else -> return
        }
        // The row's place scrolls away under the finger, so the offset makes up for it.
        offset += list.scrollBy(beyond.coerceIn(-MAX_SCROLL_STEP, MAX_SCROLL_STEP))
        swapIfOverAnother()
    }

    private fun end() {
        dragged = null
        offset = 0f
        awaiting = -1
    }

    private fun info(row: Any?) = list.layoutInfo.visibleItemsInfo.find { it.key == row }

    /** Changes places with the row that the middle of the dragged one is over. */
    private fun swapIfOverAnother() {
        val own = info(dragged) ?: return
        if (awaiting >= 0 && own.index != awaiting) return
        awaiting = -1
        val middle = own.offset + offset + own.size / 2
        val other = list.layoutInfo.visibleItemsInfo.find {
            it.key != dragged && middle >= it.offset && middle < it.offset + it.size
        } ?: return
        val order = shown.value
        val from = order.indexOfFirst { key(it) == dragged }
        val to = order.indexOfFirst { key(it) == other.key }
        // The header is not one of the rows.
        if (from < 0 || to < 0) return
        val newPlace = if (to > from) other.offset + other.size - own.size else other.offset
        val first = list.firstVisibleItemIndex
        // The list would otherwise scroll to keep the same row at its top.
        if (own.index == first || other.index == first) {
            list.requestScrollToItem(first, list.firstVisibleItemScrollOffset)
        }
        shown.value = order.toMutableList().apply { add(to, removeAt(from)) }
        offset -= newPlace - own.offset
        awaiting = other.index
    }
}
