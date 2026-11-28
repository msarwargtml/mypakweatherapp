package com.gadoon.pakweather.data

import android.content.Context
import com.gadoon.pakweather.domain.Climate
import com.gadoon.pakweather.domain.ClimateParser
import com.gadoon.pakweather.domain.WeatherData
import com.gadoon.pakweather.domain.WeatherParser
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

data class GeoResult(val name: String, val region: String, val lat: Double, val lon: Double, val elevation: Double?)

/**
 * Preset places. Coordinates are public-reference town/village centres (Wikipedia / GeoNames).
 * Each one is requested from the weather provider with ITS OWN coordinates.
 * Open-Meteo model grids are ~2–11 km, so places only a few km apart (Topi / Amazai) can share
 * grid cells; the provider still downscales temperature for each location's elevation.
 */
object Presets {
    data class P(val name: String, val region: String, val lat: Double, val lon: Double)

    val swabiArea = listOf(
        P("Swabi", "Swabi, Khyber Pakhtunkhwa", 34.1202, 72.4702),
        P("Topi", "Swabi, Khyber Pakhtunkhwa", 34.0703, 72.6215),
        P("Amazai", "Gadoon, Swabi, Khyber Pakhtunkhwa", 34.1167, 72.6833),
        P("Zaida", "Swabi, Khyber Pakhtunkhwa", 34.0667, 72.4667),
        P("Lahor", "Swabi, Khyber Pakhtunkhwa", 34.0485, 72.3656),
        P("Marghuz", "Swabi, Khyber Pakhtunkhwa", 34.0682, 72.5308),
        P("Gadoon Amazai Industrial Estate", "Gadoon, Swabi, Khyber Pakhtunkhwa", 34.1240, 72.6677),
        P("Shewa", "Swabi, Khyber Pakhtunkhwa", 34.2333, 72.3500),
        P("Yar Hussain", "Swabi, Khyber Pakhtunkhwa", 34.1708, 72.2708),
    )

    val others = listOf(
        P("Mardan", "Khyber Pakhtunkhwa", 34.1989, 72.0231),
        P("Nowshera", "Khyber Pakhtunkhwa", 34.0153, 71.9747),
        P("Peshawar", "Khyber Pakhtunkhwa", 34.0151, 71.5249),
        P("Abbottabad", "Khyber Pakhtunkhwa", 34.1688, 73.2215),
        P("Haripur", "Khyber Pakhtunkhwa", 33.9946, 72.9334),
        P("Mansehra", "Khyber Pakhtunkhwa", 34.3333, 73.2000),
        P("Buner (Daggar)", "Khyber Pakhtunkhwa", 34.5100, 72.4850),
        P("Malakand", "Khyber Pakhtunkhwa", 34.5656, 71.9306),
        P("Charsadda", "Khyber Pakhtunkhwa", 34.1453, 71.7308),
        P("Kohat", "Khyber Pakhtunkhwa", 33.5869, 71.4414),
        P("Mingora (Swat)", "Khyber Pakhtunkhwa", 34.7717, 72.3600),
        P("Islamabad", "Islamabad Capital Territory", 33.6844, 73.0479),
        P("Rawalpindi", "Punjab", 33.5651, 73.0169),
    )

    val all = swabiArea + others

    /** The three places that get dedicated local-watch treatment. */
    val watchNames = setOf("Swabi", "Topi", "Amazai")
}

class WeatherRepository(ctx: Context) {
    private val dao = AppDb.get(ctx).dao()
    private val api = Net.api

    val locations: Flow<List<SavedLocation>> = dao.observeLocations()

    suspend fun allLocations() = dao.allLocations()
    suspend fun location(id: Long) = dao.location(id)

    suspend fun seedIfEmpty(): Long? {
        if (dao.locationCount() > 0) return null
        var first: Long? = null
        Presets.all.forEachIndexed { i, p ->
            val id = dao.insertLocation(
                SavedLocation(
                    name = p.name, region = p.region, lat = p.lat, lon = p.lon,
                    notify = p.name in Presets.watchNames, sortOrder = i,
                )
            )
            if (p.name == "Swabi") first = id
        }
        return first
    }

    suspend fun addLocation(g: GeoResult): Long {
        val existing = dao.allLocations().firstOrNull {
            Math.abs(it.lat - g.lat) < 0.005 && Math.abs(it.lon - g.lon) < 0.005
        }
        if (existing != null) return existing.id
        return dao.insertLocation(
            SavedLocation(name = g.name, region = g.region, lat = g.lat, lon = g.lon, sortOrder = dao.maxOrder() + 1)
        )
    }

    suspend fun addGps(lat: Double, lon: Double): Long {
        val existing = dao.allLocations().firstOrNull { it.isGps }
        if (existing != null) {
            dao.updateLocation(existing.copy(lat = lat, lon = lon))
            dao.deleteCacheFor(existing.id)
            return existing.id
        }
        return dao.insertLocation(
            SavedLocation(
                name = "My location", region = String.format("%.3f, %.3f", lat, lon),
                lat = lat, lon = lon, isGps = true, sortOrder = -1,
            )
        )
    }

    suspend fun setNotify(l: SavedLocation, on: Boolean) = dao.updateLocation(l.copy(notify = on))

