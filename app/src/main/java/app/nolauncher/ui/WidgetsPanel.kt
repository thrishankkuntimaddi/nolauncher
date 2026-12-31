package app.nolauncher.ui

import android.app.DatePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nolauncher.data.CalEvent
import app.nolauncher.data.City
import app.nolauncher.data.Countdown
import app.nolauncher.data.StepGoal
import app.nolauncher.data.WeatherSource
import app.nolauncher.data.Widget
import app.nolauncher.data.Widgets
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.delay

private val CARD = Color(0xFF111113)
private val LINE = Color(0xFF2A2A2D)

private fun dateText(at: Long, skeleton: String): String {
    val locale = Locale.getDefault()
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(at))
}

private fun eventTime(e: CalEvent, now: Long, time: (Long) -> String) = when {
    e.allDay -> "All day"
    e.begin <= now -> "Now"
    else -> time(e.begin)
}

/** The panel you reach by swiping right on home: the time, then one card per widget that's switched on. */
@Composable
fun WidgetsPanel(
    widgets: Widgets,
    onAllow: (Widget) -> Unit,
    onCity: () -> Unit,
    onGoal: () -> Unit,
    onEvent: (CalEvent) -> Unit,
    onEdit: () -> Unit,
) {
    val context = LocalContext.current
    val on by widgets.enabled.collectAsState()
    val granted by widgets.granted.collectAsState()
    val now by widgets.now.collectAsState()
    val time = DateFormat.getTimeFormat(context)

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (Widget.Clock in on) Clock(now) else Spacer(Modifier.height(12.dp))
        if (Widget.Weather in on) Card { WeatherToday(widgets, now, { time.format(Date(it)) }, onCity) }
        if (Widget.Steps in on) Card {
            val steps by widgets.steps.collectAsState()
            val counting = widgets.hasStepSensor && Widget.Steps in granted
            Title("Steps", if (counting) "Change goal" else null, if (counting) onGoal else null)
            when {
                !widgets.hasStepSensor -> Note("This phone has no step sensor.")
                Widget.Steps !in granted -> Action("Count my steps") { onAllow(Widget.Steps) }
                else -> StepsToday(steps, widgets, onGoal)
            }
        }
        if (Widget.Activities in on) {
            val list by widgets.activities.collectAsState()
            Card("Daily activities", if (list.isEmpty()) null else "${list.count { it.done }} of ${list.size}") { Activities(widgets) }
        }
        if (Widget.Calendar in on) Card("Today") {
            val events by widgets.events.collectAsState()
            when {
                Widget.Calendar !in granted -> Action("Show today's events") { onAllow(Widget.Calendar) }
                events.isEmpty() -> Note("Nothing left today.")
                else -> events.forEach { e ->
                    Row(
                        Modifier.fillMaxWidth().quietClick { onEvent(e) }.padding(vertical = 6.dp).height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(3.dp).fillMaxHeight().clip(CircleShape).background(if (e.begin <= now && !e.allDay) Palette.Ink else Palette.Faint))
                        Column(Modifier.padding(start = 12.dp)) {
                            Txt(e.title, size = 17.sp, weight = FontWeight.Medium, maxLines = 2)
                            Txt(eventTime(e, now) { time.format(Date(it)) }, color = Palette.Muted, size = 13.sp)
                        }
                    }
                }
            }
        }
        if (Widget.Days in on) Card("Days left") { DaysLeft(widgets, now) }
        if (Widget.Battery in on) Card("Batteries") {
            val phone by widgets.phone.collectAsState()
            val devices by widgets.devices.collectAsState()
            val all = listOfNotNull(phone?.let { Triple("This phone", it.percent, it.charging) }) +
                devices.map { Triple(it.name, it.percent, false) }
            all.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    row.forEach { (name, percent, charging) -> Battery(name, percent, charging, Modifier.weight(1f)) }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (Widget.Battery !in granted) Action("Show connected devices") { onAllow(Widget.Battery) }
        }
        Txt(
            "Choose widgets", color = Palette.Muted, size = 15.sp, align = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().quietClick(onClick = onEdit).padding(vertical = 14.dp),
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Clock(now: Long) {
    val h24 = DateFormat.is24HourFormat(LocalContext.current)
    val locale = Locale.getDefault()
    Column(Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp)) {
        Row {
            Txt(
                SimpleDateFormat(if (h24) "HH:mm" else "h:mm", locale).format(Date(now)),
                size = 68.sp, weight = FontWeight.Light, maxLines = 1, modifier = Modifier.alignByBaseline(),
            )
            if (!h24) Txt(
                SimpleDateFormat("a", locale).format(Date(now)),
                size = 18.sp, color = Palette.Muted, modifier = Modifier.alignByBaseline().padding(start = 8.dp),
            )
        }
        Txt(dateText(now, "EEEEdMMMM"), color = Palette.Muted, size = 17.sp)
    }
}

