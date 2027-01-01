package app.nolauncher.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Build
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

enum class Widget(val title: String, val what: String) {
    Clock("Clock & date", "The time, large, and today's date"),
    Weather("Weather", "For a city you choose. Uses the internet, never your location"),
    Battery("Batteries", "This phone and connected Bluetooth devices"),
    Steps("Steps & calories", "Counted by your phone's step sensor, against your daily goal"),
    Screen("Screen time", "How long you've been on your phone today"),
    Days("Days left", "Countdown to the dates that matter to you"),
    Calendar("Calendar", "What's left on your calendar today"),
}

data class PhoneBattery(val percent: Int, val charging: Boolean)

/** [percent] is null when the device is connected but doesn't report its battery. */
data class DeviceBattery(val name: String, val percent: Int?)

data class DayActivity(val name: String, val done: Boolean)

/** A date worth counting down to; [day] is days since 1970. */
data class Countdown(val name: String, val day: Long)

/** What a day's walking is measured against. Weight only feeds the calorie estimate. */
data class StepGoal(val steps: Int, val weightKg: Int) {
    /** Walking burns roughly 0.57 kcal per kg per 1000 steps (about 40 kcal at 70 kg). */
    fun calories(walked: Int): Int = (walked * weightKg * 0.00057).roundToInt()
}

data class CalEvent(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean)

/**
 * Everything the widgets panel shows. Only works while the launcher is in front
 * ([start] … [stop]); there is no background service and nothing polls.
 */
class Widgets(private val context: Context, private val history: History) {
    private val sp = context.getSharedPreferences("nolauncher_widgets", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running = false

    private val _enabled = MutableStateFlow(
        sp.getStringSet(K_OFF, emptySet()).orEmpty().let { off -> Widget.entries.filter { it.name !in off }.toSet() }
    )
    val enabled: StateFlow<Set<Widget>> = _enabled.asStateFlow()

    /** Widgets whose permission is granted (or that need none); observed, so a new grant shows at once. */
    private val _granted = MutableStateFlow(emptySet<Widget>())
    val granted: StateFlow<Set<Widget>> = _granted.asStateFlow()

    private val _now = MutableStateFlow(System.currentTimeMillis())
    val now: StateFlow<Long> = _now.asStateFlow()

    private val _phone = MutableStateFlow<PhoneBattery?>(null)
    val phone: StateFlow<PhoneBattery?> = _phone.asStateFlow()

    private val _devices = MutableStateFlow<List<DeviceBattery>>(emptyList())
    val devices: StateFlow<List<DeviceBattery>> = _devices.asStateFlow()

    private val _events = MutableStateFlow<List<CalEvent>>(emptyList())
    val events: StateFlow<List<CalEvent>> = _events.asStateFlow()

    private val _steps = MutableStateFlow<Int?>(null)
    val steps: StateFlow<Int?> = _steps.asStateFlow()

    private val _goal = MutableStateFlow(StepGoal(sp.getInt(K_GOAL, 8000), sp.getInt(K_WEIGHT, 70)))
    val goal: StateFlow<StepGoal> = _goal.asStateFlow()

    private val _countdowns = MutableStateFlow(readCountdowns())
    val countdowns: StateFlow<List<Countdown>> = _countdowns.asStateFlow()

    private var day = sp.getLong(K_DAY, today())
    private val _activities = MutableStateFlow(readActivities())
    val activities: StateFlow<List<DayActivity>> = _activities.asStateFlow()

    val weather = WeatherSource(sp, scope)

    val hasStepSensor: Boolean
        get() = sensors?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

    // ── Lifecycle ───────────────────────────────────────────────────────

    fun start() {
        if (!running) {
            running = true
            val time = IntentFilter(Intent.ACTION_TIME_TICK).apply {
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
            }
            // Only the system can send these, so no exported flag (its pre-13 emulation drops the sticky battery level).
            context.registerReceiver(timeReceiver, time)
            // Sticky: delivers the current level right away.
            context.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val bt = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED).apply {
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(BT_LEVEL_CHANGED)
            }
            // Exported because the Bluetooth stack runs as its own app. It only triggers a re-read.
            ContextCompat.registerReceiver(context, bluetoothReceiver, bt, ContextCompat.RECEIVER_EXPORTED)
        }
        refresh()
    }

    fun stop() {
        if (!running) return
        running = false
        listOf(timeReceiver, batteryReceiver, bluetoothReceiver).forEach { runCatching { context.unregisterReceiver(it) } }
        sensors?.unregisterListener(stepListener)
        history.save()
    }