    suspend fun delete(id: Long) {
        dao.deleteCacheFor(id)
        dao.deleteLocation(id)
    }

    suspend fun search(query: String): List<GeoResult> {
        val j = api.get(
            Net.GEO_URL,
            mapOf("name" to query, "count" to "15", "language" to "en", "format" to "json", "countryCode" to "PK")
        )
        if (!j.has("results")) return emptyList()
        return j.getAsJsonArray("results").map { e ->
            val o = e.asJsonObject
            fun s(k: String) = if (o.has(k) && !o.get(k).isJsonNull) o.get(k).asString else null
            GeoResult(
                s("name") ?: "?",
                listOfNotNull(s("admin3"), s("admin2"), s("admin1")).distinct().joinToString(", "),
                o.get("latitude").asDouble, o.get("longitude").asDouble,
                if (o.has("elevation") && !o.get("elevation").isJsonNull) o.get("elevation").asDouble else null,
            )
        }
    }

    // ------------------------------- weather -------------------------------

    private val forecastParams = mapOf(
        "current" to "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,rain,showers,snowfall,weather_code,cloud_cover,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m",
        "hourly" to "temperature_2m,relative_humidity_2m,dew_point_2m,apparent_temperature,precipitation_probability,precipitation,snowfall,weather_code,pressure_msl,cloud_cover,visibility,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,cape,soil_temperature_6cm,soil_moisture_0_to_7cm",
        "daily" to "weather_code,temperature_2m_max,temperature_2m_min,apparent_temperature_max,apparent_temperature_min,sunrise,sunset,uv_index_max,precipitation_sum,precipitation_hours,precipitation_probability_max,snowfall_sum,wind_speed_10m_max,wind_gusts_10m_max,wind_direction_10m_dominant,et0_fao_evapotranspiration",
        "timezone" to "auto",
        "forecast_days" to "16",
    )

    private fun put(loc: SavedLocation, kind: String, j: JsonObject) =
        CacheEntry(loc.id, kind, j.toString(), System.currentTimeMillis())

    /** Downloads fresh data and stores it. Throws on failure (callers fall back to the cache). */
    suspend fun refresh(loc: SavedLocation): WeatherData = coroutineScope {
        val pos = mapOf("latitude" to loc.lat.toString(), "longitude" to loc.lon.toString())
        val fc = async { api.get(Net.FORECAST_URL, pos + forecastParams) }
        val air = async {
            runCatching {
                api.get(
                    Net.AIR_URL,
                    pos + mapOf(
                        "current" to "us_aqi,pm10,pm2_5,dust",
                        "hourly" to "dust",
                        "forecast_days" to "4",
                        "timezone" to "auto",
                    )
                )
            }.getOrNull()
        }
        val models = async {
            runCatching {
                api.get(
                    Net.FORECAST_URL,
                    pos + mapOf(
                        "hourly" to "precipitation",
                        "models" to "ecmwf_ifs025,gfs_seamless,icon_seamless",
                        "forecast_days" to "7",
                        "timezone" to "auto",
                    )
                )
            }.getOrNull()
        }
        val f = fc.await()
        if (!f.has("hourly")) throw IllegalStateException("Provider returned no forecast data")
        val a = air.await()
        val m = models.await()
        dao.putCache(put(loc, "forecast", f))
        if (a != null) dao.putCache(put(loc, "air", a))
        if (m != null) dao.putCache(put(loc, "models", m))
        val now = System.currentTimeMillis()
        WeatherParser.parse(f, a, m, now)
    }

    /** Last stored forecast (works offline). */
    suspend fun cached(loc: SavedLocation): WeatherData? {
        val f = dao.cache(loc.id, "forecast") ?: return null
        return try {
            val a = dao.cache(loc.id, "air")?.let { JsonParser.parseString(it.json).asJsonObject }
            val m = dao.cache(loc.id, "models")?.let { JsonParser.parseString(it.json).asJsonObject }
            WeatherParser.parse(JsonParser.parseString(f.json).asJsonObject, a, m, f.fetchedAt)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun cachedClimate(loc: SavedLocation): Climate? {
        val c = dao.cache(loc.id, "climate") ?: return null
        return runCatching { ClimateParser.parse(JsonParser.parseString(c.json).asJsonObject) }.getOrNull()
    }

    /** History + climate normals from the ERA5 archive, refreshed at most once a day. */
    suspend fun climate(loc: SavedLocation, force: Boolean = false): Climate? {
        val cached = dao.cache(loc.id, "climate")
        if (!force && cached != null && System.currentTimeMillis() - cached.fetchedAt < 24 * 3600 * 1000L) {
            return cachedClimate(loc)
        }
        return try {
            val end = LocalDate.now().minusDays(7)
            val start = LocalDate.of(end.year - 5, 1, 1)
            val j = api.get(
                Net.ARCHIVE_URL,
                mapOf(
                    "latitude" to loc.lat.toString(), "longitude" to loc.lon.toString(),
                    "start_date" to start.toString(), "end_date" to end.toString(),
                    "daily" to "temperature_2m_max,temperature_2m_min,precipitation_sum",
                    "timezone" to "auto",
                )
            )
            dao.putCache(put(loc, "climate", j))
            ClimateParser.parse(j)
        } catch (e: Exception) {
            cachedClimate(loc)
        }
    }
}
