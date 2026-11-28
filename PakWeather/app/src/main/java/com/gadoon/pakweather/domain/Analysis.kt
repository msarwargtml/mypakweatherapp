package com.gadoon.pakweather.domain

import java.time.LocalDateTime
import kotlin.math.max
import kotlin.math.min

data class RainEvent(
    val start: LocalDateTime,
    val end: LocalDateTime,
    val ongoing: Boolean,
    val totalMm: Double,
    val peakMmPerHour: Double,
    val maxPop: Int?,
) {
    val intensity: String get() = Analysis.intensity(peakMmPerHour)
}

enum class AlertType { RAIN_SOON, HEAVY_RAIN, THUNDER, HAIL, HEAT, COLD, USER_HOT, USER_COLD, FOG, DUST, FLOOD, SNOW, WIND, WESTERN_DISTURBANCE, MONSOON }

/** severity: 1 = advisory, 2 = warning, 3 = severe */
data class Alert(
    val key: String,
    val type: AlertType,
    val severity: Int,
    val title: String,
    val detail: String,
    val time: LocalDateTime?,
)

data class UncertaintyNote(val text: String, val spreadMm: Double)

object Analysis {

    /** mm per hour classes (WMO style): light < 2.5, moderate 2.5–7.6, heavy ≥ 7.6. */
    fun intensity(mmPerHour: Double): String = when {
        mmPerHour < 0.1 -> "None"
        mmPerHour < 2.5 -> "Light"
        mmPerHour < 7.6 -> "Moderate"
        else -> "Heavy"
    }

    private const val WET = 0.1   // mm in an hour that counts as rain

    fun nextRain(d: WeatherData, horizonHours: Int = 48): RainEvent? {
        val hrs = d.upcoming(horizonHours)
        val first = hrs.indexOfFirst { it.precip >= WET }
        if (first < 0) return null
        var last = first
        while (last + 1 < hrs.size && hrs[last + 1].precip >= WET) last++
        val ev = hrs.subList(first, last + 1)
        val now = d.nowLocal()
        return RainEvent(
            start = ev.first().time,
            end = ev.last().time.plusHours(1),
            ongoing = first == 0,
            totalMm = ev.sumOf { it.precip },
            peakMmPerHour = ev.maxOf { it.precip },
            maxPop = ev.mapNotNull { it.pop }.maxOrNull(),
        ).let { if (it.start.isBefore(now) && !it.ongoing) it.copy(ongoing = true) else it }
    }

    fun total(d: WeatherData, hours: Int): Double = d.upcoming(hours).sumOf { it.precip }

    fun dailyRain(d: WeatherData, days: Int): List<Day> = d.days.drop(d.todayIndex()).take(days)

    /**
     * Forecast uncertainty: spread between independent models for the next 24 h total.
     * Returns null when multi-model data is not available (e.g. offline cache from older version).
     */
    fun uncertainty(d: WeatherData): UncertaintyNote? {
        if (d.models.isEmpty() || d.modelNames.size < 2) return null
        val now = d.nowLocal().truncatedTo(java.time.temporal.ChronoUnit.HOURS)
        val next = d.models.filter { !it.time.isBefore(now) }.take(24)
        if (next.size < 24) return null
        // 24 h total per model; a model with any missing hour is left out rather than guessed
        val totals = d.modelNames.indices.mapNotNull { k ->
            val v = next.map { it.byModel.getOrNull(k) }
            if (v.any { it == null }) null else d.modelNames[k] to v.sumOf { it!! }
        }
        if (totals.size < 2) return null
        val lo = totals.minOf { it.second }
        val hi = totals.maxOf { it.second }
        val txt = "Next-24 h rainfall by model: " +
            totals.joinToString(", ") { "${prettyModel(it.first)} ${fmt1(it.second)} mm" } +
            ". Spread ${fmt1(hi - lo)} mm: " + when {
                hi - lo < 1.0 -> "models agree well"
                hi - lo < 5.0 -> "moderate disagreement"
                else -> "high uncertainty"
            }
        return UncertaintyNote(txt, hi - lo)
    }

    fun prettyModel(k: String) = when (k) {
        "ecmwf_ifs025" -> "ECMWF"
        "gfs_seamless" -> "GFS"
        "icon_seamless" -> "ICON"
        else -> k
    }

    private fun fmt1(v: Double) = String.format(java.util.Locale.US, "%.1f", v)

    /** Thunderstorm outlook is derived from the model's weather code and CAPE, not a published probability. */
    fun thunderHours(d: WeatherData, hours: Int = 48): List<Hour> =
        d.upcoming(hours).filter { it.code >= 95 || ((it.cape ?: 0.0) >= 1500 && (it.pop ?: 0) >= 40) }

