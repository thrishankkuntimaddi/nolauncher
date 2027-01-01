package app.nolauncher.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nolauncher.data.NotifApp
import kotlinx.coroutines.delay

/** The part of the screen the notifications take at their first stop. */
const val HALF_SHEET = 0.5f

/**
 * Who's waiting, pulled down over home. progress: 0 = closed, 1 = the top half, 2 = the whole screen.
 * It unrolls from the top instead of sliding, so what's under your finger stays put while you drag.
 */
@Composable
fun NotificationsSheet(
    progressNow: () -> Float,
    hasAccess: Boolean,
    items: List<Pair<String, NotifApp>>,
    onOpen: (NotifApp) -> Unit,
    onClear: (NotifApp) -> Unit,
    onClearAll: () -> Unit,
    onGrantAccess: () -> Unit,
    onAppInfo: () -> Unit,
    onDrag: (dy: Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val progress = progressNow()
    if (progress <= 0f) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = System.currentTimeMillis() } }

    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    // Once the list has nowhere left to scroll, the same drag moves the sheet.
    val listMovesSheet = remember {
        object : NestedScrollConnection {
            var moving = false
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!moving || source != NestedScrollSource.UserInput) return Offset.Zero
                drag(available.y)
                return Offset(0f, available.y)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y == 0f) return Offset.Zero
                moving = true
                drag(available.y)
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!moving) return Velocity.Zero
                moving = false
                end()
                return available
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val half = maxHeight * HALF_SHEET
        val full = (progress - 1f).coerceIn(0f, 1f)
        val shown = if (progress < 1f) half * progress else half + (maxHeight - half) * full
        Box(
            Modifier
                .fillMaxWidth()
                .height(shown)
                .clipToBounds()
                .background(Palette.Bg)
                // Taps here are not for home behind it.
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                Modifier.fillMaxWidth().align(Alignment.TopCenter)
                    .then(if (progress < 1f) Modifier.unrolled(half) else Modifier.height(shown))
                    .statusBarsPadding().then(if (full == 1f) Modifier.navigationBarsPadding() else Modifier).padding(bottom = 24.dp),
            ) {
                when {
                    !hasAccess -> Column(
                        Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Txt(
                            "See which apps are waiting: just their names, nothing else.",
                            size = 18.sp, weight = FontWeight.SemiBold, align = TextAlign.Center,
                        )
                        Spacer(Modifier.height(18.dp))
                        PrimaryButton("Allow access", Modifier.fillMaxWidth(), onGrantAccess)
                        Spacer(Modifier.height(14.dp))
                        Txt(
                            "Switch greyed out? Open App info, tap ⋮ and choose “Allow restricted settings”.",
                            color = Palette.Muted, size = 13.sp, align = TextAlign.Center,
                        )
                        Txt(
                            "App info", color = Palette.Muted, size = 15.sp, weight = FontWeight.SemiBold,
                            modifier = Modifier.quietClick(onClick = onAppInfo).padding(10.dp),
                        )
                    }

                    items.isEmpty() -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt("All quiet.", size = 26.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Txt("Nothing is waiting for you.", color = Palette.Muted, size = 15.sp)
                    }

                    else -> Column(Modifier.fillMaxSize()) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Txt(if (items.size == 1) "1 app waiting" else "${items.size} apps waiting", color = Palette.Muted, size = 14.sp, weight = FontWeight.SemiBold)
                            Txt(
                                "Clear all", color = Palette.Muted, size = 14.sp, weight = FontWeight.SemiBold,
                                modifier = Modifier.quietClick(onClick = onClearAll).padding(10.dp),
                            )
                        }
                        LazyColumn(Modifier.weight(1f).nestedScroll(listMovesSheet), contentPadding = PaddingValues(bottom = 8.dp)) {
                            items(items, key = { (_, n) -> n.packageName + n.user.hashCode() }) { (label, n) ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .quietClick(onLongClick = { onClear(n) }) { onOpen(n) }
                                        .padding(horizontal = 24.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Txt(label, size = 21.sp, weight = FontWeight.SemiBold, maxLines = 1)
                                        Txt(
                                            if (now - n.latest < DateUtils.MINUTE_IN_MILLIS) "Just now"
                                            else DateUtils.getRelativeTimeSpanString(n.latest, now, DateUtils.MINUTE_IN_MILLIS).toString(),
                                            color = Palette.Muted, size = 13.sp, maxLines = 1,
                                        )
                                    }
                                    Txt("${n.count}", size = 21.sp, weight = FontWeight.Light, modifier = Modifier.padding(start = 12.dp))
                                }
                            }
                            item { Txt("Hold one to clear it.", color = Palette.Faint, size = 12.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
                        }
                    }
                }
            }
        }
    }
}

/** Keeps the content at its full height, pinned to the top, while only part of it shows. */
private fun Modifier.unrolled(height: Dp) = this.then(
    Modifier.layout { m, c ->
        val h = height.roundToPx()
        val placed = m.measure(c.copy(minHeight = h, maxHeight = h))
        layout(placed.width, c.maxHeight.coerceAtMost(h)) { placed.place(0, 0) }
    }
)
