package com.gadoon.pakweather.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.gadoon.pakweather.WeatherApp
import com.gadoon.pakweather.data.GeoResult
import com.gadoon.pakweather.data.LocationHelper
import com.gadoon.pakweather.data.Presets
import com.gadoon.pakweather.data.SavedLocation
import com.gadoon.pakweather.domain.Climate
import com.gadoon.pakweather.domain.WeatherData
import com.gadoon.pakweather.widget.WeatherWidget
import com.gadoon.pakweather.work.Scheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val wa = app as WeatherApp
    val repo = wa.repo
    val settings = wa.settings

    val locations: StateFlow<List<SavedLocation>> =
        repo.locations.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var selectedId by mutableStateOf(settings.value.selectedId)
        private set
    var weather by mutableStateOf<WeatherData?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var climate by mutableStateOf<Climate?>(null)
        private set

    /** Cached/fresh weather for every saved location we have data for (used by Local watch). */
    val allWeather = mutableStateMapOf<Long, WeatherData>()

    var searchResults = mutableStateListOf<GeoResult>()
        private set
    var searching by mutableStateOf(false)
        private set
    var searchError by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    private var loadJob: Job? = null

    val selected: SavedLocation? get() = locations.value.firstOrNull { it.id == selectedId }

    init {
        viewModelScope.launch {
            val seeded = repo.seedIfEmpty()
            val saved = settings.value.selectedId
            val target = when {
                repo.location(saved) != null -> saved
                seeded != null -> seeded
                else -> repo.allLocations().firstOrNull()?.id ?: -1
            }
            if (target >= 0) select(target)
            loadCachedForAll()
            refreshWatch()
        }
    }

    private suspend fun loadCachedForAll() {
        for (l in repo.allLocations()) {
            repo.cached(l)?.let { allWeather[l.id] = it }
        }
    }

    fun select(id: Long) {
        selectedId = id
        settings.update { it.copy(selectedId = id) }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val loc = repo.location(id) ?: return@launch
            val cached = repo.cached(loc)
            weather = cached
            climate = repo.cachedClimate(loc)
            error = null
            if (cached != null) allWeather[id] = cached
            if (cached == null || cached.ageMinutes() > 10) refresh()
            climate = repo.climate(loc) ?: climate
        }
    }

    fun refresh() {
        val loc = selected ?: return
        viewModelScope.launch {
            loading = true
            try {
                val w = repo.refresh(loc)
                if (loc.id == selectedId) weather = w
                allWeather[loc.id] = w
                error = null
                WeatherWidget.updateAll(getApplication())
            } catch (e: Exception) {
                error = if (weather == null) "No internet and no saved forecast yet." else "No internet. Showing the last saved forecast."
                // Retry automatically once the device is online again
                Scheduler.refreshWhenOnline(getApplication())
            } finally {
                loading = false
            }
        }
    }

    /** Refresh Swabi, Topi and Amazai (side-by-side local watch). Failures keep cached data. */
    fun refreshWatch() {
        viewModelScope.launch {
            val watch = repo.allLocations().filter { it.name in Presets.watchNames }
            watch.map { l ->
                async {
                    try {
                        allWeather[l.id] = repo.refresh(l)
                    } catch (_: Exception) {
                    }
                }
            }.forEach { it.await() }
        }
    }

    fun search(q: String) {
        if (q.length < 2) {
            searchResults.clear(); return
        }
        viewModelScope.launch {
            searching = true
            searchError = null
            try {
                val r = repo.search(q.trim())
                searchResults.clear(); searchResults.addAll(r)
                if (r.isEmpty()) searchError = "No match in Pakistan. Try another spelling."
            } catch (e: Exception) {
                searchError = "Search needs internet."
            } finally {
                searching = false
            }
        }
    }

    fun clearSearch() {
        searchResults.clear(); searchError = null
    }

    fun addAndSelect(g: GeoResult) {
        viewModelScope.launch {
            val id = repo.addLocation(g)
            clearSearch()
            select(id)
        }
    }

    fun useGps() {
        viewModelScope.launch {
            val fix = LocationHelper.current(getApplication())
            if (fix == null) {
                message = "Could not get your location. Check that location is on."
                return@launch
            }
            val id = repo.addGps(fix.first, fix.second)
            select(id)
        }
    }

    fun delete(l: SavedLocation) {
        viewModelScope.launch {
            repo.delete(l.id)
            allWeather.remove(l.id)
            if (l.id == selectedId) {
                val next = repo.allLocations().firstOrNull()
                if (next != null) select(next.id) else {
                    weather = null; selectedId = -1
                }
            }
        }
    }

    fun toggleNotify(l: SavedLocation) {
        viewModelScope.launch { repo.setNotify(l, !l.notify) }
    }

    fun applyRefreshInterval(minutes: Int) {
        settings.update { it.copy(refreshMinutes = minutes) }
        Scheduler.schedulePeriodic(getApplication(), minutes)
    }
}