@Composable
private fun WeatherToday(widgets: Widgets, now: Long, time: (Long) -> String, onCity: () -> Unit) {
    val city by widgets.weather.city.collectAsState()
    val weather by widgets.weather.weather.collectAsState()
    val failed by widgets.weather.failed.collectAsState()
    val c = city
    val w = weather
    if (c == null) {
        Title("Weather")
        Action("Choose your city", onCity)
        return
    }
    Title(c.name, "Change", onCity)
    if (w == null) {
        Note(if (failed) "Couldn't load. Trying again in a few minutes." else "Loading…")
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("${w.temp}°", size = 52.sp, weight = FontWeight.Light, maxLines = 1)
            Column(Modifier.padding(start = 14.dp)) {
                Txt(w.sky, size = 18.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Txt("Feels like ${w.feels}°", color = Palette.Muted, size = 14.sp, maxLines = 1)
            }
        }
        Txt("Humidity ${w.humidity}%  ·  Wind ${w.wind} ${w.windUnit}", color = Palette.Muted, size = 13.sp)
        Rule()
        Row(Modifier.fillMaxWidth()) {
            w.days.forEachIndexed { i, d ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Txt(if (i == 0) "Today" else weekday(d.date), color = Palette.Muted, size = 13.sp, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Txt("${d.high}°", size = 18.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    Txt("${d.low}°", color = Palette.Muted, size = 14.sp, maxLines = 1)
                    Spacer(Modifier.height(4.dp))
                    Txt(d.sky, color = Palette.Muted, size = 12.sp, maxLines = 1)
                    Txt(d.rain?.takeIf { it >= 20 }?.let { "$it%" } ?: "", color = Palette.Muted, size = 12.sp, maxLines = 1)
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
    val updated = w?.let { "Updated " + (if (now - it.fetchedAt > WeatherSource.STALE_MS) dateText(it.fetchedAt, "EEE") + " " else "") + time(it.fetchedAt) }
    Txt(listOfNotNull(updated, "Open-Meteo.com").joinToString("  ·  "), color = Palette.Faint, size = 12.sp)
}

@Composable
private fun Activities(widgets: Widgets) {
    val haptic = LocalHapticFeedback.current
    val list by widgets.activities.collectAsState()
    var text by remember { mutableStateOf("") }
    list.forEach { a ->
        Row(
            Modifier.fillMaxWidth()
                .quietClick(onLongClick = { widgets.removeActivity(a.name) }) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); widgets.toggleActivity(a.name)
                }
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CheckMark(a.done)
            Txt(
                a.name, size = 18.sp, maxLines = 1,
                color = if (a.done) Palette.Faint else Palette.Ink, modifier = Modifier.weight(1f).padding(start = 12.dp),
            )
        }
    }
    if (list.size < Widgets.MAX_ACTIVITIES) {
        AddLine(text, { text = it }, "Add an activity") { if (widgets.addActivity(text)) text = "" }
    }
    if (list.isNotEmpty()) Txt("Hold one to remove it.", color = Palette.Faint, size = 12.sp)
}

@Composable
private fun StepsToday(steps: Int?, widgets: Widgets, onGoal: () -> Unit) {
    val goal by widgets.goal.collectAsState()
    if (steps == null) {
        Note("Waiting for the sensor…")
        return
    }
    val n = NumberFormat.getIntegerInstance()
    val part = (steps.toFloat() / goal.steps).coerceIn(0f, 1f)
    Row(Modifier.fillMaxWidth().quietClick(onClick = onGoal).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Ring(part, 84.dp, 7.dp) { Txt("${(part * 100).toInt()}%", size = 18.sp, weight = FontWeight.SemiBold) }
        Column(Modifier.padding(start = 18.dp)) {
            Txt(n.format(steps), size = 32.sp, weight = FontWeight.SemiBold, maxLines = 1)
            Txt(if (steps >= goal.steps) "Goal reached" else "of ${n.format(goal.steps)}", color = Palette.Muted, size = 14.sp, maxLines = 1)
            Txt("About ${n.format(goal.calories(steps))} kcal", color = Palette.Muted, size = 14.sp, maxLines = 1)
        }
    }
}

@Composable
private fun DaysLeft(widgets: Widgets, now: Long) {
    val context = LocalContext.current
    val list by widgets.countdowns.collectAsState()
    var text by remember { mutableStateOf("") }
    val today = widgets.today()
    val year = Calendar.getInstance().apply { timeInMillis = now }
    @Composable
    fun Line(name: String, days: Long, modifier: Modifier = Modifier) {
        Row(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Txt(name, size = 17.sp, maxLines = 1, modifier = Modifier.weight(1f).alignByBaseline())
            if (days > 0) {
                Txt("$days", size = 26.sp, weight = FontWeight.SemiBold, modifier = Modifier.alignByBaseline().padding(start = 12.dp))
                Txt(if (days == 1L) " day" else " days", color = Palette.Muted, size = 13.sp, modifier = Modifier.alignByBaseline())
            } else {
                Txt(
                    if (days == 0L) "Today" else "Passed", size = 17.sp, weight = FontWeight.SemiBold,
                    color = if (days < 0) Palette.Faint else Palette.Ink, modifier = Modifier.alignByBaseline().padding(start = 12.dp),
                )
            }
        }
    }
    list.forEach { c -> Line(c.name, c.day - today, Modifier.quietClick(onLongClick = { widgets.removeCountdown(c) }) {}) }
    Line(
        "End of ${year.get(Calendar.YEAR)}",
        (year.getActualMaximum(Calendar.DAY_OF_YEAR) - year.get(Calendar.DAY_OF_YEAR)).toLong(),
    )
    // Name first, then the calendar opens to pick its date.
    AddLine(text, { text = it }, "Add a date") {
        val name = text.trim()
        if (name.isNotEmpty()) {
            DatePickerDialog(
                context,
                { _, y, m, d ->
                    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(y, m, d) }
                    widgets.addCountdown(Countdown(name, utc.timeInMillis / 86_400_000L))
                    text = ""
                },
                year.get(Calendar.YEAR), year.get(Calendar.MONTH), year.get(Calendar.DAY_OF_MONTH),
            ).apply { datePicker.minDate = now }.show()
        }
    }
    if (list.isNotEmpty()) Txt("Hold one to remove it.", color = Palette.Faint, size = 12.sp)
}

@Composable
private fun Battery(name: String, percent: Int?, charging: Boolean, modifier: Modifier) {
    Column(modifier.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Ring((percent ?: 0) / 100f, 60.dp, 5.dp) {
            Txt(percent?.let { "$it" } ?: "–", size = 17.sp, weight = FontWeight.SemiBold, color = if (percent == null) Palette.Muted else Palette.Ink)
        }
        Spacer(Modifier.height(6.dp))
        Txt(name, size = 13.sp, maxLines = 1, align = TextAlign.Center)
        val note = when {
            percent == null -> "Not reported"
            charging -> "Charging"
            percent <= 20 -> "Low"
            else -> null
        }
        if (note != null) Txt(note, color = Palette.Muted, size = 12.sp, maxLines = 1)
    }
}

/** Daily step goal, and the weight the calorie estimate uses. */
@Composable
fun GoalScreen(widgets: Widgets, onDone: () -> Unit) {
    val goal = remember { widgets.goal.value }
    var steps by remember { mutableStateOf("${goal.steps}") }
    var weight by remember { mutableStateOf("${goal.weightKg}") }
    val newSteps = steps.toIntOrNull()?.takeIf { it in 100..100_000 }
    val newWeight = weight.toIntOrNull()?.takeIf { it in 20..300 }
    val save = {
        if (newSteps != null && newWeight != null) { widgets.setGoal(StepGoal(newSteps, newWeight)); onDone() }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
        Header("Daily goal", "Calories are an estimate from your steps and weight. Both stay on this phone.")
        Column(Modifier.padding(horizontal = 28.dp)) {
            Txt("Steps a day", color = Palette.Muted, size = 14.sp)
            Field(steps, { steps = it.filter(Char::isDigit).take(6) }, "8000", ImeAction.Next, numbers = true) {}
            Spacer(Modifier.height(12.dp))
            Txt("Your weight in kg", color = Palette.Muted, size = 14.sp)
            Field(weight, { weight = it.filter(Char::isDigit).take(3) }, "70", ImeAction.Done, numbers = true) { save() }
            Spacer(Modifier.height(8.dp))
            Txt(
                if (newSteps != null && newWeight != null) "About ${StepGoal(newSteps, newWeight).calories(newSteps)} kcal a day"
                else "Steps 100 to 100,000, weight 20 to 300 kg.",
                color = Palette.Muted, size = 14.sp,
            )
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Save", Modifier.fillMaxWidth()) { save() }
        }
    }
}

/** Pick the city the weather is for. */
@Composable
fun CityScreen(widgets: Widgets, onDone: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Result<List<City>>?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(query) {
        result = null
        if (query.trim().length >= 2) {
            delay(400)
            result = widgets.weather.search(query)
        }
    }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
        Header("Your city", "Only this city is sent to the weather service, Open-Meteo.")
        Column(Modifier.padding(horizontal = 28.dp)) {
            Field(query, { query = it }, "Type a city", ImeAction.Search, Modifier.focusRequester(focus)) {}
            Spacer(Modifier.height(8.dp))
            result?.onSuccess { cities ->
                if (cities.isEmpty()) Txt("No city found.", color = Palette.Muted, size = 14.sp)
                cities.forEach { c ->
                    Column(Modifier.fillMaxWidth().quietClick { widgets.weather.setCity(c); onDone() }.padding(vertical = 10.dp)) {
                        Txt(c.name, size = 22.sp, weight = FontWeight.SemiBold, maxLines = 1)
                        if (c.region.isNotEmpty()) Txt(c.region, color = Palette.Muted, size = 14.sp, maxLines = 1)
                    }
                }
            }?.onFailure { Txt("Couldn't search. Check your connection.", color = Palette.Muted, size = 14.sp) }
        }
    }
}

/** A quiet dark tile, with its title and a small detail or link opposite. */
@Composable
private fun Card(title: String? = null, detail: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(CARD).padding(16.dp)) {
        if (title != null) Title(title, detail)
        content()
    }
}

