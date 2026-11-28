package com.gadoon.pakweather.domain

enum class Sky { CLEAR, CLOUDY, FOG, RAIN, STORM, SNOW }

object Codes {
    fun text(c: Int): String = when (c) {
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45 -> "Fog"
        48 -> "Rime fog"
        51 -> "Light drizzle"
        53 -> "Drizzle"
        55 -> "Dense drizzle"
        56, 57 -> "Freezing drizzle"
        61 -> "Light rain"
        63 -> "Rain"
        65 -> "Heavy rain"
        66, 67 -> "Freezing rain"
        71 -> "Light snow"
        73 -> "Snow"
        75 -> "Heavy snow"
        77 -> "Snow grains"
        80 -> "Light showers"
        81 -> "Showers"
        82 -> "Violent showers"
        85 -> "Snow showers"
        86 -> "Heavy snow showers"
        95 -> "Thunderstorm"
        96, 99 -> "Thunderstorm with hail"
        else -> "Unknown"
    }

    fun sky(c: Int): Sky = when (c) {
        0, 1 -> Sky.CLEAR
        2, 3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82 -> Sky.RAIN
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.STORM
        else -> Sky.CLOUDY
    }

    fun icon(c: Int, day: Boolean = true): String = when (sky(c)) {
        Sky.CLEAR -> if (c == 0) (if (day) "☀️" else "🌙") else (if (day) "🌤️" else "🌙")
        Sky.CLOUDY -> if (c == 2) (if (day) "⛅" else "☁️") else "☁️"
        Sky.FOG -> "🌫️"
        Sky.RAIN -> if (c in 51..57) "🌦️" else "🌧️"
        Sky.SNOW -> "❄️"
        Sky.STORM -> "⛈️"
    }
}
