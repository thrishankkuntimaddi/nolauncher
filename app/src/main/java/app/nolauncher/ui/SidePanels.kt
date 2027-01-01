package app.nolauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.nolauncher.data.AppEntry
import kotlin.math.abs
import kotlin.math.sign

/** Width of the strip where home's apps sit as small icons while a panel is open. */
val ICON_STRIP = 76.dp

/** The second icon column, when the to-do list is open. */
private val SECOND_STRIP = 56.dp

/** One row on home and in the panels — shared so names line up with icons. */
val HOME_ROW = 48.dp

/** The panel takes everything except the icon strip (capped on tablets/foldables). */
fun panelWidth(screen: Dp): Dp = min(screen - ICON_STRIP, 520.dp)

/** What the two icon columns take beside the to-do list or the widgets. */
internal fun iconColumns(screen: Dp): Dp = screen - panelWidth(screen) + SECOND_STRIP

/**
 * Both sides work alike, stop by stop. Swiping left: -1 = right panel, -2 = to-do list with the panel's
 * names turned into a second column of icons, -3 = to-do list alone. Swiping right: +1 = left panel,
 * +2 = widgets, +3 = widgets alone. 0 = closed. Home slides aside and stays visible in the remaining
 * strip until the last stop pushes the icons off. Pure black, no tint.
 */
@Composable
fun SidePanels(
    progressNow: () -> Float,
    left: List<AppEntry>,
    right: List<AppEntry>,
    widgets: @Composable () -> Unit,
    todo: @Composable () -> Unit,
    onOpen: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
    onEdit: (leftSide: Boolean) -> Unit,
    onEditWidgets: () -> Unit,
    homeCount: Int,
) {
    // Only which side is open and whether it has landed rebuild anything. The movement itself is read
    // while placing, so each frame of a swipe just shifts what's already drawn.
    val side by remember(progressNow) { derivedStateOf { sign(progressNow()) } }
    val landed by remember(progressNow) { derivedStateOf { abs(progressNow()) >= 1f } }
    if (side == 0f) return
    val fromLeft = side > 0f
    val apps = if (fromLeft) left else right
    // How far the to-do list or the widgets are in, and then how far they have pushed the icons away.
    val second = remember(progressNow) { { (abs(progressNow()) - 1f).coerceIn(0f, 1f) } }
    val alone = remember(progressNow) { { (abs(progressNow()) - 2f).coerceIn(0f, 1f) } }
    val k = remember(second) { { smooth(second()) } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = maxWidth
        val w = panelWidth(screen)
        val icons = iconColumns(screen)

        Box(
            Modifier
                .slide(width = { w }) {
                    val out = w * (1f - abs(progressNow()).coerceAtMost(1f)) + icons * -alone()
                    if (fromLeft) -out else screen - w + out
                }
                .fillMaxHeight()
                .background(Color.Black)
                .pointerInput(fromLeft) { detectTapGestures(onLongPress = { onEdit(fromLeft) }) }
                // Same frame as home, so both columns share one centre line.
                .systemBarsPadding().padding(bottom = BAR_SPACE),
        ) {
            // Rows share home's grid: same height, and when the two lists differ by an odd
            // number of apps, nudge by half a row so every name sits level with an icon.
            val nudge = if ((homeCount - apps.size) % 2 != 0 && homeCount > 0) HOME_ROW / 2 else 0.dp
            Column(
                Modifier
                    .align(if (fromLeft) Alignment.CenterEnd else Alignment.CenterStart)
                    .offset(y = nudge)
                    // Narrows to its own strip, so home's icons beside it stay tappable.
                    .layout { m, c ->
                        val now = (w - (w - SECOND_STRIP) * second()).roundToPx()
                        val placed = m.measure(c.copy(minWidth = now, maxWidth = now))
                        layout(now, placed.height) { placed.place(0, 0) }
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (apps.isEmpty()) {
                    Txt(
                        "Nothing here yet.\nHold to choose apps.",
                        color = Palette.Muted, size = 15.sp,
                        align = TextAlign.Center,
                        modifier = Modifier.graphicsLayer { alpha = 1f - k() },
                    )
                }
                apps.forEach { app -> AppRow(app, k, onOpen, onMenu) }
            }
        }
        // Ready just off the edge as soon as the first panel lands, so the next swipe starts smoothly.
        if (landed) {
            Box(
                Modifier
                    .slide(width = { screen - icons * (1f - alone()) }) {
                        val away = (screen - icons) * (1f - second())
                        if (fromLeft) -away else icons * (1f - alone()) + away
                    }
                    .fillMaxHeight()
                    .background(Color.Black)
                    .then(if (fromLeft) Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { onEditWidgets() }) } else Modifier)
                    // Alone, the content sits evenly between the edges.
                    .layout { m, c ->
                        val pad = (12.dp * alone()).roundToPx()
                        val placed = m.measure(c.copy(minWidth = c.maxWidth - pad, maxWidth = c.maxWidth - pad))
                        layout(c.maxWidth, placed.height) { placed.place(if (fromLeft) 0 else pad, 0) }
                    },
                contentAlignment = Alignment.Center,
            ) { if (fromLeft) widgets() else todo() }
        }
    }
}

/** A column of the screen that moves sideways. [x] is read only when placing, on a layer, so nothing inside redraws. */
private fun Modifier.slide(width: () -> Dp, x: () -> Dp) = layout { m, c ->
    val w = width().roundToPx()
    val placed = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, placed.height) { placed.placeWithLayer(x().roundToPx(), 0) }
}
