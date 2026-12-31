package app.nolauncher.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

data class Task(val id: Long, val text: String, val done: Boolean = false)

/**
 * The to-do list, saved as you type. Compose state rather than a flow: text fields edit it directly,
 * and a flow's extra hop would make the cursor jump. Blank lines exist on screen but are never saved.
 */
class Todos(context: Context) {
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

    fun toggle(id: Long) = save(tasks.map { if (it.id == id) it.copy(done = !it.done) else it })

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
        tasks = list
        val json = JSONArray()
        list.filter { it.text.isNotBlank() }
            .forEach { json.put(JSONObject().put("id", it.id).put("text", it.text).put("done", it.done)) }
        sp.edit { putString(K_TASKS, json.toString()) }
    }

    private fun read(): List<Task> = runCatching {
        val a = JSONArray(sp.getString(K_TASKS, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }
            .map { Task(it.getLong("id"), it.getString("text"), it.getBoolean("done")) }
    }.getOrDefault(emptyList())

    companion object {
        const val MAX_TASKS = 200
        private const val MAX_LENGTH = 500
        private const val K_TASKS = "tasks"
    }
}
