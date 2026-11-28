package com.gadoon.pakweather.domain

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

data class Hour(
    val time: LocalDateTime,
    val temp: Double?, val feels: Double?, val humidity: Int?, val dew: Double?,
    val pop: Int?, val precip: Double, val snow: Double, val code: Int,
    val pressure: Double?, val cloud: Int?, val vis: Double?,
    val wind: Double?, val windDir: Int?, val gust: Double?,
    val uv: Double?, val cape: Double?, val soilT: Double?, val soilM: Double?,
)

data class Day(
    val date: LocalDate, val code: Int,
    val tmax: Double?, val tmin: Double?, val feelsMax: Double?, val feelsMin: Double?,
    val sunrise: LocalDateTime?, val sunset: LocalDateTime?,
    val uvMax: Double?, val precipSum: Double, val precipHours: Double, val popMax: Int?,
    val snowSum: Double, val windMax: Double?, val gustMax: Double?, val windDir: Int?, val et0: Double?,
)

data class Current(
    val time: LocalDateTime, val temp: Double?, val feels: Double?, val humidity: Int?,
    val isDay: Boolean, val precip: Double, val snow: Double, val code: Int, val cloud: Int?,
    val pressure: Double?, val wind: Double?, val windDir: Int?, val gust: Double?,
)

data class AirQuality(
    val usAqi: Int?, val pm25: Double?, val pm10: Double?, val dust: Double?,
    val hourlyDust: List<Pair<LocalDateTime, Double>>,
)

/** Hourly precipitation from several independent weather models (for forecast uncertainty). */
data class ModelRain(val time: LocalDateTime, val byModel: List<Double?>)

data class WeatherData(
    val utcOffsetSec: Int,
    val elevation: Double?,
    val current: Current,
    val hours: List<Hour>,
    val days: List<Day>,
    val aq: AirQuality?,
    val models: List<ModelRain>,
    val modelNames: List<String>,
    val fetchedAt: Long,
    val generationMs: Double?,
) {
    fun nowLocal(): LocalDateTime =
        LocalDateTime.ofEpochSecond(System.currentTimeMillis() / 1000 + utcOffsetSec, 0, ZoneOffset.UTC)

    /** Index of the hour bucket that contains "now". */
    fun startIndex(): Int {
        val h = nowLocal().truncatedTo(ChronoUnit.HOURS)
        val i = hours.indexOfFirst { !it.time.isBefore(h) }
        return if (i < 0) 0 else i
    }

    fun upcoming(n: Int): List<Hour> = hours.drop(startIndex()).take(n)

    fun todayIndex(): Int {
        val d = nowLocal().toLocalDate()
        val i = days.indexOfFirst { it.date == d }
        return if (i < 0) 0 else i
    }

    fun ageMinutes(): Long = (System.currentTimeMillis() - fetchedAt) / 60000

    /** Forecast is considered outdated after 3 hours without a successful refresh. */
    fun isStale(): Boolean = ageMinutes() > 180
}

// ------------------------------------------------------------------------------------------
// Parsing raw Open-Meteo JSON. Anything the provider omits stays null: nothing is invented.
// ------------------------------------------------------------------------------------------

private class Col(private val a: JsonArray?) {
    fun el(i: Int): JsonElement? = a?.takeIf { i < it.size() }?.get(i)?.takeIf { !it.isJsonNull }
    fun d(i: Int): Double? = el(i)?.asDouble
    fun i(i: Int): Int? = el(i)?.asDouble?.toInt()
    fun s(i: Int): String? = el(i)?.asString
    val size: Int get() = a?.size() ?: 0
}

private fun JsonObject.col(name: String) = Col(if (has(name) && get(name).isJsonArray) getAsJsonArray(name) else null)
private fun JsonObject.num(name: String): Double? =
    if (has(name) && !get(name).isJsonNull && get(name).isJsonPrimitive) get(name).asDouble else null

