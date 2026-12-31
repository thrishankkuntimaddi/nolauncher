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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import app.nolauncher.data.AppEntry
import kotlin.math.abs

/** Width of the strip where home's apps sit as small icons while a panel is open. */
val ICON_STRIP = 76.dp

/** The second icon column, when the to-do list is open. */
private val SECOND_STRIP = 56.dp

/** One row on home and in the panels — shared so names line up with icons. */
val HOME_ROW = 48.dp

/** The panel takes everything except the icon strip (capped on tablets/foldables). */
fun panelWidth(screen: Dp): Dp = min(screen - ICON_STRIP, 520.dp)

/** What the two icon columns take beside the to-do list. */
internal fun iconColumns(screen: Dp): Dp = screen - panelWidth(screen) + SECOND_STRIP

/**
 * progress: 0 = closed, +1 = left panel open (came from a swipe right), +2 = it alone, full width. Swiping left goes
 * -1 = right panel, -2 = to-do list, with the right panel's names turned into a second column of icons,
 * -3 = to-do list alone, icons pushed off. Home slides aside and stays visible in the remaining strip.
 * The left panel holds the widgets, the right one app names. Pure black, no tint.
 */
@Composable
fun SidePanels(
    progress: Float,
    left: @Composable () -> Unit,
    right: List<AppEntry>,
    todo: @Composable () -> Unit,
    onOpen: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
    onEdit: (leftSide: Boolean) -> Unit,
    homeCount: Int,
) {
    if (progress == 0f) return

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = panelWidth(maxWidth)
        val fromLeft = progress > 0
        val p = abs(progress).coerceAtMost(1f)
        // How far the to-do list is in, and then how far it has pushed the icons away.
        val q = (-progress - 1f).coerceIn(0f, 1f)
        val alone = (-progress - 2f).coerceIn(0f, 1f)
        val k = smooth(q)
        val icons = iconColumns(maxWidth)
        // The widgets widen over the icon strip the same way.
        val wide = (progress - 1f).coerceIn(0f, 1f)

        val x = if (fromLeft) -w * (1f - p) else maxWidth - w * p - icons * alone
        Box(
            Modifier
                .offset(x = x)
                .width(w + (maxWidth - w) * wide)
                .fillMaxHeight()
                .background(Color.Black)
                .pointerInput(fromLeft) { detectTapGestures(onLongPress = { onEdit(fromLeft) }) }
                // Same frame as home, so both columns share one centre line.
                .then(if (fromLeft) Modifier else Modifier.systemBarsPadding().padding(bottom = BAR_SPACE)),
        ) {
            if (fromLeft) {
                Box(Modifier.padding(end = 12.dp * wide)) { left() }
                return@Box
            }
            // Rows share home's grid: same height, and when the two lists differ by an odd
            // number of apps, nudge by half a row so every name sits level with an icon.
            val nudge = if ((homeCount - right.size) % 2 != 0 && homeCount > 0) HOME_ROW / 2 else 0.dp
            Column(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(y = nudge)
                    // Narrows to its own strip, so home's icons beside it stay tappable.
                    .width(w - (w - SECOND_STRIP) * q)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Top,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (right.isEmpty()) {
                    Txt(
                        "Nothing here yet.\nHold to choose apps.",
                        color = Palette.Muted, size = 15.sp,
                        align = TextAlign.Center,
                        modifier = Modifier.graphicsLayer { alpha = 1f - k },
                    )
                }
                right.forEach { app -> AppRow(app, k, onOpen, onMenu) }
            }
        }
        if (q > 0f) {
            val edge = icons * (1f - alone)
            Box(
                Modifier
                    .offset(x = edge + (maxWidth - icons) * (1f - q))
                    .width(maxWidth - edge)
                    .fillMaxHeight()
                    .background(Color.Black)
                    // Alone, the lines sit evenly between the edges.
                    .padding(start = 12.dp * alone),
                contentAlignment = Alignment.Center,
            ) { todo() }
        }
    }
}
