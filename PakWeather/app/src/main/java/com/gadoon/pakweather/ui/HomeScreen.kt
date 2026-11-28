package com.gadoon.pakweather.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gadoon.pakweather.data.Presets
import com.gadoon.pakweather.data.SettingsData
import com.gadoon.pakweather.domain.Alert
import com.gadoon.pakweather.domain.Analysis
import com.gadoon.pakweather.domain.Codes
import com.gadoon.pakweather.domain.Moon
import com.gadoon.pakweather.domain.Sky
import com.gadoon.pakweather.domain.Units
import com.gadoon.pakweather.domain.WeatherData
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(vm: AppViewModel, s: SettingsData) {
    val w = vm.weather
    val loc = vm.selected
    val u = Units(s)
    val ctx = LocalContext.current
    val sky = if (w != null) Codes.sky(w.current.code) else Sky.CLOUDY
    val day = w?.current?.isDay ?: true

    SkyBackground(sky, day) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ----- header -----
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(loc?.name ?: "Pak Weather", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Text(loc?.region ?: "", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                    }
                    if (vm.loading) CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp), color = Color.White, strokeWidth = 2.dp)
                    else IconButton({ vm.refresh() }) { Icon(Icons.Default.Refresh, "Refresh", tint = Color.White) }
                    if (w != null && loc != null) IconButton({
                        val i = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText(loc.name, w, u))
                        }
                        ctx.startActivity(Intent.createChooser(i, "Share weather"))
                    }) { Icon(Icons.Default.Share, "Share", tint = Color.White) }
                }
            }

            if (w == null) {
                item {
                    GlassCard {
                        Text(vm.error ?: "Loading weather…", color = Color.White)
                    }
                }
                return@LazyColumn
            }

            // ----- offline / stale banner -----
            item { FreshnessBanner(w, vm.error, u) }

            // ----- current conditions -----
            item { CurrentCard(w, u) }

            // ----- rain outlook -----
            item { RainCard(w, u) }

            // ----- alerts -----
            item { AlertsCard(Analysis.alerts(w, s.hotThreshold, s.coldThreshold, s.rainThreshold)) }

            // ----- Swabi / Topi / Amazai watch -----
            item { LocalWatchCard(vm, s, u) }

            // ----- details -----
            item { DetailsCard(w, u) }

            // ----- sun & moon -----
            item { SunMoonCard(w, loc?.lat ?: 34.12, loc?.lon ?: 72.47, u) }

            // ----- data source -----
            item { SourceCard(w, u) }
        }
    }
}

private fun shareText(place: String, w: WeatherData, u: Units): String {
    val c = w.current
    val ev = Analysis.nextRain(w, 24)
    val rain = if (ev == null) "No rain forecast in the next 24 h"
    else "Rain ${if (ev.ongoing) "now" else "from " + u.time(ev.start)} (${ev.intensity}, ${ev.maxPop ?: "--"}% chance, ${u.rain(ev.totalMm)})"
    return "$place: ${u.temp(c.temp)}${u.tempUnit().drop(1)}, ${Codes.text(c.code)}. Feels like ${u.temp(c.feels)}. " +
        "Humidity ${c.humidity ?: "--"}%, wind ${u.wind(c.wind)}. $rain. Data: Open-Meteo."
}