    fun hailHours(d: WeatherData, hours: Int = 72): List<Hour> =
        d.upcoming(hours).filter { it.code == 96 || it.code == 99 }

    fun fogHours(d: WeatherData, hours: Int = 36): List<Hour> =
        d.upcoming(hours).filter { (it.vis != null && it.vis < 1000) || it.code == 45 || it.code == 48 }

    fun snowTotalCm(d: WeatherData, hours: Int): Double = d.upcoming(hours).sumOf { it.snow }

    // ------------------------------------------------------------------------------------
    // Alerts. These are derived from model forecast data. They are NOT official PMD warnings.
    // ------------------------------------------------------------------------------------
    fun alerts(
        d: WeatherData,
        hotUser: Int = 40,
        coldUser: Int = 2,
        rainPopThreshold: Int = 60,
    ): List<Alert> {
        val out = mutableListOf<Alert>()
        val now = d.nowLocal()
        val today = now.toLocalDate()
        val up24 = d.upcoming(24)
        val up48 = d.upcoming(48)
        val days = d.days.drop(d.todayIndex()).take(3)

        // Rain within the next hour (hourly resolution)
        up24.firstOrNull()?.let { h ->
            val next = d.upcoming(2).lastOrNull() ?: h
            val cand = listOf(h, next).firstOrNull { (it.pop ?: 0) >= rainPopThreshold && it.precip >= WET }
            if (cand != null) {
                out += Alert(
                    "rain_${cand.time}", AlertType.RAIN_SOON, 1, "Rain expected within the hour",
                    "${cand.pop}% chance, about ${fmt1(cand.precip)} mm in the hour from ${cand.time.toLocalTime()}.",
                    cand.time,
                )
            }
        }

        // Heavy rain
        up24.filter { it.precip >= 7.6 }.maxByOrNull { it.precip }?.let { h ->
            out += Alert(
                "heavy_${h.time.toLocalDate()}", AlertType.HEAVY_RAIN, if (h.precip >= 20) 3 else 2,
                "Heavy rain expected",
                "Up to ${fmt1(h.precip)} mm/h around ${h.time.toLocalTime()}.", h.time,
            )
        }

        // Flood / flash flood risk (rainfall-based only)
        val r24 = total(d, 24)
        val r72 = total(d, 72)
        if (r24 >= 64.5 || (r72 >= 100 && r24 >= 40)) {
            out += Alert(
                "flood_$today", AlertType.FLOOD, if (r24 >= 115) 3 else 2,
                "Flash-flood risk: very heavy rainfall",
                "Forecast ${fmt1(r24)} mm in 24 h and ${fmt1(r72)} mm in 72 h. " +
                    "This is rainfall-based only; no river-gauge data is used. Follow PDMA/PMD/FFD advisories.", null,
            )
        }

        // Thunderstorm / hail
        thunderHours(d, 48).firstOrNull()?.let { h ->
            out += Alert(
                "thunder_${h.time.toLocalDate()}", AlertType.THUNDER, 2, "Thunderstorm / lightning possible",
                "Model flags thunderstorm conditions around ${h.time.toLocalDate()} ${h.time.toLocalTime()}.", h.time,
            )
        }
        hailHours(d, 72).firstOrNull()?.let { h ->
            out += Alert(
                "hail_${h.time.toLocalDate()}", AlertType.HAIL, 2, "Hail possible",
                "Model shows thunderstorm with hail around ${h.time.toLocalDate()} ${h.time.toLocalTime()}.", h.time,
            )
        }

        // Heat / cold
        days.firstOrNull { (it.tmax ?: -99.0) >= 42 || (it.feelsMax ?: -99.0) >= 46 }?.let { dd ->
            val sev = if ((dd.tmax ?: 0.0) >= 46) 3 else 2
            out += Alert(
                "heat_${dd.date}", AlertType.HEAT, sev, "Extreme heat",
                "High of ${fmt1(dd.tmax ?: 0.0)}°C (feels like ${fmt1(dd.feelsMax ?: 0.0)}°C) on ${dd.date}.", null,
            )
        }
        days.firstOrNull { (it.tmin ?: 99.0) <= 0 }?.let { dd ->
            out += Alert(
                "cold_${dd.date}", AlertType.COLD, if ((dd.tmin ?: 0.0) <= -5) 3 else 2, "Extreme cold / frost",
                "Low of ${fmt1(dd.tmin ?: 0.0)}°C on ${dd.date}.", null,
            )
        }
        days.take(2).firstOrNull { (it.tmax ?: -99.0) >= hotUser }?.let { dd ->
            out += Alert(
                "uhot_${dd.date}_$hotUser", AlertType.USER_HOT, 1, "Above your ${hotUser}°C limit",
                "High of ${fmt1(dd.tmax ?: 0.0)}°C on ${dd.date}.", null,
            )
        }
        days.take(2).firstOrNull { (it.tmin ?: 99.0) <= coldUser }?.let { dd ->
            out += Alert(
                "ucold_${dd.date}_$coldUser", AlertType.USER_COLD, 1, "Below your ${coldUser}°C limit",
                "Low of ${fmt1(dd.tmin ?: 0.0)}°C on ${dd.date}.", null,
            )
        }

        // Fog / visibility
        fogHours(d, 36).let { f ->
            if (f.isNotEmpty()) {
                val worst = f.minByOrNull { it.vis ?: 99999.0 }!!
                out += Alert(
                    "fog_${f.first().time.toLocalDate()}", AlertType.FOG,
                    if ((worst.vis ?: 9999.0) < 200) 2 else 1, "Fog / low visibility",
                    "Visibility down to ${((worst.vis ?: 0.0)).toInt()} m around ${worst.time.toLocalTime()} " +
                        "(${f.size} h affected in the next 36 h).", f.first().time,
                )
            }
        }

        // Dust (CAMS air-quality model dust concentration)
        val dustPeak = d.aq?.hourlyDust
            ?.filter { !it.first.isBefore(now.minusHours(1)) && it.first.isBefore(now.plusHours(36)) }
            ?.maxByOrNull { it.second }
        if (dustPeak != null && dustPeak.second >= 100) {
            out += Alert(
                "dust_${dustPeak.first.toLocalDate()}", AlertType.DUST, if (dustPeak.second >= 250) 3 else 2,
                "Dust / dust-storm conditions",
                "Modelled dust concentration up to ${dustPeak.second.toInt()} µg/m³ around ${dustPeak.first.toLocalTime()}.",
                dustPeak.first,
            )
        }

        // Snow
        val snow72 = snowTotalCm(d, 72)
        if (snow72 >= 1.0) {
            out += Alert(
                "snow_$today", AlertType.SNOW, if (snow72 >= 15) 3 else 1, "Snowfall expected",
                "About ${fmt1(snow72)} cm of snow in the next 72 h (relevant for high ground).", null,
            )
        }

        // Wind
        val maxGust = up48.mapNotNull { it.gust }.maxOrNull()
        if (maxGust != null && maxGust >= 60) {
            out += Alert(
                "wind_$today", AlertType.WIND, if (maxGust >= 90) 3 else 1, "Strong wind gusts",
                "Gusts up to ${maxGust.toInt()} km/h expected.", null,
            )
        }

        // Western disturbance (heuristic)
        val month = today.monthValue
        if (month in listOf(11, 12, 1, 2, 3, 4)) {
            val p = d.upcoming(72)
            val pNow = p.firstOrNull()?.pressure
            val pMin = p.take(48).mapNotNull { it.pressure }.minOrNull()
            val dirs = p.take(48).mapNotNull { it.windDir }
            val westerly = dirs.isNotEmpty() && dirs.count { it in 200..340 } > dirs.size / 2
            if (pNow != null && pMin != null && pNow - pMin >= 4 && r72 >= 5 && westerly) {
                out += Alert(
                    "wd_$today", AlertType.WESTERN_DISTURBANCE, 1, "Possible western disturbance pattern",
                    "Falling pressure (−${fmt1(pNow - pMin)} hPa), westerly winds and ${fmt1(r72)} mm rain in 72 h. " +
                        "Heuristic only: confirm with PMD.", null,
                )
            }
        }

        // Monsoon spell
        if (month in 6..9) {
            val wk = dailyRain(d, 7).sumOf { it.precipSum }
            if (wk >= 40) out += Alert(
                "monsoon_$today", AlertType.MONSOON, 1, "Monsoon-season rain spell",
                "${fmt1(wk)} mm forecast over the next 7 days.", null,
            )
        }

        return out.sortedByDescending { it.severity }
    }

    // Agriculture helpers
    fun sprayWindows(d: WeatherData): List<Hour> =
        d.upcoming(48).filter { (it.wind ?: 99.0) <= 15 && it.precip < WET && (it.pop ?: 0) < 30 }

    fun frostHours(d: WeatherData): List<Hour> = d.upcoming(72).filter { (it.temp ?: 99.0) <= 0 }

    fun clamp(v: Double, lo: Double, hi: Double) = max(lo, min(hi, v))
}
