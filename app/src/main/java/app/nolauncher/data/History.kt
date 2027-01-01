package app.nolauncher.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

/** Days since 1970, by the phone's own clock: a new day starts at local midnight. */
fun today(): Long {
    val now = System.currentTimeMillis()
    return (now + TimeZone.getDefault().getOffset(now)).floorDiv(86_400_000L)
}

/** What one day came to. [steps] is null if they weren't counted; [activities] is how many were on the list. */
data class DayRecord(
    val steps: Int? = null,
    val done: List<String> = emptyList(),
    val activities: Int = 0,
    val tasks: Int = 0,
)

/** One small record per day for the report. Kept on the phone, for a year. */
class History(context: Context) {
    private val sp = context.getSharedPreferences("nolauncher_history", Context.MODE_PRIVATE)
    private val _days = MutableStateFlow(read())
    val days: StateFlow<Map<Long, DayRecord>> = _days.asStateFlow()

    private val _screen = MutableStateFlow(
        runCatching { JSONObject(sp.getString(K_SCREEN, "{}")!!).let { o -> o.keys().asSequence().associate { it.toLong() to o.getInt(it) } } }.getOrDefault(emptyMap())
    )
    /** Minutes of screen time by day. */
    val screen: StateFlow<Map<Long, Int>> = _screen.asStateFlow()

    /** Android drops its older details, so a day never goes back down. */
    fun screen(minutes: Map<Long, Int>) {
        val next = (_screen.value + minutes.mapValues { (d, m) -> maxOf(m, _screen.value[d] ?: 0) }).filterKeys { it > today() - KEEP_DAYS }
        if (next == _screen.value) return
        _screen.value = next
        sp.edit { putString(K_SCREEN, JSONObject(next.mapKeys { "${it.key}" }).toString()) }
    }

    private fun update(day: Long, f: (DayRecord) -> DayRecord): Boolean {
        val old = _days.value[day]
        val new = f(old ?: DayRecord())
        if (new == old) return false
        _days.value = (_days.value + (day to new)).filterKeys { it > day - KEEP_DAYS }
        return true
    }

    /** Steps change every second while walking, so they're only written out by [save]. */
    fun steps(day: Long, steps: Int) { update(day) { it.copy(steps = steps) } }

    fun activities(day: Long, list: List<DayActivity>) {
        if (update(day) { it.copy(done = list.filter { a -> a.done }.map { a -> a.name }, activities = list.size) }) save()
    }

    fun task(day: Long, change: Int) {
        if (update(day) { it.copy(tasks = (it.tasks + change).coerceAtLeast(0)) }) save()
    }

    fun rename(from: String, to: String) {
        _days.value = _days.value.mapValues { (_, d) -> d.copy(done = d.done.map { if (it == from) to else it }) }
        save()
    }

    fun save() {
        val json = JSONObject()
        _days.value.forEach { (day, d) ->
            json.put("$day", JSONObject().putOpt("steps", d.steps).put("done", JSONArray(d.done)).put("of", d.activities).put("tasks", d.tasks))
        }
        sp.edit { putString(K_DAYS, json.toString()) }
    }

    private fun read(): Map<Long, DayRecord> = runCatching {
        val o = JSONObject(sp.getString(K_DAYS, "{}")!!)
        o.keys().asSequence().associate { k ->
            val d = o.getJSONObject(k)
            val done = d.getJSONArray("done")
            k.toLong() to DayRecord(
                if (d.has("steps")) d.getInt("steps") else null,
                (0 until done.length()).map { done.getString(it) }, d.getInt("of"), d.getInt("tasks"),
            )
        }
    }.getOrDefault(emptyMap())

    private companion object {
        const val KEEP_DAYS = 366
        const val K_DAYS = "days"
        const val K_SCREEN = "screen"
    }
}
