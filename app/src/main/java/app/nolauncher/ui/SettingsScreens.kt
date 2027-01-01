package app.nolauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import app.nolauncher.data.AppEntry
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import app.nolauncher.data.AppGroup
import app.nolauncher.data.Widget

@Composable
internal fun Header(title: String, subtitle: String? = null, step: String? = null) {
    Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 32.dp, bottom = 20.dp)) {
        if (step != null) {
            Txt(step, color = Palette.Faint, size = 13.sp)
            Spacer(Modifier.height(6.dp))
        }
        Txt(title, size = 34.sp, weight = FontWeight.Bold)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Txt(subtitle, color = Palette.Muted, size = 15.sp)
        }
    }
}

@Composable
private fun SettingRow(title: String, detail: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().quietClick(onClick = onClick).padding(horizontal = 28.dp, vertical = 14.dp),
    ) {
        Txt(title, size = 22.sp, weight = FontWeight.SemiBold)
        if (!detail.isNullOrEmpty()) Txt(detail, color = Palette.Muted, size = 14.sp)
    }
}

data class SettingItem(val title: String, val detail: String?, val onClick: () -> Unit)

@Composable
fun SettingsScreen(items: List<SettingItem>) {
    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
        Header("Settings", "Everything about NoLauncher lives here.")
        items.forEach { SettingRow(it.title, it.detail, it.onClick) }
        Spacer(Modifier.height(28.dp))
        Txt(
            "Swipe right on home — your panel, then widgets\nSwipe left — your panel, then your to-do list\n" +
                "Swipe once more, firmly — fill the screen and edit\nSwipe up — all apps (swipe sideways there for groups)\n" +
                "Swipe down — who's waiting\nDouble-tap home — lock the phone\nLong-press an app — options & time limit\n" +
                "Long-press the dock — edit dock · long-press home — settings",
            color = Palette.Faint,
            size = 14.sp,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** A permission/status row: title, what it does, and whether it's on. */
data class PermissionItem(val title: String, val what: String, val on: Boolean, val onClick: () -> Unit)

@Composable
fun PermissionsScreen(
    items: List<PermissionItem>,
    step: String?,
    cta: String,
    onAppInfo: () -> Unit,
    onDone: () -> Unit,
) {
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp)) {
            Header("Permissions", "Each one is optional. Tap to turn on.", step)
            items.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().quietClick(onClick = p.onClick).padding(horizontal = 28.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Txt(p.title, size = 22.sp, weight = FontWeight.SemiBold)
                        Txt(p.what, color = Palette.Muted, size = 14.sp)
                    }
                    Txt(
                        if (p.on) "On" else "Off", size = 15.sp, weight = FontWeight.SemiBold,
                        color = if (p.on) Palette.Ink else Palette.Faint,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
            Txt(
                "A switch greyed out? Android blocks some settings for apps installed from an APK. " +
                    "Open App info → ⋮ → Allow restricted settings, then try again.",
                color = Palette.Faint, size = 13.sp,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
            )
            Txt(
                "App info", color = Palette.Muted, size = 16.sp, weight = FontWeight.SemiBold,
                modifier = Modifier.quietClick(onClick = onAppInfo).padding(horizontal = 28.dp, vertical = 8.dp),
            )
        }
        PrimaryButton(
            cta,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            onDone,
        )
    }
}

