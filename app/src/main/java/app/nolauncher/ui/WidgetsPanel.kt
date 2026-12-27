package app.nolauncher.ui

import android.app.DatePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nolauncher.data.CalEvent
import app.nolauncher.data.City
import app.nolauncher.data.Countdown
import app.nolauncher.data.StepGoal
import app.nolauncher.data.Widget
import app.nolauncher.data.WeatherSource
import app.nolauncher.data.Widgets
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private fun dateText(at: Long, skeleton: String): String {
    val locale = Locale.getDefault()
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(at))
}

private fun eventTime(e: CalEvent, now: Long, time: (Long) -> String) = when {
    e.allDay -> "All day"
    e.begin <= now -> "Now"
    else -> time(e.begin)
}

/** The panel you reach by swiping right on home: one section per widget that's switched on. */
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

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(24.dp))
        if (Widget.Clock in on) Column(Modifier.padding(start = 28.dp, end = 28.dp, bottom = 28.dp)) {
            Txt(time.format(Date(now)), size = 44.sp, weight = FontWeight.Bold, maxLines = 1)
            Txt(dateText(now, "EEEEdMMMM"), color = Palette.Muted, size = 16.sp)
        }
        if (Widget.Weather in on) Section("Weather") {
            val city by widgets.weather.city.collectAsState()
            val weather by widgets.weather.weather.collectAsState()
            val failed by widgets.weather.failed.collectAsState()
            val c = city
            val w = weather
            if (c == null) {
                Action("Choose your city", onCity)
            } else {
                if (w == null) {
                    Txt(if (failed) "Couldn't load. Trying again in a few minutes." else "Loading…", color = Palette.Muted, size = 16.sp)
                } else {
                    Txt("${w.temp}° ${w.sky}", size = 30.sp, weight = FontWeight.SemiBold)
                    Txt("Feels ${w.feels}°  ·  Humidity ${w.humidity}%  ·  Wind ${w.wind} ${w.windUnit}", color = Palette.Muted, size = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    w.days.forEachIndexed { i, d ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Txt(if (i == 0) "Today" else weekday(d.date), size = 16.sp, modifier = Modifier.width(72.dp))
                            Txt(
                                d.sky + (d.rain?.takeIf { it >= 20 }?.let { "  $it%" } ?: ""),
                                color = Palette.Muted, size = 16.sp, maxLines = 1, modifier = Modifier.weight(1f),
                            )
                            Txt("${d.high}° / ${d.low}°", size = 16.sp)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Txt(
                    listOfNotNull(c.name, w?.let { "updated ${if (now - it.fetchedAt > WeatherSource.STALE_MS) dateText(it.fetchedAt, "EEE") + " " else ""}${time.format(Date(it.fetchedAt))}" }, "Open-Meteo.com", "Change city").joinToString("  ·  "),
                    color = Palette.Faint, size = 13.sp,
                    modifier = Modifier.quietClick(onClick = onCity).padding(vertical = 6.dp),
                )
            }
        }
        if (Widget.Battery in on) Section("Batteries") {
            val phone by widgets.phone.collectAsState()
            val devices by widgets.devices.collectAsState()
            phone?.let { Level("This phone", it.percent, if (it.charging) "charging" else null) }
            devices.forEach { Level(it.name, it.percent, null) }
            when {
                Widget.Battery !in granted -> Action("Show connected devices") { onAllow(Widget.Battery) }
                devices.isEmpty() -> Txt("No Bluetooth devices connected.", color = Palette.Muted, size = 14.sp)
            }
        }
        if (Widget.Activities in on) Section("Daily activities") { Activities(widgets) }
        if (Widget.Steps in on) Section("Steps & calories") {
            val steps by widgets.steps.collectAsState()
            when {
                !widgets.hasStepSensor -> Txt("This phone has no step sensor.", color = Palette.Muted, size = 14.sp)
                Widget.Steps !in granted -> Action("Count my steps") { onAllow(Widget.Steps) }
                else -> StepsToday(steps, widgets, onGoal)
            }
        }
        if (Widget.Days in on) Section("Days left") { DaysLeft(widgets, now) }
        if (Widget.Calendar in on) Section("Calendar") {
            val events by widgets.events.collectAsState()
            when {
                Widget.Calendar !in granted -> Action("Show today's events") { onAllow(Widget.Calendar) }
                events.isEmpty() -> Txt("Nothing left today.", color = Palette.Muted, size = 14.sp)
                else -> events.forEach { e ->
                    Row(Modifier.fillMaxWidth().quietClick { onEvent(e) }.padding(vertical = 6.dp)) {
                        Txt(eventTime(e, now) { time.format(Date(it)) }, color = Palette.Muted, size = 16.sp, modifier = Modifier.width(84.dp))
                        Txt(e.title, size = 16.sp, maxLines = 2, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        Txt(
            "Choose widgets", color = Palette.Muted, size = 16.sp, weight = FontWeight.SemiBold,
            modifier = Modifier.quietClick(onClick = onEdit).padding(horizontal = 28.dp, vertical = 16.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Activities(widgets: Widgets) {
    val list by widgets.activities.collectAsState()
    var text by remember { mutableStateOf("") }
    list.forEach { a ->
        Row(
            Modifier.fillMaxWidth()
                .quietClick(onLongClick = { widgets.removeActivity(a.name) }) { widgets.toggleActivity(a.name) }
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Txt(
                a.name, size = 20.sp, weight = FontWeight.SemiBold, maxLines = 1,
                color = if (a.done) Palette.Faint else Palette.Ink, modifier = Modifier.weight(1f),
            )
            Box(
                Modifier.size(24.dp).clip(CircleShape)
                    .then(if (a.done) Modifier.background(Palette.Ink) else Modifier.border(1.5.dp, Palette.Faint, CircleShape)),
            )
        }
    }
    if (list.size < Widgets.MAX_ACTIVITIES) {
        Field(text, { text = it }, "Add a daily activity", ImeAction.Done) {
            if (widgets.addActivity(text)) text = ""
        }
    }
    if (list.isNotEmpty()) Txt("Hold one to remove it.", color = Palette.Faint, size = 13.sp)
}

@Composable
private fun StepsToday(steps: Int?, widgets: Widgets, onGoal: () -> Unit) {
    val goal by widgets.goal.collectAsState()
    if (steps == null) {
        Txt("Waiting for the sensor…", color = Palette.Muted, size = 14.sp)
        return
    }
    val n = NumberFormat.getIntegerInstance()
    Column(Modifier.fillMaxWidth().quietClick(onClick = onGoal)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Txt(n.format(steps), size = 30.sp, weight = FontWeight.SemiBold)
            Txt("  of ${n.format(goal.steps)} steps", color = Palette.Muted, size = 16.sp, modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.height(6.dp))
        Bar((steps.toFloat() / goal.steps).coerceIn(0f, 1f), Palette.Ink)
        Spacer(Modifier.height(8.dp))
        Txt("About ${n.format(goal.calories(steps))} of ${n.format(goal.calories(goal.steps))} kcal burned", size = 16.sp)
        Txt(
            (if (steps >= goal.steps) "Goal reached" else "${n.format(goal.steps - steps)} steps to go") + "  ·  Change goal",
            color = Palette.Faint, size = 13.sp, modifier = Modifier.padding(vertical = 6.dp),
        )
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
        Row(modifier.fillMaxWidth().padding(vertical = 7.dp)) {
            Txt(name, size = 18.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Txt(
                when {
                    days < 0 -> "Passed"
                    days == 0L -> "Today"
                    days == 1L -> "1 day"
                    else -> "$days days"
                },
                size = 18.sp, weight = FontWeight.SemiBold, color = if (days < 0) Palette.Faint else Palette.Ink,
            )
        }
    }
    list.forEach { c -> Line(c.name, c.day - today, Modifier.quietClick(onLongClick = { widgets.removeCountdown(c) }) {}) }
    Line(
        "End of ${year.get(Calendar.YEAR)}",
        (year.getActualMaximum(Calendar.DAY_OF_YEAR) - year.get(Calendar.DAY_OF_YEAR)).toLong(),
    )
    // Name first, then the calendar opens to pick its date.
    Field(text, { text = it }, "Add a date, like an exam", ImeAction.Done) {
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
    if (list.isNotEmpty()) Txt("Hold one to remove it.", color = Palette.Faint, size = 13.sp)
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

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Palette.Surface)) {
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(color))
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

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 28.dp)) {
        Txt(title, color = Palette.Muted, size = 14.sp, weight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun Action(text: String, onClick: () -> Unit) {
    Txt(text, size = 20.sp, weight = FontWeight.SemiBold, modifier = Modifier.quietClick(onClick = onClick).padding(vertical = 8.dp))
}

@Composable
private fun Level(name: String, percent: Int?, note: String?) {
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row {
            Txt(name, size = 18.sp, maxLines = 1, modifier = Modifier.weight(1f))
            Txt(
                percent?.let { "$it%" + (note?.let { n -> " $n" } ?: "") } ?: "Battery not reported",
                size = if (percent == null) 14.sp else 18.sp, color = if (percent == null) Palette.Muted else Palette.Ink,
            )
        }
        if (percent != null) {
            Spacer(Modifier.height(6.dp))
            Bar(percent / 100f, if (percent <= 20) Palette.Muted else Palette.Ink)
        }
    }
}

@Composable
private fun Field(
    value: String,
    onValue: (String) -> Unit,
    hint: String,
    action: ImeAction,
    modifier: Modifier = Modifier,
    numbers: Boolean = false,
    onAction: () -> Unit,
) {
    BasicTextField(
        value = value,
        onValueChange = { onValue(it.take(60)) },
        singleLine = true,
        textStyle = TextStyle(color = Palette.Ink, fontSize = 20.sp),
        cursorBrush = SolidColor(Palette.Ink),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences, imeAction = action,
            keyboardType = if (numbers) KeyboardType.Number else KeyboardType.Text,
        ),
        keyboardActions = KeyboardActions(onAny = { if (action == ImeAction.Next) defaultKeyboardAction(action) else onAction() }),
        modifier = modifier.fillMaxWidth().padding(vertical = 10.dp),
        decorationBox = { inner ->
            if (value.isEmpty()) Txt(hint, color = Palette.Faint, size = 20.sp, maxLines = 1)
            inner()
        },
    )
}

private fun weekday(iso: String): String = runCatching {
    SimpleDateFormat("EEE", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)!!)
}.getOrDefault(iso)
