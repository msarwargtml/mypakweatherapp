package com.gadoon.pakweather.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gadoon.pakweather.data.Presets
import com.gadoon.pakweather.data.SettingsData
import com.gadoon.pakweather.domain.AlertType
import com.gadoon.pakweather.domain.Analysis
import com.gadoon.pakweather.domain.Climate
import com.gadoon.pakweather.domain.Codes
import com.gadoon.pakweather.domain.Day
import com.gadoon.pakweather.domain.Units
import com.gadoon.pakweather.domain.WeatherData
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val TABS = listOf("Hourly", "Daily", "Weekly", "Charts", "Pakistan", "Climate")

@Composable
fun ForecastScreen(vm: AppViewModel, s: SettingsData) {
    val w = vm.weather
    val u = Units(s)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text(
            (vm.selected?.name ?: "Forecast") + " · forecast",
            fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp),
        )
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
            TABS.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
        }
        if (w == null) {
            Text(vm.error ?: "Loading…", Modifier.padding(16.dp))
            return@Column
        }
        if (vm.error != null || w.isStale()) {
            Text(
                (if (w.isStale()) "Outdated forecast. " else "Offline. ") + "Last updated ${w.ageMinutes() / 60} h ${w.ageMinutes() % 60} min ago.",
                color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(16.dp, 6.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> HourlyTab(w, u)
                1 -> DailyTab(w, u)
                2 -> WeeklyTab(w, u)
                3 -> ChartsTab(w, vm.climate, u)
                4 -> PakistanTab(vm, w, s, u)
                else -> ClimateTab(w, vm.climate, u)
            }
        }
    }
}