/** Which widgets show when you swipe right twice. */
@Composable
fun WidgetsScreen(on: Set<Widget>, step: String?, cta: String, onToggle: (Widget) -> Unit, onDone: () -> Unit) {
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp)) {
            Header("Widgets", "Swipe right twice on home to see them.", step)
            Widget.entries.forEach { w ->
                Row(
                    Modifier.fillMaxWidth().quietClick { onToggle(w) }.padding(horizontal = 28.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Txt(w.title, size = 22.sp, weight = FontWeight.SemiBold)
                        Txt(w.what, color = Palette.Muted, size = 14.sp)
                    }
                    Txt(
                        if (w in on) "On" else "Off", size = 15.sp, weight = FontWeight.SemiBold,
                        color = if (w in on) Palette.Ink else Palette.Faint,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        PrimaryButton(
            cta,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            onDone,
        )
    }
}

@Composable
fun GroupsScreen(
    groups: List<AppGroup>,
    onOpen: (AppGroup) -> Unit,
    onMoveUp: (AppGroup) -> Unit,
    onNew: () -> Unit,
    onResort: () -> Unit,
) {
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
            item { Header("Groups", "Swipe left or right in All apps to visit them. Hold a group to move it earlier.") }
            items(groups, key = { it.id }) { g ->
                Column(
                    Modifier.fillMaxWidth().quietClick(onLongClick = { onMoveUp(g) }) { onOpen(g) }
                        .padding(horizontal = 28.dp, vertical = 12.dp),
                ) {
                    Txt(g.name, size = 22.sp, weight = FontWeight.SemiBold)
                    Txt("${g.keys.size} apps", color = Palette.Muted, size = 14.sp)
                }
            }
            item {
                Txt(
                    "Sort all apps again automatically", color = Palette.Muted, size = 16.sp,
                    modifier = Modifier.quietClick(onClick = onResort).padding(horizontal = 28.dp, vertical = 24.dp),
                )
            }
        }
        PrimaryButton(
            "New group",
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            onNew,
        )
    }
}

@Composable
fun GroupEditScreen(
    group: AppGroup,
    apps: List<AppEntry>,
    onRename: (String) -> Unit,
    onToggle: (AppEntry) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    var name by remember(group.id) { mutableStateOf(group.name) }
    // Members first, then everything else, so the group reads at a glance.
    val ordered = remember(apps, group.keys) {
        val inGroup = group.keys.toSet()
        apps.sortedBy { if (it.key in inGroup) 0 else 1 }
    }
    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 120.dp)) {
            item {
                Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 32.dp, bottom = 20.dp)) {
                    BasicTextField(
                        value = name,
                        onValueChange = { name = it; if (it.isNotBlank()) onRename(it.trim()) },
                        singleLine = true,
                        textStyle = TextStyle(color = Palette.Ink, fontSize = 34.sp, fontWeight = FontWeight.Bold),
                        cursorBrush = SolidColor(Palette.Ink),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    Txt("Tap the name to rename. ${group.keys.size} apps.", color = Palette.Muted, size = 15.sp)
                }
            }
            items(ordered, key = { it.key }) { app ->
                Check(app.label, app.key in group.keys, null) { onToggle(app) }
            }
            item {
                Txt(
                    "Delete group", color = Palette.Muted, size = 16.sp,
                    modifier = Modifier.quietClick(onClick = onDelete).padding(horizontal = 28.dp, vertical = 24.dp),
                )
            }
        }
        PrimaryButton(
            "Done",
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            onDone,
        )
    }
}

