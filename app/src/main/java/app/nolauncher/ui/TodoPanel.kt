package app.nolauncher.ui

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nolauncher.data.DayActivity
import app.nolauncher.data.Task
import app.nolauncher.data.Todos
import app.nolauncher.data.Widgets
import java.util.Date

/**
 * Daily activities, then the to-do list, one more swipe left past the side panel. Two groups with empty
 * space between them, and only the tasks scroll. Beside the icons it's only for ticking.
 * Alone on the screen ([editing]) you write in it: + or Enter starts the next line, × or emptying a
 * line removes it, ≡ moves it.
 */
@Composable
fun TodoPanel(todos: Todos, widgets: Widgets, editing: Boolean, onRemind: (Task) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val tasks = todos.tasks
    val activities by widgets.activities.collectAsState()
    // The line being written.
    var focused by remember { mutableStateOf<Long?>(null) }
    val reorder = rememberReorder({ todos.tasks.filterNot { it.done }.map { it.id } }) { id, by -> todos.move(id as Long, by) }
    DisposableEffect(editing) { onDispose { todos.dropBlank(); todos.forgetCleared() } }
    // Centred with the icons beside it; the keyboard, once up, uses that space instead.
    val ime = with(density) { WindowInsets.ime.getBottom(this).toDp() }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }
            .systemBarsPadding()
            .imePadding()
            .padding(bottom = (BAR_SPACE - ime).coerceAtLeast(0.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // The activities stay put. Only a list too long for half the screen scrolls by itself.
        val topMax = maxHeight / 2
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().heightIn(max = topMax).verticalScroll(rememberScrollState()).padding(top = 16.dp)) {
                Activities(widgets, activities, editing)
            }
            // Space alone keeps the two apart; less of it while the keyboard needs the room.
            if (editing || (activities.isNotEmpty() && tasks.isNotEmpty())) Spacer(Modifier.height(if (ime > 0.dp) 28.dp else 64.dp))
            Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
                @Composable
                fun Lines(list: List<Task>) = list.forEachIndexed { i, task ->
                    key(task.id) {
                        if (!editing) TickLine(task.text, task.done, task.remindAt) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); todos.toggle(task.id) }
                        else TaskLine(
                            reorder = reorder,
                            task = task,
                            focused = focused == task.id,
                            onFocus = { on ->
                                if (on) focused = task.id else {
                                    if (focused == task.id) focused = null
                                    if (todos.isBlank(task.id)) todos.remove(task.id)
                                }
                            },
                            onToggle = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); todos.toggle(task.id) },
                            onText = { text ->
                                // Enter splits the line, and pasted lines become a task each.
                                val lines = text.split('\n')
                                todos.setText(task.id, lines.first())
                                if (lines.size > 1) todos.add(lines.drop(1), after = task.id)?.let { focused = it }
                            },
                            onRemind = { onRemind(task) },
                            onNext = {
                                if (todos.isBlank(task.id)) focusManager.clearFocus()
                                else todos.add(after = task.id)?.let { focused = it }
                            },
                            onRemove = { todos.remove(task.id) },
                            onEraseLine = {
                                val previous = list.getOrNull(i - 1)?.id
                                if (previous != null) focused = previous
                                todos.remove(task.id)
                            },
                        )
                    }
                }
                Lines(tasks.filterNot { it.done })
                if (!editing && tasks.isEmpty() && activities.isEmpty()) {
                    Txt("Swipe again to write.", color = Palette.Faint, size = 15.sp, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                if (editing && tasks.size < Todos.MAX_TASKS) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .quietClick {
                                // An empty line is already waiting: write there first.
                                if (tasks.any { it.id == focused && it.text.isBlank() }) keyboard?.show()
                                else focused = todos.add()
                            }
                            .semantics { contentDescription = "Add a task" }
                            .padding(start = 12.dp, end = 24.dp)
                            .height(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlusMark()
                        Box(Modifier.padding(start = 12.dp).weight(1f).height(1.dp).background(Palette.Faint))
                    }
                }
                // Finished ones wait below the line you write on.
                Lines(tasks.filter { it.done })
                val action: Pair<String, () -> Unit>? = when {
                    !editing -> null
                    tasks.any { it.done } -> "Clear done" to todos::clearDone
                    todos.cleared != null -> "Undo" to todos::undoClear
                    else -> null
                }
                if (action != null) Txt(
                    action.first, color = Palette.Muted, size = 16.sp, weight = FontWeight.SemiBold,
                    modifier = Modifier.quietClick(onClick = action.second).padding(horizontal = 12.dp, vertical = 14.dp),
                )
            }
        }
    }
}

