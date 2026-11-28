package com.gadoon.pakweather.domain

import com.google.gson.JsonObject
import java.time.LocalDate

data class DayHist(val date: LocalDate, val tmax: Double?, val tmin: Double?, val rain: Double?)

data class MonthStat(val month: Int, val avgMax: Double, val avgMin: Double, val avgRainMm: Double, val avgRainyDays: Double)

/** Climate normals and recent history computed from the Open-Meteo ERA5 archive (reanalysis, ~9 km grid). */
data class Climate(val monthly: List<MonthStat>, val recent: List<DayHist>, val fromYear: Int, val toDate: LocalDate)

object ClimateParser {
    fun parse(j: JsonObject): Climate? {
        if (!j.has("daily")) return null
        val d = j.getAsJsonObject("daily")
        val t = d.getAsJsonArray("time")
        fun arr(n: String) = d.getAsJsonArray(n)
        val tx = arr("temperature_2m_max"); val tn = arr("temperature_2m_min"); val pr = arr("precipitation_sum")
        fun v(a: com.google.gson.JsonArray, i: Int): Double? = a.get(i).takeIf { !it.isJsonNull }?.asDouble
        val rows = (0 until t.size()).map { i ->
            DayHist(LocalDate.parse(t.get(i).asString), v(tx, i), v(tn, i), v(pr, i))
        }
        if (rows.isEmpty()) return null

        val byYM = rows.groupBy { it.date.year to it.date.monthValue }.filter { it.value.size >= 25 }
        val stats = (1..12).mapNotNull { m ->
            val groups = byYM.filter { it.key.second == m }.values
            if (groups.isEmpty()) return@mapNotNull null
            val maxs = groups.flatMap { g -> g.mapNotNull { it.tmax } }
            val mins = groups.flatMap { g -> g.mapNotNull { it.tmin } }
            if (maxs.isEmpty() || mins.isEmpty()) return@mapNotNull null
            val totals = groups.map { g -> g.sumOf { it.rain ?: 0.0 } }
            val wet = groups.map { g -> g.count { (it.rain ?: 0.0) >= 1.0 }.toDouble() }
            MonthStat(m, maxs.average(), mins.average(), totals.average(), wet.average())
        }
        return Climate(stats, rows.takeLast(30), rows.first().date.year, rows.last().date)
    }
}
