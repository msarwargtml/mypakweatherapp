package com.gadoon.pakweather.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gadoon.pakweather.data.SettingsData
import com.gadoon.pakweather.domain.Codes
import com.gadoon.pakweather.domain.Units

@Composable
fun LocationsScreen(vm: AppViewModel, s: SettingsData, onRequestGps: () -> Unit, onSelected: () -> Unit) {
    val locs by vm.locations.collectAsState()
    val u = Units(s)
    var query by remember { mutableStateOf("") }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text("Locations", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "Search any city, town or village in Pakistan, or use GPS. Every saved place is a favourite and uses its own coordinates.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query, onValueChange = { query = it; vm.search(it) },
                    modifier = Modifier.weight(1f), singleLine = true, label = { Text("Search place in Pakistan") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                )
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRequestGps) { Icon(Icons.Default.Place, null); Text("  Use my location") }
                if (vm.searching) Text("Searching…", Modifier.padding(top = 12.dp))
            }
            vm.searchError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) }
            vm.message?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        }
        if (vm.searchResults.isNotEmpty()) {
            item { Text("Search results (tap to add)", fontWeight = FontWeight.SemiBold) }
            items(vm.searchResults.toList()) { g ->
                Card(
                    Modifier.fillMaxWidth().clickable { vm.addAndSelect(g); query = ""; onSelected() },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(g.name, fontWeight = FontWeight.Bold)
                        Text(
                            g.region + "  ·  " + String.format("%.3f, %.3f", g.lat, g.lon) + (g.elevation?.let { "  ·  ${it.toInt()} m" } ?: ""),
                            fontSize = 12.sp,
                        )
                    }
                }
            }
            item { HorizontalDivider(Modifier.padding(vertical = 6.dp)) }
        }
        item { Text("Saved locations", fontWeight = FontWeight.SemiBold) }
        items(locs, key = { it.id }) { l ->
            val d = vm.allWeather[l.id]
            val selected = l.id == vm.selectedId
            Card(
                Modifier.fillMaxWidth().clickable { vm.select(l.id); onSelected() },
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ),
            ) {
                Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (l.isGps) "📍 " else "") + l.name, fontWeight = FontWeight.Bold)
                        Text(l.region, fontSize = 12.sp, maxLines = 1)
                        Text(
                            if (d != null) "${Codes.icon(d.current.code, d.current.isDay)} ${u.temp(d.current.temp)}${u.tempUnit().drop(1)} · ${Codes.text(d.current.code)}" + (if (d.isStale()) " · outdated" else "")
                            else "Not loaded yet", fontSize = 13.sp,
                        )
                    }
                    IconButton({ vm.toggleNotify(l) }) {
                        Icon(
                            Icons.Default.Notifications, if (l.notify) "Alerts on" else "Alerts off",
                            tint = if (l.notify) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        )
                    }
                    IconButton({ vm.delete(l) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
        item {
            Text(
                "Bell = notifications for that place. Notification checks run in the background only for places with the bell on.",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