@Composable
private fun FreshnessBanner(w: WeatherData, error: String?, u: Units) {
    val mins = w.ageMinutes()
    val ageText = if (mins < 1) "just now" else if (mins < 60) "$mins min ago" else "${mins / 60} h ${mins % 60} min ago"
    if (error != null || w.isStale()) {
        GlassCard {
            Text(
                (if (w.isStale()) "OUTDATED DATA · " else "OFFLINE · ") + "last updated $ageText",
                color = Color(0xFFFFCC80), fontWeight = FontWeight.Bold, fontSize = 13.sp,
            )
            if (error != null) Text(error, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            Text("The app will refresh automatically when internet returns.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
    }
}

@Composable
private fun CurrentCard(w: WeatherData, u: Units) {
    val c = w.current
    val today = w.days.getOrNull(w.todayIndex())
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Codes.icon(c.code, c.isDay), fontSize = 64.sp)
        Text(u.temp(c.temp), color = Color.White, fontSize = 88.sp, fontWeight = FontWeight.Light)
        Text(Codes.text(c.code), color = Color.White, fontSize = 20.sp)
        Text(
            "RealFeel ${u.temp(c.feels)}  ·  H ${u.temp(today?.tmax)}  L ${u.temp(today?.tmin)}",
            color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp,
        )
    }
}

@Composable
private fun RainCard(w: WeatherData, u: Units) {
    val next6 = w.upcoming(6)
    val maxPop = next6.mapNotNull { it.pop }.maxOrNull()
    val ev = Analysis.nextRain(w, 48)
    val r24 = Analysis.total(w, 24)
    val r72 = Analysis.total(w, 72)
    val unc = Analysis.uncertainty(w)
    val thunder = Analysis.thunderHours(w, 48)
    val hail = Analysis.hailHours(w, 72)
    val fog = Analysis.fogHours(w, 36)
    val snow24 = Analysis.snowTotalCm(w, 24)
    val snow72 = Analysis.snowTotalCm(w, 72)
    val fmt = DateTimeFormatter.ofPattern("EEE", Locale.US)
    val today = w.nowLocal().toLocalDate()

    GlassCard {
        SectionTitle("Rain outlook", Color.White)
        val headline = when {
            ev == null -> "No rain expected in the next 48 hours"
            ev.ongoing -> "Rain now · expected to ease by ${u.time(ev.end)}"
            else -> "Rain expected ${if (ev.start.toLocalDate() == today) "today" else fmt.format(ev.start)} at ${u.time(ev.start)}"
        }
        Text(headline, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))

        // Probability and amount are different things: show both, labelled.
        StatRow(
            Triple("Chance of rain (next 6 h)", if (maxPop != null) "$maxPop%" else "--", "probability, not amount"),
            Triple("Expected rainfall", if (ev != null) u.rain(ev.totalMm) else u.rain(0.0), if (ev != null) "this rain event" else "next 48 h"),
        )
        if (ev != null) {
            StatRow(
                Triple("Starts", (if (ev.ongoing) "Now" else u.time(ev.start)), null),
                Triple("Ends", u.time(ev.end), null),
                Triple("Intensity", ev.intensity, "peak ${u.rain(ev.peakMmPerHour)}/h"),
            )
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.2f), modifier = Modifier.padding(vertical = 6.dp))
        StatRow(
            Triple("Next 24 h", u.rain(r24), null),
            Triple("Next 3 days", u.rain(r72), null),
            Triple("7-day total", u.rain(Analysis.dailyRain(w, 7).sumOf { it.precipSum }), null),
        )
        if (unc != null) Text(unc.text, color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)

        Spacer(Modifier.height(8.dp))
        Text("Hourly rain, next 24 h", color = Color.White, fontSize = 13.sp)
        val h24 = w.upcoming(24)
        RainChart(
            h24.map { u.rainValue(it.precip) }, h24.map { it.pop }, h24.map { u.hourLabel(it.time) },
            u.rainUnit(), textColor = Color.White,
        )

        Spacer(Modifier.height(8.dp))
        HourTable(w.upcoming(8), u)

        HorizontalDivider(color = Color.White.copy(alpha = 0.2f), modifier = Modifier.padding(vertical = 8.dp))
        Text(
            if (thunder.isEmpty()) "Thunderstorms: none flagged in the next 48 h"
            else "Thunderstorms: flagged from ${u.time(thunder.first().time)} (${thunder.size} h in next 48 h; from model weather code/CAPE, not a % probability)",
            color = Color.White, fontSize = 13.sp,
        )
        Text(
            if (hail.isEmpty()) "Hail: none flagged (the model only flags hail inside some thunderstorms)"
            else "Hail possible around ${u.time(hail.first().time)}",
            color = Color.White, fontSize = 13.sp,
        )
        Text(
            if (snow72 < 0.1) "Snow: none forecast" else "Snow: ${String.format(Locale.US, "%.1f", snow24)} cm in 24 h, ${String.format(Locale.US, "%.1f", snow72)} cm in 72 h",
            color = Color.White, fontSize = 13.sp,
        )
        Text(
            if (fog.isEmpty()) "Fog / low visibility: none forecast in the next 36 h"
            else "Fog: visibility under 1 km for ${fog.size} h, from ${u.time(fog.first().time)}",
            color = Color.White, fontSize = 13.sp,
        )
        Text(
            "Hourly resolution: exact minute of rain onset is not available from the model.",
            color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp,
        )
    }
}

