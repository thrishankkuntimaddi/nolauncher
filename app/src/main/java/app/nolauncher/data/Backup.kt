package app.nolauncher.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything you've set up, as one readable file you keep: layout, names, groups, limits, tasks,
 * daily activities and the report's history.
 */
object Backup {
    private const val APP = "nolauncher"
    private const val VERSION = 1
    private const val LIMITS = "nolauncher_limits"
    private val FILES = listOf(
        "nolauncher", "nolauncher_names", LIMITS, "nolauncher_todo", "nolauncher_widgets", "nolauncher_history", "nolauncher_usage",
    )
    /** About this phone right now, not about you: the step sensor's position, the last forecast, when lists last filled. */
    private val SKIP = setOf("step_day", "step_last", "step_base", "step_carry", "forecast", "forecast_at", "filled")
    private const val MAX_BYTES = 5_000_000

    /** A backup that has been read and checked, ready to restore. */
    class Contents internal constructor(val savedAt: Long, internal val files: Map<String, Map<String, Any>>)

    fun write(context: Context): String {
        val files = JSONObject()
        FILES.forEach { name ->
            val o = JSONObject()
            prefs(context, name).all.forEach { (k, v) ->
                if (k in SKIP || v == null) return@forEach
                val (type, value) = when (v) {
                    is String -> "s" to v
                    is Boolean -> "b" to v
                    is Int -> "i" to v
                    is Long -> "l" to v
                    is Set<*> -> "set" to JSONArray(v)
                    else -> return@forEach
                }
                o.put(k, JSONObject().put("t", type).put("v", value))
            }
            files.put(name, o)
        }
        return JSONObject().put("app", APP).put("version", VERSION).put("saved", System.currentTimeMillis()).put("data", files).toString(1)
    }

    /** Null if it isn't a NoLauncher backup this version can read. Nothing is changed. */
    fun read(text: String): Contents? = runCatching {
        if (text.length > MAX_BYTES) return null
        val root = JSONObject(text)
        if (root.getString("app") != APP || root.getInt("version") > VERSION) return null
        val data = root.getJSONObject("data")
        val files = FILES.filter { data.has(it) }.associateWith { name ->
            val o = data.getJSONObject(name)
            o.keys().asSequence().filter { it !in SKIP }.associateWith { k ->
                val e = o.getJSONObject(k)
                when (e.getString("t")) {
                    "s" -> e.getString("v")
                    "b" -> e.getBoolean("v")
                    "i" -> e.getInt("v")
                    "l" -> e.getLong("v")
                    "set" -> e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                    else -> error("Unknown type")
                }
            }
        }
        if (files.isEmpty()) null else Contents(root.getLong("saved"), files)
    }.getOrNull()

    /** Replaces what's here. The app has to start again afterwards to pick it up. */
    fun restore(context: Context, from: Contents): Boolean = from.files.map { (name, values) ->
        val sp = prefs(context, name)
        val keep = sp.all.filterKeys { it in SKIP && it != "filled" }
        val next = if (name == LIMITS) limits(sp.all, values) else values
        sp.edit().clear().apply { (next + keep).forEach { (k, v) -> put(k, v) } }.commit()
    }.all { it }

    /** A restore is not a way around your limits: the stricter one wins, and today's minutes stay counted. */
    private fun limits(here: Map<String, *>, saved: Map<String, Any>): Map<String, Any> {
        fun minutes(v: Any?) = runCatching { JSONObject(v as String).let { o -> o.keys().asSequence().associateWith { o.getInt(it) } } }.getOrDefault(emptyMap())
        val a = minutes(here["limits"])
        val b = minutes(saved["limits"])
        val both = (a.keys + b.keys).associateWith { minOf(a[it] ?: Int.MAX_VALUE, b[it] ?: Int.MAX_VALUE) }
        val today = here.filterKeys { it in setOf("usage", "extra", "day", "pending") }.mapNotNull { (k, v) -> v?.let { k to it } }
        return saved.filterKeys { it == "limits" } + ("limits" to JSONObject(both as Map<*, *>).toString()) + today
    }

    private fun SharedPreferences.Editor.put(k: String, v: Any?) {
        when (v) {
            is String -> putString(k, v)
            is Boolean -> putBoolean(k, v)
            is Int -> putInt(k, v)
            is Long -> putLong(k, v)
            is Set<*> -> putStringSet(k, v.filterIsInstance<String>().toSet())
        }
    }

    private fun prefs(context: Context, name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)
}
