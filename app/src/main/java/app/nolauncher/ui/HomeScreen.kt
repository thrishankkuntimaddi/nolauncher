package app.nolauncher.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nolauncher.data.AppEntry
import kotlin.math.abs
import kotlin.math.sign

/**
 * Just your essentials, centred.
 *  swipe up → all apps · swipe down → who's waiting
 *  swipe right/left → side panels (they follow your finger)
 *  double-tap empty space → lock · long-press → settings
 */
@Composable
fun HomeScreen(
    apps: List<AppEntry>,
    onOpen: (AppEntry) -> Unit,
    onMenu: (AppEntry) -> Unit,
    onSettings: () -> Unit,
    panelNow: () -> Float,
    onPanelClose: () -> Unit,
    onLock: () -> Unit,
    fall: () -> Float,
) {
    val lock by rememberUpdatedState(onLock)
    val settings by rememberUpdatedState(onSettings)
    val closePanel by rememberUpdatedState(onPanelClose)
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val panelPx = with(LocalDensity.current) { panelWidth(screenW).toPx() }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { lock() }, onTap = { closePanel() }, onLongPress = { settings() })
            }
            .systemBarsPadding()
            .padding(bottom = BAR_SPACE),
    ) {
        // As a panel opens, the column glides into the strip beside it and each name becomes its icon.
        // Everything that moves is read while drawing, so a swipe never rebuilds this screen.
        val k = remember(panelNow) { { smooth(abs(panelNow())) } }
        val icons = with(LocalDensity.current) { iconColumns(screenW).toPx() }
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .graphicsLayer {
                    val now = panelNow()
                    // The last stop on either side slides the icons off the screen.
                    translationX = now.coerceIn(-1f, 1f) * panelPx / 2f + icons * sign(now) * (abs(now) - 2f).coerceIn(0f, 1f)
                    // Makes room for the notifications coming down.
                    translationY = fall()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (apps.isEmpty()) {
                Txt(
                    "Swipe up for your apps.\nLong-press one to keep it here.",
                    color = Palette.Muted, size = 15.sp, align = TextAlign.Center,
                    modifier = Modifier.graphicsLayer { alpha = 1f - k() },
                )
            }
            apps.forEach { app ->
                AppRow(app, k, onOpen, onMenu)
            }
        }
    }
}

/** One app: its name at [k] = 0, its small icon at 1. */
@Composable
internal fun AppRow(app: AppEntry, k: () -> Float, onOpen: (AppEntry) -> Unit, onMenu: (AppEntry) -> Unit) {
    val named by remember(k) { derivedStateOf { k() < 0.98f } }
    val icon by remember(k) { derivedStateOf { k() > 0.02f } }
    val tappable by remember(k) { derivedStateOf { k() > 0.6f } }
    Box(Modifier.height(HOME_ROW), contentAlignment = Alignment.Center) {
        if (named) {
            AppLabel(
                app.label, 30.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = (1f - k() * 1.6f).coerceIn(0f, 1f)
                    val sc = 1f - 0.35f * k()
                    scaleX = sc; scaleY = sc
                },
                onLongClick = { onMenu(app) },
            ) { onOpen(app) }
        }
        if (icon) {
            AppIcon(
                app, 26.dp,
                modifier = Modifier
                    .graphicsLayer {
                        val sc = 0.6f + 0.4f * k()
                        scaleX = sc; scaleY = sc
                        alpha = ((k() - 0.3f) / 0.7f).coerceIn(0f, 1f)
                    }
                    .then(if (tappable) Modifier.quietClick(onLongClick = { onMenu(app) }) { onOpen(app) } else Modifier),
            )
        }
    }
}

internal fun smooth(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }
