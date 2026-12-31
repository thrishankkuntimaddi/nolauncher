package app.nolauncher.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nolauncher.data.Task
import app.nolauncher.data.Todos

/**
 * The to-do list, one more swipe left past the side panel: checkbox lines in the middle, and a + with
 * an empty line to write the next one (Enter does the same). An emptied line goes away.
 */
@Composable
fun TodoPanel(todos: Todos) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val tasks = todos.tasks
    // The line being written.
    var focused by remember { mutableStateOf<Long?>(null) }
    DisposableEffect(Unit) { onDispose { todos.dropBlank(); todos.forgetCleared() } }
    // Centred with the icons beside it; the keyboard, once up, uses that space instead.
    val ime = with(density) { WindowInsets.ime.getBottom(this).toDp() }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } }
            .systemBarsPadding()
            .imePadding()
            .padding(bottom = (BAR_SPACE - ime).coerceAtLeast(0.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
            @Composable
            fun Lines(list: List<Task>) = list.forEachIndexed { i, task ->
                key(task.id) {
                    TaskLine(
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
                        onNext = {
                            if (todos.isBlank(task.id)) focusManager.clearFocus()
                            else todos.add(after = task.id)?.let { focused = it }
                        },
                        onEraseLine = {
                            val previous = list.getOrNull(i - 1)?.id
                            if (previous != null) focused = previous
                            todos.remove(task.id)
                        },
                    )
                }
            }
            Lines(tasks.filterNot { it.done })
            if (tasks.size < Todos.MAX_TASKS) {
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

@Composable
private fun TaskLine(
    task: Task,
    focused: Boolean,
    onFocus: (Boolean) -> Unit,
    onToggle: () -> Unit,
    onText: (String) -> Unit,
    onNext: () -> Unit,
    onEraseLine: () -> Unit,
) {
    val requester = remember { FocusRequester() }
    var hadFocus by remember { mutableStateOf(false) }
    LaunchedEffect(focused) { if (focused && !hadFocus) requester.requestFocus() }

    Row(Modifier.fillMaxWidth().padding(end = 24.dp)) {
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
            textStyle = TextStyle(
                color = if (task.done) Palette.Faint else Palette.Ink,
                fontSize = 20.sp,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
            ),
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
                    Box(Modifier.fillMaxWidth().padding(top = 11.dp, bottom = 8.dp)) { inner() }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(if (focused) Palette.Muted else Palette.Surface))
                }
            },
        )
    }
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