@Composable
fun HourTable(hours: List<com.gadoon.pakweather.domain.Hour>, u: Units, color: Color = Color.White) {
    Row(Modifier.fillMaxWidth()) {
        listOf("Time", "Temp", "Rain chance", "Expected").forEach {
            Text(it, Modifier.weight(1f), color = color.copy(alpha = 0.7f), fontSize = 12.sp)
        }
    }
    hours.forEach { h ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text(u.hourLabel(h.time), Modifier.weight(1f), color = color, fontSize = 14.sp)
            Text("${Codes.icon(h.code, true)} ${u.temp(h.temp)}", Modifier.weight(1f), color = color, fontSize = 14.sp)
            Text(h.pop?.let { "$it%" } ?: "--", Modifier.weight(1f), color = color, fontSize = 14.sp)
            Text(u.rain(h.precip), Modifier.weight(1f), color = color, fontSize = 14.sp)
        }
    }
}

@Composable
private fun AlertsCard(alerts: List<Alert>) {
    GlassCard {
        SectionTitle("Weather alerts", Color.White)
        if (alerts.isEmpty()) {
            Text("No alerts triggered by the current forecast.", color = Color.White)
        } else alerts.forEach { a ->
            val tint = when (a.severity) { 3 -> Color(0xFFFF8A80); 2 -> Color(0xFFFFCC80); else -> Color(0xFFFFF59D) }
            Text("● ${a.title}", color = tint, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(a.detail, color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        Text(
            "Alerts are computed on your phone from forecast-model data. They are not official PMD/NDMA/PDMA warnings; " +
                "always follow official advisories.",
            color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp,
        )
    }
}

@Composable
private fun LocalWatchCard(vm: AppViewModel, s: SettingsData, u: Units) {
    val allLocs by vm.locations.collectAsState()
    val locs = allLocs.filter { it.name in Presets.watchNames }
    if (locs.isEmpty()) return
    GlassCard {
        SectionTitle("Swabi · Topi · Amazai watch", Color.White)
        Text("Each place is requested with its own coordinates.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        Spacer(Modifier.height(6.dp))
        locs.forEach { l ->
            val d = vm.allWeather[l.id]
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                if (d == null) {
                    Text("${l.name}: no data yet", color = Color.White)
                } else {
                    val r6 = d.upcoming(6)
                    val ev = Analysis.nextRain(d, 24)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${Codes.icon(d.current.code, d.current.isDay)} ${l.name}", color = Color.White, fontWeight = FontWeight.Bold)
                        Text("${u.temp(d.current.temp)}${u.tempUnit().drop(1)}", color = Color.White)
                    }
                    Text(
                        "Rain chance 6 h: ${r6.mapNotNull { it.pop }.maxOrNull() ?: "--"}% · expected 6 h: ${u.rain(r6.sumOf { it.precip })} · 24 h: ${u.rain(Analysis.total(d, 24))}" +
                            if (ev != null) " · rain ${if (ev.ongoing) "now" else "from " + u.time(ev.start)}" else "",
                        color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp,
                    )
                    val al = Analysis.alerts(d, s.hotThreshold, s.coldThreshold, s.rainThreshold).filter { it.severity >= 2 }
                    al.forEach { Text("⚠ ${it.title}", color = Color(0xFFFFCC80), fontSize = 12.sp) }
                    if (d.elevation != null) Text("Elevation used by model: ${d.elevation.toInt()} m", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp)
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
        }
        Text(
            "Weather-model grids are several km wide, so places only a few km apart can show very similar values. " +
                "Differences come from each place's coordinates and elevation.",
            color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun DetailsCard(w: WeatherData, u: Units) {
    val c = w.current
    val h = w.upcoming(1).firstOrNull()
    val aq = w.aq
    val uv = h?.uv
    GlassCard {
        SectionTitle("Details", Color.White)
        StatRow(
            Triple("Humidity", c.humidity?.let { "$it%" } ?: "--", null),
            Triple("Wind", u.wind(c.wind), "${Units.compass(c.windDir)} · gusts ${u.wind(c.gust)}"),
            Triple("Pressure", u.pressure(c.pressure), null),
        )
        StatRow(
            Triple("Visibility", u.visibility(h?.vis), null),
            Triple("UV index", uv?.let { String.format(Locale.US, "%.1f", it) } ?: "--", Units.uvLabel(uv)),
            Triple("Dew point", u.temp(h?.dew), null),
        )
        StatRow(
            Triple("Cloud cover", c.cloud?.let { "$it%" } ?: "--", null),
            Triple("AQI (US)", aq?.usAqi?.toString() ?: "--", Units.aqiLabel(aq?.usAqi)),
            Triple("", "", null),
        )
        StatRow(
            Triple("PM2.5", aq?.pm25?.let { String.format(Locale.US, "%.0f µg/m³", it) } ?: "--", null),
            Triple("PM10", aq?.pm10?.let { String.format(Locale.US, "%.0f µg/m³", it) } ?: "--", null),
            Triple("Dust", aq?.dust?.let { String.format(Locale.US, "%.0f µg/m³", it) } ?: "--", null),
        )
        Text(
            "Air quality is modelled (Open-Meteo / CAMS), not measured by a ground sensor.",
            color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp,
        )
    }
}

@Composable
private fun SunMoonCard(w: WeatherData, lat: Double, lon: Double, u: Units) {
    val today = w.days.getOrNull(w.todayIndex())
    val date = w.nowLocal().toLocalDate()
    val moon = Moon.forDay(date, lat, lon, w.utcOffsetSec)
    GlassCard {
        SectionTitle("Sun & moon", Color.White)
        StatRow(
            Triple("Sunrise", u.time(today?.sunrise), null),
            Triple("Sunset", u.time(today?.sunset), null),
            Triple("Moon phase", "${moon.emoji} ${moon.phaseName}", "${moon.illumination}% lit"),
        )
        StatRow(
            Triple("Moonrise", u.time(moon.rise), null),
            Triple("Moonset", u.time(moon.set), null),
            Triple("", "", null),
        )
        Text(
            "Moon data is calculated on the device (astronomical formula, accuracy a few minutes). Sun times come from the provider.",
            color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp,
        )
    }
}

@Composable
private fun SourceCard(w: WeatherData, u: Units) {
    val mins = w.ageMinutes()
    val fmt = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.US)
    val fetched = java.time.LocalDateTime.ofEpochSecond(w.fetchedAt / 1000 + w.utcOffsetSec, 0, java.time.ZoneOffset.UTC)
    GlassCard {
        SectionTitle("Data source", Color.White)
        Text("Provider: Open-Meteo (forecast, air quality, archive). Forecast = Open-Meteo best-match model blend.", color = Color.White, fontSize = 13.sp)
        Text("Rain uncertainty: ECMWF IFS, NOAA GFS and DWD ICON compared. Radar: RainViewer.", color = Color.White, fontSize = 13.sp)
        Text("Last updated: ${fmt.format(fetched)} (${if (mins < 60) "$mins min" else "${mins / 60} h"} ago) · ${if (w.isStale()) "OUTDATED" else if (mins > 90) "ageing" else "fresh"}", color = Color.White, fontSize = 13.sp)
        w.generationMs?.let { Text("Provider compute time: ${it.toInt()} ms. Forecast issue time is not published by the API.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp) }
        Text("PMD (Pakistan Meteorological Department) has no public data API, so its warnings are not included.", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
    }
}