    /** Re-reads everything; also called after a permission or a switch changes. */
    fun refresh() {
        _granted.value = Widget.entries.filter { has(it) }.toSet()
        tick()
        val on = _enabled.value
        sensors?.unregisterListener(stepListener)
        if (running && Widget.Steps in on && has(Widget.Steps)) {
            sensors?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let {
                sensors.registerListener(stepListener, it, SensorManager.SENSOR_DELAY_NORMAL)
            }
        } else _steps.value = null
        readDevices()
    }

    private fun tick() {
        _now.value = System.currentTimeMillis()
        rollover()
        if (Widget.Weather in _enabled.value) weather.refreshIfStale()
        readEvents()
    }

    fun setEnabled(w: Widget, on: Boolean) {
        _enabled.value = if (on) _enabled.value + w else _enabled.value - w
        sp.edit { putStringSet(K_OFF, Widget.entries.filter { it !in _enabled.value }.map { it.name }.toSet()) }
        refresh()
    }

    // ── Permissions ─────────────────────────────────────────────────────

    /** The runtime permission a widget needs on this Android version, if any. */
    fun permissionFor(w: Widget): String? = when (w) {
        Widget.Battery -> Manifest.permission.BLUETOOTH_CONNECT.takeIf { Build.VERSION.SDK_INT >= 31 }
        Widget.Steps -> Manifest.permission.ACTIVITY_RECOGNITION.takeIf { Build.VERSION.SDK_INT >= 29 }
        Widget.Calendar -> Manifest.permission.READ_CALENDAR
        else -> null
    }

    private fun has(w: Widget): Boolean = if (w == Widget.Screen) Usage.allowed(context) else permissionFor(w)?.let {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    } ?: true

    // ── Batteries ───────────────────────────────────────────────────────

    private val timeReceiver = receiver { tick() }

    private val batteryReceiver = receiver { i ->
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) {
            _phone.value = PhoneBattery(level * 100 / scale, i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
        }
    }

    private val bluetoothReceiver = receiver { readDevices() }

    @SuppressLint("MissingPermission") // has() checks it, and a refusal mid-read is caught below.
    private fun readDevices() {
        if (Widget.Battery !in _enabled.value || !has(Widget.Battery)) {
            _devices.value = emptyList(); return
        }
        scope.launch {
            _devices.value = runCatching {
                val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
                adapter?.takeIf { it.isEnabled }?.bondedDevices.orEmpty()
                    .filter { hidden(it, "isConnected") == true }
                    .map { d ->
                        val name = (if (Build.VERSION.SDK_INT >= 30) d.alias else null) ?: d.name ?: "Device"
                        DeviceBattery(name, (hidden(d, "getBatteryLevel") as? Int)?.takeIf { it in 0..100 })
                    }
                    .sortedBy { it.name.lowercase() }
            }.getOrDefault(emptyList())
        }
    }

    /** Android has no public API for these two; if a phone blocks them we just show less. */
    private fun hidden(d: BluetoothDevice, method: String): Any? =
        runCatching { BluetoothDevice::class.java.getMethod(method).invoke(d) }.getOrNull()

    // ── Calendar ────────────────────────────────────────────────────────