/** What you do every day. At midnight they all go back to not done; the list itself stays. */
@Composable
private fun Activities(widgets: Widgets, list: List<DayActivity>, editing: Boolean) {
    val haptic = LocalHapticFeedback.current
    val reorder = rememberReorder({ widgets.activities.value.map { it.name } }) { name, by -> widgets.moveActivity(name as String, by) }
    list.forEach { a ->
        key(a.name) {
            val toggle = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); widgets.toggleActivity(a.name) }
            if (!editing) TickLine(a.name, a.done, onToggle = toggle)
            else ActivityLine(reorder, a, toggle, { widgets.renameActivity(a.name, it) }) { widgets.removeActivity(a.name) }
        }
    }
    if (editing && list.size < Widgets.MAX_ACTIVITIES) AddActivity(widgets::addActivity)
}

@Composable
private fun ActivityLine(reorder: Reorder, a: DayActivity, onToggle: () -> Unit, onRename: (String) -> Boolean, onRemove: () -> Unit) {
    val focusManager = LocalFocusManager.current
    var name by remember { mutableStateOf(a.name) }
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().reorderRow(reorder, a.name)) {
        Box(
            Modifier
                .size(48.dp)
                .toggleable(a.done, interactionSource = null, indication = null, role = Role.Checkbox) { onToggle() }
                .semantics { contentDescription = a.name },
            contentAlignment = Alignment.Center,
        ) { CheckMark(a.done) }
        BasicTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            textStyle = lineStyle(a.done),
            cursorBrush = SolidColor(Palette.Ink),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier.weight(1f).onFocusChanged {
                // Saved when you leave it; an empty or repeated name goes back to what it was.
                if (focused && !it.isFocused && !onRename(name)) name = a.name
                focused = it.isFocused
            },
            decorationBox = { inner ->
                Column {
                    Box(Modifier.fillMaxWidth().padding(top = 11.dp, bottom = 8.dp)) { inner() }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(if (focused) Palette.Muted else Palette.Surface))
                }
            },
        )
        if (focused) RemoveButton(a.name, onRemove) else DragHandle(reorder, a.name)
    }
}

/** The same + and line as for tasks. Enter saves it and waits for the next one. */
@Composable
private fun AddActivity(onAdd: (String) -> Boolean) {
    val requester = remember { FocusRequester() }
    var text by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().quietClick { requester.requestFocus() }
            .semantics { contentDescription = "Add a daily activity" }
            .padding(start = 12.dp, end = 24.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlusMark()
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            textStyle = lineStyle(false),
            cursorBrush = SolidColor(Palette.Ink),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { if (onAdd(text)) text = "" }),
            modifier = Modifier.padding(start = 12.dp).weight(1f).focusRequester(requester).onFocusChanged {
                if (focused && !it.isFocused) { onAdd(text); text = "" }
                focused = it.isFocused
            },
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterStart) {
                    Box(
                        Modifier.align(if (focused) Alignment.BottomStart else Alignment.CenterStart)
                            .fillMaxWidth().height(1.dp).background(if (focused) Palette.Muted else Palette.Faint),
                    )
                    inner()
                }
            },
        )
    }
}

private fun lineStyle(done: Boolean) = TextStyle(
    color = if (done) Palette.Faint else Palette.Ink,
    fontSize = 20.sp,
    textDecoration = if (done) TextDecoration.LineThrough else null,
)

/** One line beside the icons: just its text. Tap it to mark it done, again to undo. */
@Composable
private fun TickLine(text: String, done: Boolean, remindAt: Long? = null, onToggle: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .toggleable(done, interactionSource = null, indication = null, role = Role.Checkbox) { onToggle() }
            .padding(start = 12.dp, end = 20.dp, top = 11.dp, bottom = 11.dp),
    ) {
        Txt(
            text, size = 20.sp, color = if (done) Palette.Faint else Palette.Ink,
            decoration = if (done) TextDecoration.LineThrough else null,
        )
        if (remindAt != null) Txt(reminderText(LocalContext.current, remindAt), color = Palette.Muted, size = 13.sp, maxLines = 1)
    }
}

@Composable
private fun TaskLine(
    reorder: Reorder,
    task: Task,
    focused: Boolean,
    onFocus: (Boolean) -> Unit,
    onToggle: () -> Unit,
    onText: (String) -> Unit,
    onRemind: () -> Unit,
    onNext: () -> Unit,
    onRemove: () -> Unit,
    onEraseLine: () -> Unit,
) {
    val requester = remember { FocusRequester() }
    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(focused) { if (focused && !hadFocus) requester.requestFocus() }

    // The clock shows only on the line you're writing; a time that's set stays under its task.
    val canRemind = focused && !task.done && task.text.isNotBlank()
    Row(Modifier.fillMaxWidth().then(if (task.done) Modifier else Modifier.reorderRow(reorder, task.id))) {
        Box(
            Modifier
                .size(48.dp)
                .toggleable(task.done, interactionSource = null, indication = null, role = Role.Checkbox) { onToggle() }
                .semantics { contentDescription = task.text.ifBlank { "New task" } },
            contentAlignment = Alignment.Center,
        ) {
            CheckMark(task.done)
        }
        BasicTextField(
            value = task.text,
            onValueChange = onText,
            textStyle = lineStyle(task.done),
            cursorBrush = SolidColor(Palette.Ink),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onNext = { onNext() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(requester)
                .onFocusChanged {
                    if (it.isFocused != hadFocus) { hadFocus = it.isFocused; onFocus(it.isFocused) }
                }
                .onPreviewKeyEvent {
                    val erase = it.key == Key.Backspace && it.type == KeyEventType.KeyDown && task.text.isEmpty()
                    if (erase) onEraseLine()
                    erase
                },
            decorationBox = { inner ->
                Column {
                    Box(Modifier.fillMaxWidth().padding(top = 11.dp, bottom = if (task.remindAt == null) 8.dp else 2.dp)) { inner() }
                    if (task.remindAt != null) Txt(
                        reminderText(LocalContext.current, task.remindAt), color = Palette.Muted, size = 13.sp, maxLines = 1,
                        modifier = Modifier.quietClick(onClick = onRemind).padding(bottom = 8.dp, end = 12.dp),
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(if (focused) Palette.Muted else Palette.Surface))
                }
            },
        )
        if (canRemind) Box(
            Modifier.size(48.dp).quietClick(onClick = onRemind).semantics { contentDescription = "Remind me" },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(20.dp)) {
                val c = center
                val line = 1.6.dp.toPx()
                drawCircle(Palette.Muted, size.width / 2 - line / 2, c, style = Stroke(line))
                drawLine(Palette.Muted, c, Offset(c.x, c.y - size.width * 0.28f), line, StrokeCap.Round)
                drawLine(Palette.Muted, c, Offset(c.x + size.width * 0.2f, c.y + size.width * 0.1f), line, StrokeCap.Round)
            }
        }
        if (focused || task.done) RemoveButton(task.text, onRemove) else DragHandle(reorder, task.id)
    }
}

private fun reminderText(context: Context, at: Long): String {
    val time = DateFormat.getTimeFormat(context).format(Date(at))
    val day = when {
        DateUtils.isToday(at) -> "Today"
        DateUtils.isToday(at - DateUtils.DAY_IN_MILLIS) -> "Tomorrow"
        else -> DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL or DateUtils.FORMAT_SHOW_WEEKDAY)
    }
    return "$day, $time"
}

/** The checkbox drawing, shared with the daily activities. */
@Composable
internal fun CheckMark(done: Boolean) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width
        val line = 1.5.dp.toPx()
        val corner = CornerRadius(6.dp.toPx())
        if (done) {
            drawRoundRect(Palette.Faint, cornerRadius = corner)
            val tick = 2.dp.toPx()
            drawLine(Palette.Bg, Offset(w * 0.27f, w * 0.52f), Offset(w * 0.43f, w * 0.68f), tick, StrokeCap.Round)
            drawLine(Palette.Bg, Offset(w * 0.43f, w * 0.68f), Offset(w * 0.74f, w * 0.34f), tick, StrokeCap.Round)
        } else {
            drawRoundRect(
                Palette.Muted, Offset(line / 2, line / 2), Size(w - line, w - line), corner, Stroke(line),
            )
        }
    }
}

@Composable
internal fun PlusMark() {
    Canvas(Modifier.size(24.dp)) {
        val c = size.width / 2
        val r = size.width * 0.34f
        drawLine(Palette.Muted, Offset(c - r, c), Offset(c + r, c), 2.dp.toPx(), StrokeCap.Round)
        drawLine(Palette.Muted, Offset(c, c - r), Offset(c, c + r), 2.dp.toPx(), StrokeCap.Round)
    }
}
