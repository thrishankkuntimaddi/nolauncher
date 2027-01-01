package app.nolauncher.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.pow

/** One app on one day: how long it was in front, and how often it was opened. */
data class AppUse(val ms: Long, val opens: Int)

/**
 * Which apps you use, and for how long. With Android's usage access it reads the phone's own record;
 * without it, it only knows what was opened from NoLauncher. Nothing leaves the phone.
 */
class Usage(private val context: Context, private val history: History) {
    private val sp = context.getSharedPreferences("nolauncher_usage", Context.MODE_PRIVATE)
    private val stats = ContextCompat.getSystemService(context, UsageStatsManager::class.java)

    private val _today = MutableStateFlow<Map<String, AppUse>?>(null)
    /** By package; null until it's been read. */
    val today: StateFlow<Map<String, AppUse>?> = _today.asStateFlow()

    /** Opens from here by app key, fading by a tenth each day so old habits drop out. */
    private val own: MutableMap<String, Double> = runCatching {
        val o = JSONObject(sp.getString(K_OPENS, "{}")!!)
        o.keys().asSequence().associateWith { o.getDouble(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    fun opened(app: AppEntry) {
        val t = today()
        val days = t - sp.getLong(K_DAY, t)
        if (days > 0) {
            val fade = 0.9.pow(days.toDouble())
            own.keys.toList().forEach { k -> own[k] = own.getValue(k) * fade }
            own.values.removeAll { it < 0.1 }
        }
        own[app.key] = (own[app.key] ?: 0.0) + 1
        sp.edit { putString(K_OPENS, JSONObject(own as Map<*, *>).toString()); putLong(K_DAY, t) }
    }

    /** App keys, most opened first. Empty until there's something to go on. */
    suspend fun mostUsed(apps: List<AppEntry>): List<String> {
        val mine = own.toMap()
        if (allowed(context)) {
            val opens = HashMap<String, Int>()
            read(apps, WEEK).values.forEach { day -> day.forEach { (pkg, use) -> opens[pkg] = (opens[pkg] ?: 0) + use.opens } }
            // A package can have several launcher entries: take the one you open.
            val entry = apps.filter { !it.isWork }.groupBy { it.packageName }.mapValues { (_, l) -> l.maxByOrNull { mine[it.key] ?: 0.0 }!!.key }
            return opens.filter { it.value >= MIN_OPENS }.entries.sortedByDescending { it.value }.mapNotNull { entry[it.key] }
        }
        return mine.filter { it.value >= MIN_OPENS }.entries.sortedByDescending { it.value }.map { it.key }
    }

    /** Brings [today] up to date, and the report's record of the last [days]. */
    suspend fun refresh(apps: List<AppEntry>, days: Int = 1) {
        if (!allowed(context) || apps.isEmpty()) return
        // One day more, so an app left open over midnight is seen from its start. That extra day isn't complete itself.
        val all = read(apps, days + 1) - (today() - days)
        _today.value = all[today()].orEmpty()
        history.screen(all.mapValues { (_, day) -> (day.values.sumOf { it.ms } / 60_000).toInt() })
    }

    /** Walks Android's event log: an app is in front from its resume to its pause, or until the screen goes off. */
    private suspend fun read(apps: List<AppEntry>, days: Int): Map<Long, Map<String, AppUse>> = withContext(Dispatchers.IO) {
        val known = apps.mapTo(HashSet()) { it.packageName }
        val midnights = (0..days).map { i ->
            Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, i - days + 1)
            }.timeInMillis
        }
        val first = today() - days + 1
        val now = System.currentTimeMillis()
        val ms = Array(days) { HashMap<String, Long>() }
        val opens = Array(days) { HashMap<String, Int>() }
        fun dayOf(t: Long) = (midnights.indexOfLast { it <= t }).coerceIn(0, days - 1)

        var front: String? = null
        var since = 0L
        var last: String? = null
        fun close(at: Long) {
            val pkg = front ?: return
            front = null
            if (pkg !in known) return
            // Past midnight, each day gets its own part.
            for (d in dayOf(since)..dayOf(at)) {
                val part = minOf(at, midnights[d + 1]) - maxOf(since, midnights[d])
                if (part > 0) ms[d][pkg] = (ms[d][pkg] ?: 0L) + part
            }
        }
        runCatching {
            val log = stats?.queryEvents(midnights.first(), now) ?: return@runCatching
            val e = UsageEvents.Event()
            while (log.getNextEvent(e)) when (e.eventType) {
                RESUMED -> {
                    close(e.timeStamp)
                    front = e.packageName; since = e.timeStamp
                    // Moving between an app's own screens isn't opening it again.
                    if (e.packageName != last && e.packageName in known) dayOf(e.timeStamp).let { opens[it][e.packageName] = (opens[it][e.packageName] ?: 0) + 1 }
                    last = e.packageName
                }
                PAUSED -> if (e.packageName == front) close(e.timeStamp)
                SCREEN_OFF -> close(e.timeStamp)
            }
            close(now)
        }
        (0 until days).filter { ms[it].isNotEmpty() || opens[it].isNotEmpty() }.associate { d ->
            first + d to (ms[d].keys + opens[d].keys).associateWith { AppUse(ms[d][it] ?: 0L, opens[d][it] ?: 0) }
        }
    }

    companion object {
        /** Android keeps its detailed log for about a week. */
        const val WEEK = 7
        private const val MIN_OPENS = 3
        private const val RESUMED = 1
        private const val PAUSED = 2
        private const val SCREEN_OFF = 16
        private const val K_OPENS = "opens"
        private const val K_DAY = "day"

        @Suppress("DEPRECATION")
        fun allowed(context: Context): Boolean = runCatching {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)
    }
}
