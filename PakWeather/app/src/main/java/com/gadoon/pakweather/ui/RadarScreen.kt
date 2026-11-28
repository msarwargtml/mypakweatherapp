package com.gadoon.pakweather.ui

import android.content.Context
import android.graphics.Color as AColor
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gadoon.pakweather.BuildConfig
import com.gadoon.pakweather.data.Net
import com.gadoon.pakweather.data.Presets
import com.gadoon.pakweather.data.SettingsData
import com.gadoon.pakweather.domain.Codes
import com.gadoon.pakweather.domain.Units
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.TilesOverlay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private class Frame(val time: Long, val path: String)

private enum class Layer(val label: String, val needsKey: Boolean) {
    RADAR("Rain radar", false), SATELLITE("Satellite (IR)", false),
    CLOUDS("Clouds", true), TEMP("Temperature", true), WIND("Wind", true), PRECIP("Precipitation", true)
}

/** Tile source for any "{base}/{z}/{x}/{y}{suffix}" layer (RainViewer or OpenWeatherMap). */
private class OverlaySource(name: String, val base: String, val suffix: String, maxZoom: Int) :
    OnlineTileSourceBase(name, 0, maxZoom, 256, ".png", arrayOf(base)) {
    override fun getTileURLString(pMapTileIndex: Long): String =
        "$base/${MapTileIndex.getZoom(pMapTileIndex)}/${MapTileIndex.getX(pMapTileIndex)}/${MapTileIndex.getY(pMapTileIndex)}$suffix"
}

