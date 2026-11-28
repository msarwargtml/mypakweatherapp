package com.gadoon.pakweather.domain

import com.gadoon.pakweather.data.SettingsData
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** All provider data is metric (°C, km/h, mm, hPa, m). These helpers convert for display only. */
class Units(private val s: SettingsData) {
    fun temp(c: Double?, unit: Boolean = true): String {
        if (c == null) return "--"
        val v = if (s.fahrenheit) c * 9 / 5 + 32 else c
        return Math.round(v).toInt().toString() + if (unit) "°" else ""
    }

    fun tempUnit() = if (s.fahrenheit) "°F" else "°C"

    fun tempValue(c: Double): Double = if (s.fahrenheit) c * 9 / 5 + 32 else c

    fun wind(kmh: Double?): String {
        if (kmh == null) return "--"
        return if (s.imperial) "${Math.round(kmh * 0.621371)} mph" else "${Math.round(kmh)} km/h"
    }

    fun windValue(kmh: Double): Double = if (s.imperial) kmh * 0.621371 else kmh
    fun windUnit() = if (s.imperial) "mph" else "km/h"

    fun rain(mm: Double?): String {
        if (mm == null) return "--"
        return if (s.imperial) String.format(Locale.US, "%.2f in", mm / 25.4)
        else String.format(Locale.US, if (mm < 10) "%.1f mm" else "%.0f mm", mm)
    }

    fun rainValue(mm: Double): Double = if (s.imperial) mm / 25.4 else mm
    fun rainUnit() = if (s.imperial) "in" else "mm"

    fun pressure(hpa: Double?): String {
        if (hpa == null) return "--"
        return if (s.imperial) String.format(Locale.US, "%.2f inHg", hpa * 0.02953)
        else "${Math.round(hpa)} hPa"
    }

    fun visibility(m: Double?): String {
        if (m == null) return "--"
        return if (s.imperial) String.format(Locale.US, "%.1f mi", m / 1609.34)
        else if (m >= 10000) String.format(Locale.US, "%.0f km", m / 1000)
        else if (m >= 1000) String.format(Locale.US, "%.1f km", m / 1000)
        else "${m.toInt()} m"
    }

    fun time(t: LocalDateTime?): String {
        if (t == null) return "--"
        return t.format(DateTimeFormatter.ofPattern(if (s.clock24) "HH:mm" else "h:mm a", Locale.US))
    }

    fun hourLabel(t: LocalDateTime): String =
        t.format(DateTimeFormatter.ofPattern(if (s.clock24) "HH:00" else "h a", Locale.US))

    fun dayLabel(d: java.time.LocalDate, today: java.time.LocalDate): String = when (d) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> d.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.US))
    }

    companion object {
        fun compass(deg: Int?): String {
            if (deg == null) return "--"
            val names = listOf("N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW")
            return names[((deg / 22.5) + 0.5).toInt() % 16]
        }

        fun aqiLabel(aqi: Int?): String = when {
            aqi == null -> "--"
            aqi <= 50 -> "Good"
            aqi <= 100 -> "Moderate"
            aqi <= 150 -> "Unhealthy for sensitive groups"
            aqi <= 200 -> "Unhealthy"
            aqi <= 300 -> "Very unhealthy"
            else -> "Hazardous"
        }

        fun uvLabel(uv: Double?): String = when {
            uv == null -> "--"
            uv < 3 -> "Low"
            uv < 6 -> "Moderate"
            uv < 8 -> "High"
            uv < 11 -> "Very high"
            else -> "Extreme"
        }
    }
}
