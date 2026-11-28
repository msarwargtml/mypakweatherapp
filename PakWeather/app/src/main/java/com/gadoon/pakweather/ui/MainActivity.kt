package com.gadoon.pakweather.ui

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        setContent {
            val s by vm.settings.flow.collectAsState()
            var tab by rememberSaveable { mutableIntStateOf(0) }

            val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
            val gpsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
                if (r.values.any { it }) vm.useGps() else vm.message = "Location permission denied. You can still search places manually."
            }
            LaunchedEffect(Unit) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }

            PakWeatherTheme(s.darkMode) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        bottomBar = {
                            NavigationBar {
                                val items: List<Pair<String, ImageVector>> = listOf(
                                    "Home" to Icons.Default.Home,
                                    "Forecast" to Icons.Default.DateRange,
                                    "Radar" to Icons.Default.Place,
                                    "Locations" to Icons.AutoMirrored.Filled.List,
                                    "Settings" to Icons.Default.Settings,
                                )
                                items.forEachIndexed { i, (label, icon) ->
                                    NavigationBarItem(
                                        selected = tab == i, onClick = { tab = i },
                                        icon = { Icon(icon, label) }, label = { Text(label) },
                                    )
                                }
                            }
                        },
                    ) { pad ->
                        Box(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
                            when (tab) {
                                0 -> HomeScreen(vm, s)
                                1 -> ForecastScreen(vm, s)
                                2 -> RadarScreen(vm, s)
                                3 -> LocationsScreen(
                                    vm, s,
                                    onRequestGps = {
                                        gpsLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
                                    },
                                    onSelected = { tab = 0 },
                                )
                                else -> SettingsScreen(vm, s) { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        val id = i?.getLongExtra("locationId", -1L) ?: -1L
        if (id >= 0) vm.select(id)
    }

    override fun onStart() {
        super.onStart()
        // Refresh stale data whenever the app comes to the foreground
        val w = vm.weather
        if (w != null && w.ageMinutes() > 15) vm.refresh()
    }
}