@Composable
fun LimitsScreen(
    apps: List<AppEntry>,
    limits: Map<String, Int>,
    pending: Map<String, Int>,
    usage: Map<String, Long>,
    enforced: Boolean,
    onEnable: () -> Unit,
    onPick: (AppEntry) -> Unit,
    step: String? = null,
    cta: String? = null,
    onCta: () -> Unit = {},
) {
  Box(Modifier.fillMaxSize()) {
    val limited = apps.filter { it.packageName in limits }
    val rest = apps.filter { it.packageName !in limits }
    LazyColumn(Modifier.fillMaxSize().systemBarsPadding(), contentPadding = PaddingValues(bottom = if (cta != null) 120.dp else 40.dp)) {
        item {
            Header(
                "Time limits",
                "Daily minutes per app. A warning near the end, then the app closes and you come home. " +
                    "Suggestions are already set for social apps — tap any app to change.",
                step,
            )
        }
        if (!enforced) {
            item {
                Column(
                    Modifier.fillMaxWidth().quietClick(onClick = onEnable).padding(horizontal = 28.dp, vertical = 12.dp),
                ) {
                    Txt("Turn on enforcement", size = 22.sp, weight = FontWeight.SemiBold)
                    Txt(
                        "Accessibility → NoLauncher time limits → On. It only sees which app is open. " +
                            "Greyed out? App info → ⋮ → Allow restricted settings.",
                        color = Palette.Muted, size = 14.sp,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
        items(limited, key = { "l" + it.key }) { app ->
            val used = ((usage[app.packageName] ?: 0L) / 60_000).toInt()
            val p = pending[app.packageName]
            val detail = "$used / ${limits[app.packageName]} min today" +
                (p?.let { if (it <= 0) " · no limit from tomorrow" else " · $it min from tomorrow" } ?: "")
            Column(Modifier.fillMaxWidth().quietClick { onPick(app) }.padding(horizontal = 28.dp, vertical = 10.dp)) {
                Txt(app.label, size = 22.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Txt(detail, color = Palette.Muted, size = 14.sp)
            }
        }
        if (rest.isNotEmpty()) {
            item {
                Txt(
                    "No limit", color = Palette.Faint, size = 14.sp,
                    modifier = Modifier.padding(start = 28.dp, top = 24.dp, bottom = 6.dp),
                )
            }
        }
        items(rest, key = { "r" + it.key }) { app ->
            Txt(
                app.label, size = 20.sp, color = Palette.Muted, maxLines = 1,
                modifier = Modifier.fillMaxWidth().quietClick { onPick(app) }.padding(horizontal = 28.dp, vertical = 9.dp),
            )
        }
    }
    if (cta != null) {
        PrimaryButton(
            cta,
            Modifier.align(Alignment.BottomCenter).systemBarsPadding().fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            onCta,
        )
    }
  }
}

@Composable
private fun Check(
    label: String,
    on: Boolean,
    number: Int?,
    icon: AppEntry? = null,
    handle: Modifier? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().quietClick(onClick = onClick).padding(start = 28.dp, end = 28.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (icon != null) {
            AppIcon(icon, 24.dp, alpha = if (on) 1f else 0.5f)
            Spacer(Modifier.width(14.dp))
        }
        Txt(
            label, size = 22.sp, weight = FontWeight.SemiBold, maxLines = 1,
            color = if (on) Palette.Ink else Palette.Muted,
            modifier = Modifier.weight(1f),
        )
        if (handle != null) {
            // Drag here to move the app up or down.
            Box(handle.size(40.dp), contentAlignment = Alignment.Center) { DragGlyph() }
            Spacer(Modifier.width(6.dp))
        }
        Box(
            Modifier.size(26.dp).clip(CircleShape)
                .then(if (on) Modifier.background(Palette.Ink) else Modifier.border(1.5.dp, Palette.Faint, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            if (on && number != null) Txt("$number", color = Palette.Bg, size = 13.sp, weight = FontWeight.Bold)
        }
    }
}

/** Three short lines: "drag me". */
@Composable
private fun DragGlyph() {
    androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
        val st = 1.8.dp.toPx()
        listOf(0.3f, 0.5f, 0.7f).forEach { y ->
            drawLine(Palette.Muted, androidx.compose.ui.geometry.Offset(size.width * 0.1f, size.height * y),
                androidx.compose.ui.geometry.Offset(size.width * 0.9f, size.height * y), st, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

/**
 * Choose an ordered set of apps (home, dock, panels). Numbers show the order things will appear in.
 * Chosen apps can be dragged by their handle (or long-pressed) to rearrange them.
 */
@Composable
fun AppChecklist(
    title: String,
    subtitle: String,
    apps: List<AppEntry>,
    selected: List<String>,
    max: Int,
    showIcons: Boolean,
    step: String?,
    cta: String,
    onToggle: (AppEntry) -> Unit,
    onReorder: (List<String>) -> Unit,
    onDone: () -> Unit,
    /** Whether the list fills itself; null if it can't. */
    auto: Boolean? = null,
    onAuto: () -> Unit = {},
    /** Null once usage access is on. */
    onAllowUsage: (() -> Unit)? = null,
) {
    val byKey = remember(apps) { apps.associateBy { it.key } }
    // The drag handlers outlive recompositions: always read the latest list and callback.
    val latestSelected by androidx.compose.runtime.rememberUpdatedState(selected)
    val latestReorder by androidx.compose.runtime.rememberUpdatedState(onReorder)
    // While dragging, the order lives here; otherwise it follows what's saved.
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val order = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    if (dragKey == null && order.toList() != selected) { order.clear(); order.addAll(selected) }
    val chosen = order.mapNotNull { byKey[it] }
    val rest = remember(apps, selected) { apps.filter { it.key !in selected } }
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    fun start(key: String) {
        dragKey = key; dragOffset = 0f
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
    }
    fun move(dy: Float) {
        val key = dragKey ?: return
        dragOffset += dy
        val i = order.indexOf(key)
        val info = state.layoutInfo.visibleItemsInfo
        val me = info.firstOrNull { it.key == key } ?: return
        // Past half of the neighbour → swap places with it.
        if (dragOffset > 0 && i < order.size - 1) {
            val next = info.firstOrNull { it.key == order[i + 1] }
            if (next != null && dragOffset > next.size / 2f) {
                order.add(i + 1, order.removeAt(i)); dragOffset -= next.size
            }
        } else if (dragOffset < 0 && i > 0) {
            val prev = info.firstOrNull { it.key == order[i - 1] }
            if (prev != null && -dragOffset > prev.size / 2f) {
                order.add(i - 1, order.removeAt(i)); dragOffset += prev.size
            }
        }
        if (me.index == 0) dragOffset = dragOffset.coerceAtLeast(0f)
    }
    fun end() {
        if (dragKey != null) {
            val next = order.toList()
            dragKey = null; dragOffset = 0f
            if (next != latestSelected) latestReorder(next)
        }
    }

    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        LazyColumn(state = state, contentPadding = PaddingValues(bottom = 120.dp)) {
            item(key = "header") {
                Header(title, "$subtitle  ${selected.size}/$max" + if (selected.size > 1) "\nDrag ≡ to rearrange." else "", step)
            }
            if (auto != null) item(key = "auto") {
                Row(
                    Modifier.fillMaxWidth().quietClick(onClick = onAuto).padding(start = 28.dp, end = 28.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Txt("Most used apps", size = 20.sp, weight = FontWeight.SemiBold)
                        Txt("Fills itself once a day. Apps with a time limit stay out. Pick apps yourself and it turns off.", color = Palette.Muted, size = 14.sp)
                    }
                    Txt(
                        if (auto) "On" else "Off", size = 15.sp, weight = FontWeight.SemiBold,
                        color = if (auto) Palette.Ink else Palette.Faint, modifier = Modifier.padding(start = 12.dp),
                    )
                }
                if (auto && onAllowUsage != null) Txt(
                    "Allow app usage", size = 16.sp, weight = FontWeight.SemiBold,
                    modifier = Modifier.quietClick(onClick = onAllowUsage).padding(start = 28.dp, end = 28.dp, bottom = 16.dp),
                )
            }
            items(chosen, key = { it.key }) { app ->
                val dragging = app.key == dragKey
                val dragMod = Modifier.pointerInput(app.key) {
                    detectDragGestures(
                        onDragStart = { start(app.key) },
                        onDragEnd = { end() }, onDragCancel = { end() },
                    ) { change, d -> change.consume(); move(d.y) }
                }
                Check(
                    app.label, true, order.indexOf(app.key) + 1, if (showIcons) app else null,
                    handle = dragMod,
                    modifier = Modifier
                        .then(if (dragging) Modifier.zIndex(1f) else Modifier.animateItem())
                        .graphicsLayer {
                            if (dragging) { translationY = dragOffset; scaleX = 1.03f; scaleY = 1.03f }
                        }
                        .background(if (dragging) Palette.Surface else androidx.compose.ui.graphics.Color.Transparent)
                        .pointerInput(app.key) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { start(app.key) },
                                onDragEnd = { end() }, onDragCancel = { end() },
                            ) { change, d -> change.consume(); move(d.y) }
                        },
                ) { onToggle(app) }
            }
            items(rest, key = { it.key }) { app ->
                Check(app.label, false, null, if (showIcons) app else null, modifier = Modifier.animateItem()) { onToggle(app) }
            }
        }
        PrimaryButton(
            cta,
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp),
            onDone,
        )
    }
}

@Composable
fun HiddenAppsScreen(apps: List<AppEntry>, onUnhide: (AppEntry) -> Unit) {
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        Header("Hidden apps", if (apps.isEmpty()) "Nothing hidden." else "Tap a name to bring it back.")
        LazyColumn {
            items(apps, key = { it.key }) { app ->
                Txt(
                    app.label, size = 22.sp, weight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.fillMaxWidth().quietClick { onUnhide(app) }
                        .padding(horizontal = 28.dp, vertical = 12.dp),
                )
            }
        }
    }
}
