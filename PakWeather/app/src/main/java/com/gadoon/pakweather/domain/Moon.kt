package com.gadoon.pakweather.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Moon phase, moonrise and moonset are CALCULATED astronomically on the device (Open-Meteo has no
 * moon data). Low-precision algorithm (SunCalc style): typical error of a few minutes.
 */
object Moon {
    private const val RAD = PI / 180
    private const val J2000 = 2451545.0
    private const val OBLIQUITY = RAD * 23.4397

    data class Info(
        val phaseName: String,
        val illumination: Int,     // percent
        val age: Double,           // days
        val rise: LocalDateTime?,
        val set: LocalDateTime?,
        val emoji: String,
    )

    private fun julian(epochSec: Long): Double = epochSec / 86400.0 + 2440587.5

    fun phaseFraction(epochSec: Long): Double {
        val f = ((julian(epochSec) - 2451550.1) / 29.530588853)
        return f - Math.floor(f)
    }

    private fun phaseName(f: Double): Pair<String, String> = when {
        f < 0.03 || f >= 0.97 -> "New Moon" to "🌑"
        f < 0.22 -> "Waxing Crescent" to "🌒"
        f < 0.28 -> "First Quarter" to "🌓"
        f < 0.47 -> "Waxing Gibbous" to "🌔"
        f < 0.53 -> "Full Moon" to "🌕"
        f < 0.72 -> "Waning Gibbous" to "🌖"
        f < 0.78 -> "Last Quarter" to "🌗"
        else -> "Waning Crescent" to "🌘"
    }

    private fun altitude(epochSec: Long, latDeg: Double, lonDeg: Double): Double {
        val d = julian(epochSec) - J2000
        val L = RAD * (218.316 + 13.176396 * d)
        val M = RAD * (134.963 + 13.064993 * d)
        val F = RAD * (93.272 + 13.229350 * d)
        val l = L + RAD * 6.289 * sin(M)
        val b = RAD * 5.128 * sin(F)
        val ra = atan2(sin(l) * cos(OBLIQUITY) - tan(b) * sin(OBLIQUITY), cos(l))
        val dec = asin(sin(b) * cos(OBLIQUITY) + cos(b) * sin(OBLIQUITY) * sin(l))
        val lw = RAD * -lonDeg
        val phi = RAD * latDeg
        val theta = RAD * (280.16 + 360.9856235 * d) - lw
        val H = theta - ra
        val alt = asin(sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(H))
        // 0.133° parallax/refraction allowance as in SunCalc
        return alt / RAD - 0.133
    }

    /** Rise/set times for the local calendar [date] at a place with the given UTC offset. */
    fun forDay(date: LocalDate, latDeg: Double, lonDeg: Double, utcOffsetSec: Int): Info {
        val startUtc = date.atStartOfDay().toEpochSecond(ZoneOffset.UTC) - utcOffsetSec
        val noon = startUtc + 12 * 3600
        val f = phaseFraction(noon)
        val illum = ((1 - cos(2 * PI * f)) / 2 * 100).toInt()
        var rise: LocalDateTime? = null
        var set: LocalDateTime? = null
        val step = 600L // 10 minutes
        var prev = altitude(startUtc, latDeg, lonDeg)
        var t = startUtc + step
        while (t <= startUtc + 24 * 3600) {
            val cur = altitude(t, latDeg, lonDeg)
            if (prev < 0 && cur >= 0 && rise == null) {
                val frac = (0 - prev) / (cur - prev)
                rise = LocalDateTime.ofEpochSecond(t - step + (frac * step).toLong() + utcOffsetSec, 0, ZoneOffset.UTC)
            }
            if (prev >= 0 && cur < 0 && set == null) {
                val frac = (prev - 0) / (prev - cur)
                set = LocalDateTime.ofEpochSecond(t - step + (frac * step).toLong() + utcOffsetSec, 0, ZoneOffset.UTC)
            }
            prev = cur
            t += step
        }
        val (name, emoji) = phaseName(f)
        return Info(name, illum, f * 29.530588853, rise, set, emoji)
    }
}
