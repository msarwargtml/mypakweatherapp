package com.gadoon.pakweather.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gadoon.pakweather.BuildConfig
import com.gadoon.pakweather.data.SettingsData
import com.gadoon.pakweather.work.Notifier

@Composable
private fun SwitchRow(label: String, checked: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label)
            if (sub != null) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SliderRow(label: String, value: Int, range: IntRange, display: (Int) -> String, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text("$label: ${display(value)}")
        Slider(
            value = value.toFloat(), onValueChange = { onChange(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(), steps = (range.last - range.first - 1).coerceAtLeast(0),
        )
    }
}

@Composable
private fun Header(t: String) =
    Text(t, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp))

private fun hr(h: Int) = String.format("%02d:00", h % 24)

@Composable
fun SettingsScreen(vm: AppViewModel, s: SettingsData, onRequestNotifications: () -> Unit) {
    val set = vm.settings
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.Bold)

        Header("Units & display")
        SwitchRow("Fahrenheit (°F)", s.fahrenheit) { v -> set.update { it.copy(fahrenheit = v) } }
        SwitchRow("Imperial units", s.imperial, "mph, inches, inHg, miles") { v -> set.update { it.copy(imperial = v) } }
        SwitchRow("24-hour clock", s.clock24) { v -> set.update { it.copy(clock24 = v) } }
        Text("Theme")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("System", "Light", "Dark").forEachIndexed { i, t ->
                FilterChip(selected = s.darkMode == i, onClick = { set.update { it.copy(darkMode = i) } }, label = { Text(t) })
            }
        }

        Header("Notifications")
        Button(onClick = onRequestNotifications) { Text("Allow notifications") }
        Button(onClick = { Notifier.test(ctx) }, modifier = Modifier.padding(top = 4.dp)) { Text("Send test notification") }
        SwitchRow("Rain expected within the hour", s.notifyRain) { v -> set.update { it.copy(notifyRain = v) } }
        SliderRow("Rain-chance threshold", s.rainThreshold, 10..100, { "$it%" }) { v -> set.update { it.copy(rainThreshold = (v / 5) * 5) } }
        SwitchRow("Heavy rain", s.notifyHeavyRain) { v -> set.update { it.copy(notifyHeavyRain = v) } }
        SwitchRow("Thunderstorm / hail", s.notifyThunder) { v -> set.update { it.copy(notifyThunder = v) } }
        SwitchRow("Extreme heat", s.notifyHeat) { v -> set.update { it.copy(notifyHeat = v) } }
        SwitchRow("Extreme cold / frost", s.notifyCold) { v -> set.update { it.copy(notifyCold = v) } }
        SwitchRow("Fog", s.notifyFog) { v -> set.update { it.copy(notifyFog = v) } }
        SwitchRow("Severe weather (flood risk, dust, snow, strong wind)", s.notifySevere) { v -> set.update { it.copy(notifySevere = v) } }
        SwitchRow("My temperature limits", s.notifyUserTemp) { v -> set.update { it.copy(notifyUserTemp = v) } }
        SliderRow("Alert when high reaches", s.hotThreshold, 25..50, { "$it°C" }) { v -> set.update { it.copy(hotThreshold = v) } }
        SliderRow("Alert when low falls to", s.coldThreshold, -10..15, { "$it°C" }) { v -> set.update { it.copy(coldThreshold = v) } }

        Header("Notification timing")
        SwitchRow("Quiet hours", s.quietEnabled, "Only severity-3 (extreme) alerts break through") { v -> set.update { it.copy(quietEnabled = v) } }
        if (s.quietEnabled) {
            SliderRow("Quiet from", s.quietStart, 0..23, ::hr) { v -> set.update { it.copy(quietStart = v) } }
            SliderRow("Quiet until", s.quietEnd, 0..23, ::hr) { v -> set.update { it.copy(quietEnd = v) } }
        }
        SliderRow("Earliest alert time", s.alertsAfterHour, 0..23, ::hr) { v -> set.update { it.copy(alertsAfterHour = v) } }
        SliderRow("Latest alert time", s.alertsBeforeHour, 1..24, { if (it == 24) "24:00" else hr(it) }) { v -> set.update { it.copy(alertsBeforeHour = v) } }
        Text("Background check interval")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(30 to "30 min", 60 to "1 h", 120 to "2 h", 180 to "3 h", 360 to "6 h").forEach { (m, t) ->
                FilterChip(selected = s.refreshMinutes == m, onClick = { vm.applyRefreshInterval(m) }, label = { Text(t) })
            }
        }
        Text(
            "Checks use Android WorkManager (no always-on service). Android may delay them in battery-saver or Doze mode, so alerts are best-effort, not guaranteed to the minute. Rain timing has one-hour resolution.",
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        HorizontalDivider(Modifier.padding(vertical = 16.dp))
        Header("About")
        Text("Pak Weather ${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Medium)
        Text("Forecast, air quality, history: Open-Meteo.com (CC BY 4.0). Radar and satellite frames: RainViewer. Map: OpenStreetMap contributors. Optional weather layers: OpenWeatherMap.", fontSize = 13.sp)
        Text("Weather data is a model forecast. For official warnings, follow the Pakistan Meteorological Department, NDMA and PDMA.", fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
    }
}