@Composable
private fun Title(text: String, detail: String? = null, onDetail: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onDetail != null) Modifier.quietClick(onClick = onDetail) else Modifier).padding(bottom = 8.dp)) {
        Txt(text, color = Palette.Muted, size = 14.sp, weight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
        if (detail != null) Txt(detail, color = Palette.Muted, size = 14.sp)
    }
}

@Composable
private fun Note(text: String) = Txt(text, color = Palette.Muted, size = 15.sp)

@Composable
private fun Rule() = Box(Modifier.fillMaxWidth().padding(vertical = 12.dp).height(1.dp).background(LINE))

/** Progress as a ring that starts at the top, with something in the middle. */
@Composable
private fun Ring(fraction: Float, size: Dp, thickness: Dp, content: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val t = thickness.toPx()
            val at = Offset(t / 2, t / 2)
            val box = Size(this.size.width - t, this.size.height - t)
            drawArc(LINE, 0f, 360f, false, at, box, style = Stroke(t))
            if (fraction > 0f) drawArc(Palette.Ink, -90f, 360f * fraction, false, at, box, style = Stroke(t, cap = StrokeCap.Round))
        }
        content()
    }
}

/** The same + line as the to-do list. */
@Composable
private fun AddLine(value: String, onValue: (String) -> Unit, hint: String, onAdd: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PlusMark()
        Field(value, onValue, hint, ImeAction.Done, Modifier.padding(start = 12.dp), size = 18.sp, onAction = onAdd)
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit) {
    Txt(text, size = 18.sp, weight = FontWeight.SemiBold, modifier = Modifier.quietClick(onClick = onClick).padding(vertical = 6.dp))
}

@Composable
private fun Field(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    action: ImeAction,
    modifier: Modifier = Modifier,
    numbers: Boolean = false,
    size: TextUnit = 20.sp,
    onAction: () -> Unit,
) {
    BasicTextField(
        value = value,
        onValueChange = { onValue(it.take(60)) },
        singleLine = true,
        textStyle = TextStyle(color = Palette.Ink, fontSize = size),
        cursorBrush = SolidColor(Palette.Ink),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences, imeAction = action,
            keyboardType = if (numbers) KeyboardType.Number else KeyboardType.Text,
        ),
        keyboardActions = KeyboardActions(onAny = { if (action == ImeAction.Next) defaultKeyboardAction(action) else onAction() }),
        modifier = modifier.fillMaxWidth().padding(vertical = 10.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Txt(hint, color = Palette.Faint, size = size, maxLines = 1)
            inner()
        },
    )
}

private fun weekday(iso: String): String = runCatching {
    SimpleDateFormat("EEE", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)!!)
}.getOrDefault(iso)