@Composable
fun RadarScreen(vm: AppViewModel, s: SettingsData) {
    val u = Units(s)
    var layer by remember { mutableStateOf(Layer.RADAR) }
    var host by remember { mutableStateOf<String?>(null) }
    var radar by remember { mutableStateOf<List<Frame>>(emptyList()) }
    var sat by remember { mutableStateOf<List<Frame>>(emptyList()) }
    var err by remember { mutableStateOf<String?>(null) }
    var frameIdx by remember { mutableFloatStateOf(0f) }
    val hasKey = BuildConfig.OWM_API_KEY.isNotBlank()

    LaunchedEffect(Unit) {
        try {
            val j = Net.api.get(Net.RAINVIEWER_URL)
            host = j.get("host").asString
            fun frames(o: com.google.gson.JsonObject?, key: String): List<Frame> =
                o?.takeIf { it.has(key) }?.getAsJsonArray(key)?.map {
                    val f = it.asJsonObject; Frame(f.get("time").asLong, f.get("path").asString)
                } ?: emptyList()
            val r = j.getAsJsonObject("radar")
            radar = frames(r, "past") + frames(r, "nowcast")
            val sj = if (j.has("satellite")) j.getAsJsonObject("satellite") else null
            sat = frames(sj, "infrared")
            frameIdx = (radar.size - 1).coerceAtLeast(0).toFloat()
            err = null
        } catch (e: Exception) {
            err = "Radar needs internet. Map tiles and frames are loaded live and are not cached for offline use."
        }
    }

    val frames = if (layer == Layer.SATELLITE) sat else radar
    val idx = frameIdx.toInt().coerceIn(0, (frames.size - 1).coerceAtLeast(0))
    val frame = frames.getOrNull(idx)
    val fmt = remember { SimpleDateFormat(if (s.clock24) "d MMM HH:mm" else "d MMM h:mm a", Locale.US) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Text("Weather map", fontSize = 20.sp, modifier = Modifier.padding(16.dp, 12.dp, 16.dp, 4.dp), fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
            Layer.values().forEach { l ->
                FilterChip(
                    selected = layer == l, onClick = { layer = l },
                    enabled = !l.needsKey || hasKey,
                    label = { Text(l.label) }, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        if (!hasKey) Text(
            "Clouds, temperature, wind and precipitation layers need a free OpenWeatherMap key: put OWM_API_KEY=… in local.properties and rebuild (see README). Radar and satellite work without a key.",
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
        )
        err?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp)) }

        val center = vm.selected?.let { GeoPoint(it.lat, it.lon) } ?: GeoPoint(34.12, 72.47)
        val allLocs by vm.locations.collectAsState()
        val markers = allLocs.filter { it.name in Presets.watchNames || it.id == vm.selectedId || it.isGps }
        val labels = markers.map { l ->
            val d = vm.allWeather[l.id]
            val t = if (d != null) "${Codes.icon(d.current.code, d.current.isDay)} ${u.temp(d.current.temp)}${u.tempUnit().drop(1)}, rain chance ${d.upcoming(6).mapNotNull { it.pop }.maxOrNull() ?: "--"}% (6 h)" else "no data"
            l.name to t
        }

        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                MapView(ctx).apply {
                    setTileSource(TileSourceFactory.MAPNIK)
                    setMultiTouchControls(true)
                    minZoomLevel = 4.0
                    maxZoomLevel = 12.0
                    controller.setZoom(8.0)
                    controller.setCenter(center)
                    setScrollableAreaLimitLatitude(40.0, 22.0, 0)
                    setScrollableAreaLimitLongitude(58.0, 79.0, 0)
                }
            },
            update = { map ->
                // Weather overlay (rebuilt only when the layer or frame changes)
                val key = "$layer|${frame?.path}|${markers.size}|${labels.hashCode()}|$host"
                if (map.tag != key) {
                    map.tag = key
                    map.overlays.clear()
                    val src = overlaySource(layer, host, frame)
                    if (src != null) {
                        val ov = TilesOverlay(MapTileProviderBasic(map.context, src), map.context)
                        ov.loadingBackgroundColor = AColor.TRANSPARENT
                        ov.loadingLineColor = AColor.TRANSPARENT
                        map.overlays.add(ov)
                    }
                    markers.forEachIndexed { i, l ->
                        map.overlays.add(Marker(map).apply {
                            position = GeoPoint(l.lat, l.lon)
                            title = labels[i].first
                            snippet = labels[i].second
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        })
                    }
                    map.invalidate()
                }
            },
            onRelease = { it.onDetach() },
        )

        if (layer == Layer.RADAR || layer == Layer.SATELLITE) {
            if (frames.size > 1) {
                Slider(
                    value = frameIdx, onValueChange = { frameIdx = it },
                    valueRange = 0f..(frames.size - 1).toFloat(), steps = (frames.size - 2).coerceAtLeast(0),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            Text(
                if (frame != null) {
                    val t = Date(frame.time * 1000)
                    "${layer.label}: ${fmt.format(t)} (${if (frame.time * 1000 > System.currentTimeMillis()) "forecast frame" else "observed"}) · RainViewer"
                } else "No frames loaded",
                fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
            Text("Tip: pinch to zoom, drag to move. Tap a pin for local weather.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        } else {
            Text("${layer.label}: OpenWeatherMap tiles (live)", fontSize = 12.sp, modifier = Modifier.padding(16.dp, 4.dp))
        }
    }
}

private fun overlaySource(layer: Layer, host: String?, frame: Frame?): OnlineTileSourceBase? = when (layer) {
    Layer.RADAR -> if (host != null && frame != null) OverlaySource("rv_radar_${frame.path}", host + frame.path + "/256", "/2/1_1.png", 7) else null
    Layer.SATELLITE -> if (host != null && frame != null) OverlaySource("rv_sat_${frame.path}", host + frame.path + "/256", "/0/0_0.png", 7) else null
    Layer.CLOUDS -> owm("clouds_new")
    Layer.TEMP -> owm("temp_new")
    Layer.WIND -> owm("wind_new")
    Layer.PRECIP -> owm("precipitation_new")
}

private fun owm(name: String): OnlineTileSourceBase? =
    if (BuildConfig.OWM_API_KEY.isBlank()) null
    else OverlaySource("owm_$name", "https://tile.openweathermap.org/map/$name", ".png?appid=${BuildConfig.OWM_API_KEY}", 9)