@Composable
private fun HourlyTab(w: WeatherData, u: Units) {
    val hours = w.upcoming(72)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        item {
            Row(Modifier.fillMaxWidth()) {
                listOf("Time", "Temp", "Rain %", "Rain", "Wind").forEach {
                    Text(it, Modifier.weight(1f), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
        }
        val withHeader = hours.mapIndexed { i, h -> h to (i == 0 || hours[i - 1].time.toLocalDate() != h.time.toLocalDate()) }
        items(withHeader) { (h, header) ->
            if (header) {
                Text(
                    h.time.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.US) + " " + h.time.dayOfMonth,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(u.hourLabel(h.time), Modifier.weight(1f))
                Text("${Codes.icon(h.code, h.time.hour in 6..18)} ${u.temp(h.temp)}", Modifier.weight(1f))
                Text(h.pop?.let { "$it%" } ?: "--", Modifier.weight(1f))
                Text(u.rain(h.precip), Modifier.weight(1f))
                Text(u.wind(h.wind), Modifier.weight(1f), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun DailyTab(w: WeatherData, u: Units) {
    val days = w.days.drop(w.todayIndex()).take(14)
    val today = w.nowLocal().toLocalDate()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        item {
            Text(
                "${days.size}-day forecast (the provider supports up to 16 days; accuracy falls after about day 7).",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        items(days) { d ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Row(Modifier.padding(12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Column(Modifier.weight(1.3f)) {
                        Text(u.dayLabel(d.date, today), fontWeight = FontWeight.Bold)
                        Text(Codes.text(d.code), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(Codes.icon(d.code), fontSize = 26.sp, modifier = Modifier.padding(horizontal = 8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${u.temp(d.tmax)} / ${u.temp(d.tmin)}", fontWeight = FontWeight.Medium)
                        Text("Wind ${u.wind(d.windMax)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("${d.popMax?.let { "$it%" } ?: "--"} chance")
                        Text(u.rain(d.precipSum), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyTab(w: WeatherData, u: Units) {
    val all = w.days.drop(w.todayIndex())
    val weeks = listOf("Next 7 days" to all.take(7), "Days 8–14" to all.drop(7).take(7))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        weeks.forEach { (title, ds) ->
            if (ds.isEmpty()) return@forEach
            val wet = ds.maxByOrNull { it.precipSum }
            val hot = ds.maxByOrNull { it.tmax ?: -99.0 }
            val cold = ds.minByOrNull { it.tmin ?: 99.0 }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("${ds.first().date.format(DateTimeFormatter.ofPattern("d MMM", Locale.US))} – ${ds.last().date.format(DateTimeFormatter.ofPattern("d MMM", Locale.US))}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text("Average high ${u.temp(ds.mapNotNull { it.tmax }.average().takeIf { !it.isNaN() })} · average low ${u.temp(ds.mapNotNull { it.tmin }.average().takeIf { !it.isNaN() })}")
                    Text("Warmest day: ${hot?.let { u.dayLabel(it.date, w.nowLocal().toLocalDate()) + " " + u.temp(it.tmax) } ?: "--"} · coolest night: ${cold?.let { u.temp(it.tmin) } ?: "--"}")
                    Text("Total rainfall: ${u.rain(ds.sumOf { it.precipSum })} over ${ds.count { it.precipSum >= 1.0 }} wet day(s)")
                    if (wet != null && wet.precipSum >= 1.0) Text("Wettest day: ${u.dayLabel(wet.date, w.nowLocal().toLocalDate())} (${u.rain(wet.precipSum)}, up to ${wet.popMax ?: "--"}% chance)")
                    val snow = ds.sumOf { it.snowSum }
                    if (snow >= 0.1) Text("Snowfall: ${String.format(Locale.US, "%.1f", snow)} cm")
                    Spacer(Modifier.height(8.dp))
                    BarChart(ds.map { u.rainValue(it.precipSum) }, ds.map { it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US) }, u.rainUnit() + " per day", Color(0xFF42A5F5))
                }
            }
        }
        Text("Rainfall far ahead is a model outlook with growing uncertainty: treat days 8–14 as a trend.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ChartsTab(w: WeatherData, climate: Climate?, u: Units) {
    var range by rememberSaveable { mutableIntStateOf(1) }
    val hoursN = listOf(24, 72, 168)[range]
    val hrs = w.upcoming(hoursN)
    val labels = hrs.map { if (hoursN > 24) it.time.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.US) + " " + u.hourLabel(it.time) else u.hourLabel(it.time) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("24 h", "3 days", "7 days").forEachIndexed { i, t -> FilterChip(selected = range == i, onClick = { range = i }, label = { Text(t) }) }
        }
        ChartBlock("Temperature (${u.tempUnit()})") { LineChart(hrs.map { it.temp?.let(u::tempValue) }, labels, u.tempUnit(), Color(0xFFEF6C00)) }
        ChartBlock("Rainfall: bars = expected amount, line = chance of rain") {
            RainChart(hrs.map { u.rainValue(it.precip) }, hrs.map { it.pop }, labels, u.rainUnit())
        }
        ChartBlock("Wind speed (${u.windUnit()})") { LineChart(hrs.map { it.wind?.let(u::windValue) }, labels, u.windUnit(), Color(0xFF26A69A)) }
        ChartBlock("Humidity (%)") { LineChart(hrs.map { it.humidity?.toDouble() }, labels, "%", Color(0xFF5C6BC0)) }
        val days = w.days.drop(w.todayIndex()).take(14)
        val dl = days.map { it.date.dayOfMonth.toString() + " " + it.date.month.getDisplayName(TextStyle.SHORT, Locale.US) }
        ChartBlock("14-day rainfall (${u.rainUnit()}/day)") { BarChart(days.map { u.rainValue(it.precipSum) }, dl, u.rainUnit(), Color(0xFF42A5F5)) }
        ChartBlock("14-day high temperature (${u.tempUnit()})") { LineChart(days.map { it.tmax?.let(u::tempValue) }, dl, u.tempUnit(), Color(0xFFD84315)) }
        val rec = climate?.recent
        if (rec != null && rec.isNotEmpty()) {
            val rl = rec.map { it.date.dayOfMonth.toString() + " " + it.date.month.getDisplayName(TextStyle.SHORT, Locale.US) }
            ChartBlock("History: last 30 days to ${rec.last().date} (ERA5 archive) – rainfall") { BarChart(rec.map { u.rainValue(it.rain ?: 0.0) }, rl, u.rainUnit(), Color(0xFF1E88E5)) }
            ChartBlock("History: high temperature (${u.tempUnit()})") { LineChart(rec.map { it.tmax?.let(u::tempValue) }, rl, u.tempUnit(), Color(0xFFBF360C)) }
        } else Text("History loads when internet is available.", fontSize = 12.sp)
    }
}

@Composable
private fun ChartBlock(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
            content()
        }
    }
}

@Composable
private fun PakistanTab(vm: AppViewModel, w: WeatherData, s: SettingsData, u: Units) {
    val alerts = Analysis.alerts(w, s.hotThreshold, s.coldThreshold, s.rainThreshold)
    val month = w.nowLocal().monthValue
    val season = when (month) {
        in 7..9 -> "Monsoon season (typically July to September)"
        6 -> "Pre-monsoon: heat and thunderstorm season"
        in 4..5 -> "Pre-monsoon: rising heat, dust and thunderstorms"
        10, 11 -> "Post-monsoon: dry, fog begins late in the season"
        else -> "Winter: western disturbances bring rain and mountain snow; fog and cold waves possible"
    }
    val days = w.days.drop(w.todayIndex())
    val r7 = days.take(7).sumOf { it.precipSum }
    val r14 = days.take(14).sumOf { it.precipSum }
    val snow7 = days.take(7).sumOf { it.snowSum }
    val et07 = days.take(7).mapNotNull { it.et0 }.sum()
    val now = w.upcoming(1).firstOrNull()
    val spray = Analysis.sprayWindows(w)
    val frost = Analysis.frostHours(w)
    val relevant = setOf(AlertType.WESTERN_DISTURBANCE, AlertType.MONSOON, AlertType.HEAT, AlertType.COLD, AlertType.FOG, AlertType.DUST, AlertType.THUNDER, AlertType.HAIL, AlertType.FLOOD, AlertType.SNOW)
    val allLocs by vm.locations.collectAsState()
    val local = allLocs.filter { it.name in Presets.watchNames }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PCard("Season") { Text(season) }
        PCard("Active alerts for ${vm.selected?.name ?: ""}") {
            val list = alerts.filter { it.type in relevant }
            if (list.isEmpty()) Text("Nothing triggered: no heatwave, cold wave, fog, dust, thunderstorm, flood or snow signals in the forecast.")
            list.forEach { Text("● ${it.title}", fontWeight = FontWeight.Bold); Text(it.detail, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp)) }
            Text("Heuristic, model-derived. Not official PMD/NDMA warnings.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PCard("Monsoon / rainfall outlook") {
            Text("7 days: ${u.rain(r7)} · 14 days: ${u.rain(r14)}")
            val wettest = days.take(14).maxByOrNull { it.precipSum }
            if (wettest != null && wettest.precipSum >= 1) Text("Wettest day: ${wettest.date} (${u.rain(wettest.precipSum)})")
            if (month in 6..9) Text("Monsoon months: heavy spells can cause urban and flash flooding in KP.", fontSize = 12.sp)
        }
        PCard("Winter rain & snow") {
            Text("Snowfall next 7 days at this location: ${String.format(Locale.US, "%.1f", snow7)} cm")
            Text("Western disturbance signal: " + (alerts.firstOrNull { it.type == AlertType.WESTERN_DISTURBANCE }?.detail ?: "none detected (heuristic: Nov–Apr, pressure fall, westerly wind, rain)"), fontSize = 13.sp)
        }
        PCard("Flood & river risk") {
            Text("Rain next 24 h: ${u.rain(Analysis.total(w, 24))} · 72 h: ${u.rain(Analysis.total(w, 72))}")
            Text(alerts.firstOrNull { it.type == AlertType.FLOOD }?.title ?: "No heavy-rain flood signal in the forecast.", fontWeight = FontWeight.Medium)
            Text("River and flash-flood warnings from FFD/WAPDA/PDMA have no reliable public API, so they are NOT included. This risk is based only on forecast rainfall. Follow official advisories.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PCard("Agriculture") {
            Text("Soil temperature (6 cm): ${u.temp(now?.soilT)} · soil moisture (0–7 cm): ${now?.soilM?.let { String.format(Locale.US, "%.0f%%", it * 100) } ?: "--"}")
            Text("Reference evapotranspiration (ET₀) next 7 days: ${u.rain(et07)} · rain ${u.rain(r7)} → water balance ${u.rain(r7 - et07)}")
            Text(if (frost.isEmpty()) "Frost: none forecast in 72 h" else "Frost risk: ${frost.size} h at or below 0°C from ${u.time(frost.first().time)} (protect crops)")
            Text(if (spray.isEmpty()) "Spray window (wind ≤ 15 km/h, dry): none in the next 48 h" else "Spray window (wind ≤ 15 km/h, dry): ${spray.size} h in the next 48 h, first at ${u.time(spray.first().time)}")
            Text("Model values on a ~10 km grid; verify with local field conditions.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        PCard("Swabi · Topi · Amazai alerts") {
            local.forEach { l ->
                val d = vm.allWeather[l.id]
                Text(l.name, fontWeight = FontWeight.Bold)
                if (d == null) Text("No data yet", fontSize = 13.sp) else {
                    val a = Analysis.alerts(d, s.hotThreshold, s.coldThreshold, s.rainThreshold).filter { it.type in relevant || it.type == AlertType.RAIN_SOON || it.type == AlertType.HEAVY_RAIN }
                    if (a.isEmpty()) Text("No alerts", fontSize = 13.sp)
                    a.forEach { Text("● ${it.title}: ${it.detail}", fontSize = 13.sp) }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun PCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            content()
        }
    }
}

@Composable
private fun ClimateTab(w: WeatherData, c: Climate?, u: Units) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (c == null || c.monthly.isEmpty()) {
            Text("Climate data (ERA5 archive) loads when internet is available.")
            return@Column
        }
        val month = w.nowLocal().monthValue
        val m = c.monthly.firstOrNull { it.month == month }
        val days = w.days.drop(w.todayIndex()).take(14)
        PCard("This month vs normal") {
            if (m != null) {
                Text("Normal for ${java.time.Month.of(month).getDisplayName(TextStyle.FULL, Locale.US)}: high ${u.temp(m.avgMax)}, low ${u.temp(m.avgMin)}, rainfall ${u.rain(m.avgRainMm)} over about ${m.avgRainyDays.toInt()} wet days")
                Text("Next 14 days forecast: average high ${u.temp(days.mapNotNull { it.tmax }.average().takeIf { !it.isNaN() })}, rain ${u.rain(days.sumOf { it.precipSum })}")
                val avgHi = days.mapNotNull { it.tmax }.average()
                if (!avgHi.isNaN()) Text("Highs run ${String.format(Locale.US, "%+.1f", u.tempValue(avgHi) - u.tempValue(m.avgMax))}${u.tempUnit()} versus the ${c.fromYear}–${c.toDate.year} average.")
            }
            Text("This is a climatology comparison, not a seasonal forecast: reliable monthly weather forecasts are not available from this data source.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val names = (1..12).map { java.time.Month.of(it).getDisplayName(TextStyle.SHORT, Locale.US) }
        val byM = (1..12).map { mo -> c.monthly.firstOrNull { it.month == mo } }
        ChartBlock("Seasonal temperature trend: average monthly high (${u.tempUnit()})") { LineChart(byM.map { it?.avgMax?.let(u::tempValue) }, names, u.tempUnit(), Color(0xFFE64A19)) }
        ChartBlock("Average monthly low (${u.tempUnit()})") { LineChart(byM.map { it?.avgMin?.let(u::tempValue) }, names, u.tempUnit(), Color(0xFF1976D2)) }
        ChartBlock("Average monthly rainfall (${u.rainUnit()})") { BarChart(byM.map { u.rainValue(it?.avgRainMm ?: 0.0) }, names, u.rainUnit(), Color(0xFF42A5F5)) }
        Text("Source: Open-Meteo ERA5 reanalysis archive, ${c.fromYear} to ${c.toDate} (about 9 km grid, modelled rather than station readings).", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
