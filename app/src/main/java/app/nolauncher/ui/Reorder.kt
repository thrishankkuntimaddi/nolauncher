package app.nolauncher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs

/** Drag ≡ to rearrange a short list whose rows can differ in height. */
internal class Reorder(private val keys: () -> List<Any>, private val move: (Any, Int) -> Unit, private val haptic: HapticFeedback) {
    var dragging by mutableStateOf<Any?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    val heights = HashMap<Any, Int>()

    fun start(key: Any) { dragging = key; offset = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }

    fun drag(dy: Float) {
        val key = dragging ?: return
        offset += dy
        val all = keys()
        val by = if (offset > 0) 1 else -1
        val next = all.getOrNull(all.indexOf(key) + by)
        if (next == null) { offset = 0f; return }
        // Past half of the neighbour: swap places with it.
        val h = heights[next] ?: return
        if (abs(offset) > h / 2f) {
            move(key, by)
            offset -= by * h
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun end() { dragging = null; offset = 0f }
}

@Composable
internal fun rememberReorder(keys: () -> List<Any>, move: (Any, Int) -> Unit): Reorder {
    val k by rememberUpdatedState(keys)
    val m by rememberUpdatedState(move)
    val haptic = LocalHapticFeedback.current
    return remember { Reorder({ k() }, { key, by -> m(key, by) }, haptic) }
}

internal fun Modifier.reorderRow(r: Reorder, key: Any): Modifier = this
    .zIndex(if (r.dragging == key) 1f else 0f)
    .onSizeChanged { r.heights[key] = it.height }
    .graphicsLayer { if (r.dragging == key) { translationY = r.offset; alpha = 0.8f } }

@Composable
internal fun DragHandle(r: Reorder, key: Any) {
    Box(
        Modifier.size(48.dp).semantics { contentDescription = "Drag to rearrange" }.pointerInput(key) {
            detectVerticalDragGestures(onDragStart = { r.start(key) }, onDragEnd = { r.end() }, onDragCancel = { r.end() }) { change, dy ->
                change.consume(); r.drag(dy)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            listOf(0.2f, 0.5f, 0.8f).forEach { y ->
                drawLine(Palette.Faint, Offset(0f, size.height * y), Offset(size.width, size.height * y), 1.6.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
internal fun RemoveButton(what: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).quietClick(onClick = onClick).semantics { contentDescription = "Remove $what" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(12.dp)) {
            drawLine(Palette.Muted, Offset.Zero, Offset(size.width, size.height), 1.6.dp.toPx(), StrokeCap.Round)
            drawLine(Palette.Muted, Offset(size.width, 0f), Offset(0f, size.height), 1.6.dp.toPx(), StrokeCap.Round)
        }
    }
}
