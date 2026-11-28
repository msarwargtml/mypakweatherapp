import com.gadoon.pakweather.data.SettingsData
import com.gadoon.pakweather.domain.*
import com.google.gson.JsonParser
import java.io.File
import java.time.LocalDate

var failed = 0
fun check(name: String, cond: Boolean, info: String = "") {
    println((if (cond) "PASS " else "FAIL ") + name + (if (info.isNotEmpty()) "  [$info]" else ""))
    if (!cond) failed++
}
fun j(f: String) = JsonParser.parseString(File(f).readText()).asJsonObject

fun main() {
    val w = WeatherParser.parse(j("forecast.json"), j("air.json"), j("models.json"), System.currentTimeMillis())
    check("hours parsed (16d*24)", w.hours.size == 384, "${w.hours.size}")
    check("days parsed", w.days.size == 16)
    check("current temp", w.current.temp == 22.4 && w.current.code == 2)
    check("null pop preserved (not invented)", w.hours.any { it.pop == null })
    val si = w.startIndex()
    check("startIndex is current/next hour", !w.hours[si].time.isBefore(w.nowLocal().withMinute(0).withSecond(0).withNano(0)) && (si == 0 || w.hours[si - 1].time.isBefore(w.nowLocal().withMinute(0).withSecond(0).withNano(0))), "${w.hours[si].time} now=${w.nowLocal()}")

    val ev = Analysis.nextRain(w, 48)!!
    println("   event: start=${ev.start} end=${ev.end} total=${ev.totalMm} peak=${ev.peakMmPerHour} pop=${ev.maxPop} ${ev.intensity} ongoing=${ev.ongoing}")
    check("rain event starts 3h ahead", ev.start == w.hours[si + 3].time && !ev.ongoing)
    check("rain event ends after 4 wet hours", ev.end == w.hours[si + 7].time)
    check("event total 6.4 mm", Math.abs(ev.totalMm - 6.4) < 1e-9)
    check("peak 3.0 mm/h -> Moderate", ev.intensity == "Moderate" && ev.maxPop == 90)
    check("intensity classes", Analysis.intensity(0.0) == "None" && Analysis.intensity(1.0) == "Light" && Analysis.intensity(5.0) == "Moderate" && Analysis.intensity(8.0) == "Heavy")
    check("24h total includes thunder hour", Math.abs(Analysis.total(w, 24) - 6.4) < 1e-9, "${Analysis.total(w,24)}")
    check("72h total = 8.4", Math.abs(Analysis.total(w, 72) - 8.4) < 1e-9, "${Analysis.total(w,72)}")
    val unc = Analysis.uncertainty(w)
    println("   uncertainty: ${unc?.text}")
    check("uncertainty built from 3 models, null model handled", unc != null && unc.text.contains("ECMWF") && unc.text.contains("GFS"))
    check("thunder hours flagged", Analysis.thunderHours(w, 48).isNotEmpty())
    check("hail flagged (code 96)", Analysis.hailHours(w, 72).isNotEmpty())
    check("fog flagged (vis 300 m)", Analysis.fogHours(w, 36).size == 3)

    val alerts = Analysis.alerts(w, 40, 2, 60)
    alerts.forEach { println("   ALERT sev${it.severity} ${it.type}: ${it.title} - ${it.detail}") }
    val types = alerts.map { it.type }.toSet()
    check("fog alert", AlertType.FOG in types)
    check("thunder + hail alerts", AlertType.THUNDER in types && AlertType.HAIL in types)
    check("dust alert from AQ model", AlertType.DUST in types)
    check("no fabricated heat/flood/snow alert", AlertType.HEAT !in types && AlertType.FLOOD !in types && AlertType.SNOW !in types)
    check("no rain-soon alert (rain is 3 h away)", AlertType.RAIN_SOON !in types)

    // rain within the hour scenario
    val soon = w.copy(hours = w.hours.mapIndexed { i, h -> if (i == si) h.copy(precip = 1.5, pop = 85) else h })
    check("rain-soon alert fires when next hour is wet & above threshold", Analysis.alerts(soon, 40, 2, 60).any { it.type == AlertType.RAIN_SOON })
    check("rain-soon respects higher threshold", Analysis.alerts(soon, 40, 2, 90).none { it.type == AlertType.RAIN_SOON })
    val ongoing = Analysis.nextRain(soon, 24)!!
    check("ongoing rain detected", ongoing.ongoing)

    // heat alert scenario
    val hot = w.copy(days = w.days.mapIndexed { i, d -> if (i == w.todayIndex()) d.copy(tmax = 44.0, feelsMax = 48.0) else d })
    check("heat alert at 44C", Analysis.alerts(hot, 40, 2, 60).any { it.type == AlertType.HEAT })
    check("user-limit alert at 44C vs 40C", Analysis.alerts(hot, 40, 2, 60).any { it.type == AlertType.USER_HOT })
    val flood = w.copy(hours = w.hours.mapIndexed { i, h -> if (i in si..si + 5) h.copy(precip = 14.0) else h })
    check("flood alert for 84 mm/24h", Analysis.alerts(flood, 40, 2, 60).any { it.type == AlertType.FLOOD })
    check("heavy-rain alert for 14 mm/h", Analysis.alerts(flood, 40, 2, 60).any { it.type == AlertType.HEAVY_RAIN })

    // units
    val c = Units(SettingsData())
    val f = Units(SettingsData(fahrenheit = true, imperial = true, clock24 = true))
    check("temp C", c.temp(22.4) == "22°")
    check("temp F", f.temp(0.0) == "32°")
    check("wind mph", f.wind(100.0) == "62 mph" && c.wind(100.0) == "100 km/h")
    check("rain in/mm", c.rain(2.0) == "2.0 mm" && f.rain(25.4) == "1.00 in")
    check("compass", Units.compass(270) == "W" && Units.compass(0) == "N" && Units.compass(359) == "N")
    check("aqi label", Units.aqiLabel(87) == "Moderate")

    // moon
    val full = Moon.forDay(LocalDate.of(2024, 4, 24), 34.12, 72.47, 18000)
    val newm = Moon.forDay(LocalDate.of(2024, 4, 8), 34.12, 72.47, 18000)
    println("   2024-04-24 ${full.phaseName} ${full.illumination}% rise=${full.rise} set=${full.set}")
    println("   2024-04-08 ${newm.phaseName} ${newm.illumination}%")
    check("full moon 2024-04-24 ~100%", full.illumination >= 97 && full.phaseName == "Full Moon")
    check("new moon 2024-04-08 ~0%", newm.illumination <= 3 && newm.phaseName == "New Moon")
    check("full moon rises in the evening, sets in the morning", full.rise != null && full.rise!!.hour in 17..21 && (full.set == null || full.set!!.hour in 4..8), "${full.rise} / ${full.set}")
    val today = Moon.forDay(LocalDate.of(2026, 11, 28), 34.12, 72.47, 18000)
    println("   2026-11-28 ${today.phaseName} ${today.illumination}% rise=${today.rise} set=${today.set}")

    // climate
    val cl = ClimateParser.parse(j("archive.json"))!!
    check("climate: 12 months of normals", cl.monthly.size == 12, "${cl.monthly.size}")
    check("climate: July rain 3 mm x 31 days", Math.abs(cl.monthly.first { it.month == 7 }.avgRainMm - 93.0) < 1e-6, "${cl.monthly.first { it.month == 7 }.avgRainMm}")
    check("climate: null temperature handled", cl.recent.size == 30)

    println(if (failed == 0) "\nALL CHECKS PASSED" else "\n$failed CHECK(S) FAILED")
    System.exit(if (failed == 0) 0 else 1)
}
