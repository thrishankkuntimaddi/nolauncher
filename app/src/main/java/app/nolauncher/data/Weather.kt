package app.nolauncher.data

import android.content.SharedPreferences
import android.net.Uri
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

data class City(val name: String, val region: String, val lat: Double, val lon: Double, val country: String = "")

data class DayForecast(val date: String, val sky: String, val high: Int, val low: Int, val rain: Int?)

data class Weather(
    val fetchedAt: Long,
    val temp: Int,
    val feels: Int,
    val humidity: Int,
    val wind: Int,
    val windUnit: String,
    val sky: String,
    val days: List<DayForecast>,
)

/**
 * Weather from Open-Meteo (no account, no key). The only thing that ever leaves the phone is the
 * city you typed and its coordinates, and only once you've chosen one.
 */
class WeatherSource(private val sp: SharedPreferences, private val scope: CoroutineScope) {

    private val _city = MutableStateFlow(readCity())
    val city: StateFlow<City?> = _city.asStateFlow()

    private val _weather = MutableStateFlow(
        sp.getString(K_BODY, null)?.let { runCatching { parse(it, sp.getLong(K_AT, 0)) }.getOrNull() }
    )
    val weather: StateFlow<Weather?> = _weather.asStateFlow()

    /** True when the last attempt to update didn't work. */
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    private var lastTry = 0L

    fun setCity(c: City) {
        sp.edit {
            putString(K_CITY, JSONObject().put("n", c.name).put("r", c.region).put("la", c.lat).put("lo", c.lon).put("c", c.country).toString())
            remove(K_BODY); remove(K_AT)
        }
        _city.value = c
        _weather.value = null
        lastTry = 0
        refreshIfStale()
    }

    fun refreshIfStale() {
        val c = _city.value ?: return
        val now = System.currentTimeMillis()
        if (now - (_weather.value?.fetchedAt ?: 0) in 0 until FRESH_MS) return
        if (now - lastTry in 0 until RETRY_MS) return
        lastTry = now
        scope.launch {
            // Units follow the city, not the phone's language: many phones outside the US run in US English.
            val us = c.country == "US"
            val result = runCatching {
                val body = get(
                    "https://api.open-meteo.com/v1/forecast?latitude=${c.lat}&longitude=${c.lon}" +
                        "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
                        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                        "&timezone=auto&forecast_days=4" +
                        if (us) "&temperature_unit=fahrenheit&wind_speed_unit=mph" else ""
                )
                body to parse(body, now)
            }
            // The city may have been changed while this was loading.
            if (_city.value != c) return@launch
            _failed.value = result.isFailure
            result.onSuccess { (body, w) ->
                _weather.value = w
                sp.edit { putString(K_BODY, body); putLong(K_AT, now) }
            }
        }
    }

    /** Cities matching [query]; fails when there's no connection. */
    suspend fun search(query: String): Result<List<City>> = withContext(Dispatchers.IO) {
        runCatching {
            val lang = Locale.getDefault().language
            val body = get(
                "https://geocoding-api.open-meteo.com/v1/search?count=8&format=json&language=$lang&name=" + Uri.encode(query.trim())
            )
            val a = JSONObject(body).optJSONArray("results") ?: return@runCatching emptyList()
            (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
                City(
                    o.getString("name"),
                    listOf(o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.joinToString(", "),
                    // Two decimals (about 1 km) is plenty for a forecast.
                    (o.getDouble("latitude") * 100).roundToInt() / 100.0,
                    (o.getDouble("longitude") * 100).roundToInt() / 100.0,
                    o.optString("country_code"),
                )
            }.distinct()
        }
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 10_000
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun parse(body: String, at: Long): Weather {
        val o = JSONObject(body)
        val now = o.getJSONObject("current")
        val d = o.getJSONObject("daily")
        val dates = d.getJSONArray("time")
        fun num(key: String, i: Int) = d.getJSONArray(key).getDouble(i).roundToInt()
        return Weather(
            fetchedAt = at,
            temp = now.getDouble("temperature_2m").roundToInt(),
            feels = now.getDouble("apparent_temperature").roundToInt(),
            humidity = now.getDouble("relative_humidity_2m").roundToInt(),
            wind = now.getDouble("wind_speed_10m").roundToInt(),
            windUnit = o.getJSONObject("current_units").getString("wind_speed_10m").replace("mp/h", "mph"),
            sky = sky(now.getInt("weather_code")),
            days = (0 until dates.length()).map { i ->
                val rain = d.getJSONArray("precipitation_probability_max")
                DayForecast(
                    dates.getString(i), sky(num("weather_code", i)),
                    num("temperature_2m_max", i), num("temperature_2m_min", i),
                    if (rain.isNull(i)) null else rain.getInt(i),
                )
            },
        )
    }

    private fun readCity(): City? = runCatching {
        val o = JSONObject(sp.getString(K_CITY, null) ?: return null)
        City(o.getString("n"), o.getString("r"), o.getDouble("la"), o.getDouble("lo"), o.optString("c"))
    }.getOrNull()

    companion object {
        private const val FRESH_MS = 30 * 60_000L
        private const val RETRY_MS = 5 * 60_000L
        /** Older than this, the day it's from is shown too. */
        const val STALE_MS = 3 * 60 * 60_000L
        private const val K_CITY = "city"
        private const val K_BODY = "forecast"
        private const val K_AT = "forecast_at"

        /** WMO weather codes, in words. */
        fun sky(code: Int): String = when (code) {
            0 -> "Clear"
            1 -> "Mostly clear"
            2 -> "Partly cloudy"
            3 -> "Cloudy"
            45, 48 -> "Fog"
            51, 53, 55, 56, 57 -> "Drizzle"
            61 -> "Light rain"
            63 -> "Rain"
            65 -> "Heavy rain"
            66, 67 -> "Freezing rain"
            71, 73, 75, 77 -> "Snow"
            80, 81, 82 -> "Showers"
            85, 86 -> "Snow showers"
            95, 96, 99 -> "Thunderstorm"
            else -> "—"
        }
    }
}
