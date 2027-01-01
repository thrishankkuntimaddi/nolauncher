package app.nolauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.nolauncher.data.DayRecord
import app.nolauncher.data.today
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/** Minutes used today, against the daily limit if it has one. */
data class AppTime(val name: String, val minutes: Int, val limit: Int?)

/** How the last 7 or 30 days went: tasks, daily activities, steps and screen time. */
@Composable
fun ReportScreen(
    days: Map<Long, DayRecord>,
    activities: List<String>,
    tasksLeft: Int,
    stepGoal: Int,
    screen: Map<Long, Int>,
    apps: List<AppTime>,
    /** Null once usage access is on. */
    onAllowUsage: (() -> Unit)?,
) {
    var span by remember { mutableIntStateOf(7) }
    val today = today()
    val range = (today - span + 1..today).toList()
    val known = range.mapNotNull { days[it] }
    val n = NumberFormat.getIntegerInstance()

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
        Header("Report", if (days.size < 2) "Counting starts today. It fills in as the days go by." else null)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.padding(start = 12.dp)) {
                listOf(7, 30).forEach { d ->
                    Txt(
                        "$d days", size = 16.sp, weight = FontWeight.SemiBold, color = if (d == span) Palette.Ink else Palette.Faint,
                        modifier = Modifier.quietClick { span = d }.padding(end = 20.dp, top = 6.dp, bottom = 6.dp),
                    )
                }
            }
            Card("Tasks", if (tasksLeft == 0) "Nothing left" else "$tasksLeft left to do") {
                Figure(n.format(known.sumOf { it.tasks }), "done")
                Bars(range, { days[it]?.tasks?.toFloat() }) { v -> if (v == 1f) "1 task" else "${v.toInt()} tasks" }
            }
            Card("Daily activities", streak(days, today).takeIf { it > 1 }?.let { "$it days in a row" }) {
                val of = known.sumOf { it.activities }
                if (of == 0) Note("Add some above your tasks to see them here.")
                else {
                    Figure("${known.sumOf { it.done.size } * 100 / of}%", "done")
                    Bars(range, { d -> days[d]?.takeIf { it.activities > 0 }?.let { it.done.size * 100f / it.activities } }, max = 100f) { "${it.roundToInt()}%" }
                    Spacer(Modifier.height(10.dp))
                    val counted = known.count { it.activities > 0 }
                    activities.forEach { name ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Txt(name, size = 16.sp, maxLines = 1, modifier = Modifier.weight(1f))
                            Txt("${known.count { name in it.done }} of $counted days", color = Palette.Muted, size = 14.sp, modifier = Modifier.padding(start = 12.dp))
                        }
                    }
                }
            }
            val steps = known.mapNotNull { it.steps }
            Card("Steps", if (steps.isEmpty()) null else "Goal met ${steps.count { it >= stepGoal }} of ${steps.size} days") {
                if (steps.isEmpty()) Note("Nothing counted yet.")
                else {
                    Figure(n.format(steps.average().roundToInt()), "a day")
                    Bars(range, { days[it]?.steps?.toFloat() }) { "${n.format(it.toInt())} steps" }
                }
            }
            Card("Screen time") {
                val counted = range.mapNotNull { screen[it] }
                if (onAllowUsage != null) Action("Show my screen time", onAllowUsage)
                else if (counted.isEmpty()) Note("Nothing counted yet.")
                else {
                    Figure(duration(counted.average().roundToInt()), "a day")
                    Bars(range, { screen[it]?.toFloat() }) { duration(it.toInt()) }
                }
            }
            if (apps.isNotEmpty()) Card("App time today") {
                apps.forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Txt(a.name, size = 16.sp, maxLines = 1, modifier = Modifier.weight(1f))
                        Txt(if (a.limit == null) duration(a.minutes) else "${a.minutes} of ${a.limit} min", color = if (a.limit != null && a.minutes >= a.limit) Palette.Ink else Palette.Muted, size = 14.sp, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

/** Days in a row with every activity done. Today only counts once it's complete. */
private fun streak(days: Map<Long, DayRecord>, today: Long): Int {
    fun full(d: Long) = days[d]?.let { it.activities > 0 && it.done.size >= it.activities } == true
    var d = if (full(today)) today else today - 1
    var n = 0
    while (full(d)) { n++; d-- }
    return n
}

@Composable
private fun Figure(value: String, unit: String) {
    Row {
        Txt(value, size = 40.sp, weight = FontWeight.Light, maxLines = 1, modifier = Modifier.alignByBaseline())
        Txt(unit, color = Palette.Muted, size = 15.sp, modifier = Modifier.alignByBaseline().padding(start = 6.dp))
    }
}

/** One bar a day, today last. Tap a bar to read it; a day that wasn't counted has no bar. */
@Composable
private fun Bars(range: List<Long>, value: (Long) -> Float?, max: Float? = null, label: (Float) -> String) {
    var picked by remember(range.size) { mutableStateOf(range.last()) }
    val top = max ?: range.maxOf { value(it) ?: 0f }.coerceAtLeast(1f)
    val text = { d: Long -> date(d, range.last()) + ": " + (value(d)?.let(label) ?: "not counted") }
    Txt(text(picked), color = Palette.Muted, size = 13.sp, maxLines = 1, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
    Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        range.forEach { d ->
            val v = value(d)
            Box(
                Modifier.weight(1f).fillMaxHeight().quietClick { picked = d }.semantics { contentDescription = text(d) },
                contentAlignment = Alignment.BottomCenter,
            ) {
                if (v != null) Box(
                    Modifier.widthIn(max = 24.dp).fillMaxWidth()
                        // A counted day with nothing done still shows a sliver.
                        .height((72.dp * (v / top).coerceIn(0f, 1f)).coerceAtLeast(2.dp))
                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                        .background(if (d == picked) Palette.Ink else Palette.Muted.copy(alpha = 0.55f)),
                )
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(LINE))
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        if (range.size <= 7) range.forEach { Txt(format(it, "EEEEE"), color = Palette.Muted, size = 12.sp, align = TextAlign.Center, modifier = Modifier.weight(1f)) }
        else { Txt(format(range.first(), "d MMM"), color = Palette.Muted, size = 12.sp); Txt("Today", color = Palette.Muted, size = 12.sp) }
    }
}

private fun date(day: Long, today: Long) = if (day == today) "Today" else format(day, "EEE d MMM")

private fun format(day: Long, pattern: String): String =
    SimpleDateFormat(pattern, Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(day * 86_400_000L))
