package app.nolauncher.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/**
 * [remindAt] is when to remind you, in epoch millis; null once it has, or if you never asked.
 * [doneDay] is the day it was ticked, so unticking takes it off that day in the report.
 */
data class Task(val id: Long, val text: String, val done: Boolean = false, val remindAt: Long? = null, val doneDay: Long? = null)

/**
 * The to-do list, saved as you type. Compose state rather than a flow: text fields edit it directly,
 * and a flow's extra hop would make the cursor jump. Blank lines exist on screen but are never saved.
 */
class Todos(private val context: Context, private val history: History) {
    private val sp = context.getSharedPreferences("nolauncher_todo", Context.MODE_PRIVATE)

    var tasks by mutableStateOf(read())
        private set

    private var lastId = tasks.maxOfOrNull { it.id } ?: 0L

    /** New lines go under [after], or at the end. Returns the id of the last one added, null if the list is full. */
    fun add(texts: List<String> = listOf(""), after: Long? = null): Long? {
        val new = texts.take(MAX_TASKS - tasks.size).map { Task(++lastId, it.take(MAX_LENGTH)) }
        if (new.isEmpty()) return null
        val at = tasks.indexOfFirst { it.id == after }.let { if (it < 0) tasks.size else it + 1 }
        save(tasks.take(at) + new + tasks.drop(at))
        return new.last().id
    }

    fun setText(id: Long, text: String) =
        save(tasks.map { if (it.id == id) it.copy(text = text.take(MAX_LENGTH)) else it })

    fun toggle(id: Long) {
        val task = tasks.firstOrNull { it.id == id } ?: return
        val day = if (task.done) null else today()
        if (day != null) history.task(day, 1) else task.doneDay?.let { history.task(it, -1) }
        save(tasks.map { if (it.id == id) it.copy(done = !it.done, doneDay = day) else it })
    }

    /** Moves an unfinished task up or down among the other unfinished ones. */
    fun move(id: Long, by: Int) {
        val open = tasks.filterNot { it.done }
        val next = open.moved(open.indexOfFirst { it.id == id }, by).iterator()
        save(tasks.map { if (it.done) it else next.next() })
    }

    fun remindAt(id: Long, at: Long?) = save(tasks.map { if (it.id == id) it.copy(remindAt = at) else it })

    fun finish(id: Long) { if (tasks.any { it.id == id && !it.done }) toggle(id) }

    /** Shows reminders that are due and sets an alarm for the rest. Alarms don't survive a restart, so this runs on every start. */
    fun syncReminders() {
        val now = System.currentTimeMillis()
        val due = tasks.filter { it.wantsReminder && it.remindAt!! <= now }
        due.forEach { Reminders.show(context, it) }
        if (due.isNotEmpty()) save(tasks.map { if (it in due) it.copy(remindAt = null) else it })
        tasks.filter { it.wantsReminder }.forEach { Reminders.schedule(context, it.id, it.remindAt!!) }
    }

    private val Task.wantsReminder get() = remindAt != null && !done && text.isNotBlank()

    fun remove(id: Long) = save(tasks.filterNot { it.id == id })

    /** What the last [clearDone] took away, until it's undone or the list is left. */
    var cleared by mutableStateOf<List<Task>?>(null)
        private set

    fun clearDone() {
        cleared = tasks
        save(tasks.filterNot { it.done })
    }

    /** Puts cleared tasks back where they were, keeping anything written since. */
    fun undoClear() {
        val before = cleared ?: return
        cleared = null
        val now = tasks.associateBy { it.id }
        val old = before.mapTo(HashSet()) { it.id }
        save((before.filter { it.done || it.id in now }.map { now[it.id] ?: it } + tasks.filter { it.id !in old }).take(MAX_TASKS))
    }

    fun forgetCleared() { cleared = null }

    fun isBlank(id: Long) = tasks.none { it.id == id && it.text.isNotBlank() }

    fun dropBlank() = save(tasks.filterNot { it.text.isBlank() })

    private fun save(list: List<Task>) {
        if (list == tasks) return
        val open = list.filterNot { it.done }.mapTo(HashSet()) { it.id }
        tasks.forEach { if (!it.done && it.id !in open) Reminders.dismiss(context, it.id) }
        val alarms = tasks.filter { it.wantsReminder }.associate { it.id to it.remindAt!! }
        tasks = list
        val wanted = list.filter { it.wantsReminder }.associate { it.id to it.remindAt!! }
        alarms.keys.forEach { if (it !in wanted) Reminders.cancel(context, it) }
        wanted.forEach { (id, at) -> if (alarms[id] != at) Reminders.schedule(context, id, at) }
        val json = JSONArray()
        list.filter { it.text.isNotBlank() }
            .forEach { json.put(JSONObject().put("id", it.id).put("text", it.text).put("done", it.done).putOpt("remind", it.remindAt).putOpt("doneDay", it.doneDay)) }
        sp.edit { putString(K_TASKS, json.toString()) }
    }

    private fun read(): List<Task> = runCatching {
        val a = JSONArray(sp.getString(K_TASKS, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }
            .map { Task(it.getLong("id"), it.getString("text"), it.getBoolean("done"), it.optLong("remind").takeIf { at -> at > 0 }, it.optLong("doneDay").takeIf { d -> d > 0 }) }
    }.getOrDefault(emptyList())

    companion object {
        const val MAX_TASKS = 200
        private const val MAX_LENGTH = 500
        private const val K_TASKS = "tasks"
    }
}