    private fun readEvents() {
        if (Widget.Calendar !in _enabled.value || !has(Widget.Calendar)) {
            _events.value = emptyList(); return
        }
        scope.launch {
            _events.value = runCatching {
                val julian = today() + JULIAN_EPOCH
                val uri = CalendarContract.Instances.CONTENT_BY_DAY_URI.buildUpon()
                    .appendPath("$julian").appendPath("$julian").build()
                val columns = arrayOf(
                    CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY,
                )
                val now = System.currentTimeMillis()
                val found = mutableListOf<CalEvent>()
                context.contentResolver.query(
                    uri, columns, "${CalendarContract.Instances.VISIBLE} = 1", null, CalendarContract.Instances.BEGIN,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val title = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Untitled"
                        found += CalEvent(c.getLong(0), title, c.getLong(2), c.getLong(3), c.getInt(4) == 1)
                    }
                }
                // Timed events first: the next one is what matters at a glance.
                found.filter { it.allDay || it.end > now }.sortedWith(compareBy({ it.allDay }, { it.begin }))
            }.getOrDefault(emptyList())
        }
    }

    // ── Steps ───────────────────────────────────────────────────────────

    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    private val stepListener = object : SensorEventListener {
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        override fun onSensorChanged(event: SensorEvent) = onStepTotal(event.values[0].toLong())
    }

    /**
     * The sensor counts since boot, so keep the reading the day started at. Steps between the last
     * look yesterday and the first look today count as today's; the first ever day starts at zero.
     */
    private fun onStepTotal(total: Long) {
        val t = today()
        val savedDay = sp.getLong(K_STEP_DAY, -1)
        val last = sp.getLong(K_STEP_LAST, total)
        var base = sp.getLong(K_STEP_BASE, total)
        var carry = sp.getLong(K_STEP_CARRY, 0)
        val rebooted = total < last
        if (savedDay != t) {
            carry = 0
            base = if (savedDay != t - 1) total else if (rebooted) 0 else last
        } else if (rebooted) {
            carry += last - base
            base = 0
        }
        sp.edit {
            putLong(K_STEP_DAY, t); putLong(K_STEP_LAST, total)
            putLong(K_STEP_BASE, base); putLong(K_STEP_CARRY, carry)
        }
        val steps = (carry + total - base).toInt()
        _steps.value = steps
        history.steps(t, steps)
    }

    fun setGoal(g: StepGoal) {
        _goal.value = g
        sp.edit { putInt(K_GOAL, g.steps); putInt(K_WEIGHT, g.weightKg) }
    }

    // ── Days left ───────────────────────────────────────────────────────

    fun addCountdown(c: Countdown) = saveCountdowns(_countdowns.value.filterNot { it.name == c.name } + c)

    fun removeCountdown(c: Countdown) = saveCountdowns(_countdowns.value - c)

    private fun saveCountdowns(list: List<Countdown>) {
        _countdowns.value = list.sortedBy { it.day }
        val json = JSONArray().apply { _countdowns.value.forEach { put(JSONObject().put("name", it.name).put("day", it.day)) } }
        sp.edit { putString(K_COUNTDOWNS, json.toString()) }
    }

    private fun readCountdowns(): List<Countdown> = runCatching {
        val a = JSONArray(sp.getString(K_COUNTDOWNS, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { Countdown(it.getString("name"), it.getLong("day")) }
    }.getOrDefault(emptyList())

    // ── Daily activities ────────────────────────────────────────────────

    private fun rollover() {
        val t = today()
        // A day with nothing ticked still counts in the report.
        if (t == day) { history.activities(day, _activities.value); return }
        day = t
        saveActivities(_activities.value.map { it.copy(done = false) })
    }

    fun addActivity(name: String): Boolean {
        val clean = name.trim()
        val cur = _activities.value
        if (clean.isEmpty() || cur.size >= MAX_ACTIVITIES || cur.any { it.name.equals(clean, ignoreCase = true) }) return false
        saveActivities(cur + DayActivity(clean, false))
        return true
    }

    fun toggleActivity(name: String) {
        rollover()
        saveActivities(_activities.value.map { if (it.name == name) it.copy(done = !it.done) else it })
    }

    /** Returns false if the new name is empty or taken. */
    fun renameActivity(name: String, to: String): Boolean {
        val clean = to.trim()
        if (clean == name) return true
        if (clean.isEmpty() || _activities.value.any { it.name != name && it.name.equals(clean, ignoreCase = true) }) return false
        history.rename(name, clean)
        saveActivities(_activities.value.map { if (it.name == name) it.copy(name = clean) else it })
        return true
    }

    fun moveActivity(name: String, by: Int) = saveActivities(_activities.value.moved(_activities.value.indexOfFirst { it.name == name }, by))

    fun removeActivity(name: String) = saveActivities(_activities.value.filterNot { it.name == name })

    private fun saveActivities(list: List<DayActivity>) {
        _activities.value = list
        val json = JSONArray().apply { list.forEach { put(JSONObject().put("name", it.name).put("done", it.done)) } }
        sp.edit { putString(K_ACTIVITIES, json.toString()); putLong(K_DAY, day) }
        history.activities(day, list)
    }

    private fun readActivities(): List<DayActivity> = runCatching {
        val a = JSONArray(sp.getString(K_ACTIVITIES, "[]"))
        (0 until a.length()).map { a.getJSONObject(it) }.map { DayActivity(it.getString("name"), it.getBoolean("done")) }
    }.getOrDefault(emptyList())

    private fun receiver(f: (Intent) -> Unit) = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = f(intent)
    }

    companion object {
        const val MAX_ACTIVITIES = 12
        private const val JULIAN_EPOCH = 2_440_588L
        private const val BT_LEVEL_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val K_OFF = "off"
        private const val K_DAY = "day"
        private const val K_ACTIVITIES = "activities"
        private const val K_GOAL = "step_goal"
        private const val K_WEIGHT = "weight_kg"
        private const val K_COUNTDOWNS = "countdowns"
        private const val K_STEP_DAY = "step_day"
        private const val K_STEP_LAST = "step_last"
        private const val K_STEP_BASE = "step_base"
        private const val K_STEP_CARRY = "step_carry"
    }
}

/** The same list with item [i] moved by [by] places; unchanged if that would leave the list. */
fun <T> List<T>.moved(i: Int, by: Int): List<T> =
    if (i !in indices || i + by !in indices) this else toMutableList().apply { add(i + by, removeAt(i)) }