object WeatherParser {
    fun parse(
        forecast: JsonObject,
        air: JsonObject?,
        models: JsonObject?,
        fetchedAt: Long,
    ): WeatherData {
        val offset = forecast.num("utc_offset_seconds")?.toInt() ?: 18000

        val h = forecast.getAsJsonObject("hourly")
        val times = h.col("time")
        val temp = h.col("temperature_2m"); val feels = h.col("apparent_temperature")
        val hum = h.col("relative_humidity_2m"); val dew = h.col("dew_point_2m")
        val pop = h.col("precipitation_probability"); val pr = h.col("precipitation")
        val snow = h.col("snowfall"); val code = h.col("weather_code")
        val pres = h.col("pressure_msl"); val cloud = h.col("cloud_cover")
        val vis = h.col("visibility"); val ws = h.col("wind_speed_10m")
        val wd = h.col("wind_direction_10m"); val gu = h.col("wind_gusts_10m")
        val uv = h.col("uv_index"); val cape = h.col("cape")
        val st = h.col("soil_temperature_6cm"); val sm = h.col("soil_moisture_0_to_7cm")
        val hours = (0 until times.size).map { i ->
            Hour(
                LocalDateTime.parse(times.s(i)!!),
                temp.d(i), feels.d(i), hum.i(i), dew.d(i),
                pop.i(i), pr.d(i) ?: 0.0, snow.d(i) ?: 0.0, code.i(i) ?: 0,
                pres.d(i), cloud.i(i), vis.d(i), ws.d(i), wd.i(i), gu.d(i),
                uv.d(i), cape.d(i), st.d(i), sm.d(i),
            )
        }

        val dj = forecast.getAsJsonObject("daily")
        val dt = dj.col("time")
        val days = (0 until dt.size).map { i ->
            Day(
                LocalDate.parse(dt.s(i)!!), dj.col("weather_code").i(i) ?: 0,
                dj.col("temperature_2m_max").d(i), dj.col("temperature_2m_min").d(i),
                dj.col("apparent_temperature_max").d(i), dj.col("apparent_temperature_min").d(i),
                dj.col("sunrise").s(i)?.let { LocalDateTime.parse(it) },
                dj.col("sunset").s(i)?.let { LocalDateTime.parse(it) },
                dj.col("uv_index_max").d(i), dj.col("precipitation_sum").d(i) ?: 0.0,
                dj.col("precipitation_hours").d(i) ?: 0.0, dj.col("precipitation_probability_max").i(i),
                dj.col("snowfall_sum").d(i) ?: 0.0, dj.col("wind_speed_10m_max").d(i),
                dj.col("wind_gusts_10m_max").d(i), dj.col("wind_direction_10m_dominant").i(i),
                dj.col("et0_fao_evapotranspiration").d(i),
            )
        }

        val c = forecast.getAsJsonObject("current")
        val cur = Current(
            LocalDateTime.parse(c.get("time").asString),
            c.num("temperature_2m"), c.num("apparent_temperature"), c.num("relative_humidity_2m")?.toInt(),
            (c.num("is_day") ?: 1.0) > 0.5, c.num("precipitation") ?: 0.0, c.num("snowfall") ?: 0.0,
            c.num("weather_code")?.toInt() ?: 0, c.num("cloud_cover")?.toInt(),
            c.num("pressure_msl"), c.num("wind_speed_10m"), c.num("wind_direction_10m")?.toInt(),
            c.num("wind_gusts_10m"),
        )

        var aq: AirQuality? = null
        if (air != null && air.has("current")) {
            val ac = air.getAsJsonObject("current")
            val ah = if (air.has("hourly")) air.getAsJsonObject("hourly") else null
            val dust = ah?.col("dust")
            val at = ah?.col("time")
            val hd = if (ah != null && at != null) (0 until at.size).mapNotNull { i ->
                dust!!.d(i)?.let { LocalDateTime.parse(at.s(i)!!) to it }
            } else emptyList()
            aq = AirQuality(ac.num("us_aqi")?.toInt(), ac.num("pm2_5"), ac.num("pm10"), ac.num("dust"), hd)
        }

        var mr: List<ModelRain> = emptyList()
        var names: List<String> = emptyList()
        if (models != null && models.has("hourly")) {
            val mh = models.getAsJsonObject("hourly")
            val mt = mh.col("time")
            val keys = mh.keySet().filter { it.startsWith("precipitation_") }
            val cols = keys.map { mh.col(it) }
            names = keys.map { it.removePrefix("precipitation_") }
            mr = (0 until mt.size).map { i -> ModelRain(LocalDateTime.parse(mt.s(i)!!), cols.map { it.d(i) }) }
        }

        return WeatherData(
            offset, forecast.num("elevation"), cur, hours, days, aq, mr, names, fetchedAt,
            forecast.num("generationtime_ms"),
        )
    }
}
