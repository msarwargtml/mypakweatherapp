package com.gadoon.pakweather.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class SettingsData(
    val fahrenheit: Boolean = false,
    val imperial: Boolean = false,          // mph, inches, inHg, miles
    val clock24: Boolean = false,
    val darkMode: Int = 0,                  // 0 system, 1 light, 2 dark
    val selectedId: Long = -1,

    val notifyRain: Boolean = true,
    val notifyHeavyRain: Boolean = true,
    val notifyThunder: Boolean = true,
    val notifyHeat: Boolean = true,
    val notifyCold: Boolean = true,
    val notifyFog: Boolean = true,
    val notifySevere: Boolean = true,
    val notifyUserTemp: Boolean = true,
    val rainThreshold: Int = 60,            // % probability for "rain within next hour"
    val hotThreshold: Int = 40,             // user-defined °C
    val coldThreshold: Int = 2,             // user-defined °C
    val quietEnabled: Boolean = true,
    val quietStart: Int = 22,               // hour of day
    val quietEnd: Int = 6,
    val refreshMinutes: Int = 60,
    val alertsAfterHour: Int = 0,           // earliest hour for non-severe alerts (notification timing window start)
    val alertsBeforeHour: Int = 24,         // latest hour (exclusive)
)

class Settings(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _flow = MutableStateFlow(read())
    val flow: StateFlow<SettingsData> = _flow

    val value: SettingsData get() = _flow.value

    private fun read(): SettingsData {
        val d = SettingsData()
        return SettingsData(
            fahrenheit = sp.getBoolean("fahrenheit", d.fahrenheit),
            imperial = sp.getBoolean("imperial", d.imperial),
            clock24 = sp.getBoolean("clock24", d.clock24),
            darkMode = sp.getInt("darkMode", d.darkMode),
            selectedId = sp.getLong("selectedId", d.selectedId),
            notifyRain = sp.getBoolean("notifyRain", d.notifyRain),
            notifyHeavyRain = sp.getBoolean("notifyHeavyRain", d.notifyHeavyRain),
            notifyThunder = sp.getBoolean("notifyThunder", d.notifyThunder),
            notifyHeat = sp.getBoolean("notifyHeat", d.notifyHeat),
            notifyCold = sp.getBoolean("notifyCold", d.notifyCold),
            notifyFog = sp.getBoolean("notifyFog", d.notifyFog),
            notifySevere = sp.getBoolean("notifySevere", d.notifySevere),
            notifyUserTemp = sp.getBoolean("notifyUserTemp", d.notifyUserTemp),
            rainThreshold = sp.getInt("rainThreshold", d.rainThreshold),
            hotThreshold = sp.getInt("hotThreshold", d.hotThreshold),
            coldThreshold = sp.getInt("coldThreshold", d.coldThreshold),
            quietEnabled = sp.getBoolean("quietEnabled", d.quietEnabled),
            quietStart = sp.getInt("quietStart", d.quietStart),
            quietEnd = sp.getInt("quietEnd", d.quietEnd),
            refreshMinutes = sp.getInt("refreshMinutes", d.refreshMinutes),
            alertsAfterHour = sp.getInt("alertsAfterHour", d.alertsAfterHour),
            alertsBeforeHour = sp.getInt("alertsBeforeHour", d.alertsBeforeHour),
        )
    }

    fun update(block: (SettingsData) -> SettingsData) {
        val n = block(_flow.value)
        sp.edit()
            .putBoolean("fahrenheit", n.fahrenheit)
            .putBoolean("imperial", n.imperial)
            .putBoolean("clock24", n.clock24)
            .putInt("darkMode", n.darkMode)
            .putLong("selectedId", n.selectedId)
            .putBoolean("notifyRain", n.notifyRain)
            .putBoolean("notifyHeavyRain", n.notifyHeavyRain)
            .putBoolean("notifyThunder", n.notifyThunder)
            .putBoolean("notifyHeat", n.notifyHeat)
            .putBoolean("notifyCold", n.notifyCold)
            .putBoolean("notifyFog", n.notifyFog)
            .putBoolean("notifySevere", n.notifySevere)
            .putBoolean("notifyUserTemp", n.notifyUserTemp)
            .putInt("rainThreshold", n.rainThreshold)
            .putInt("hotThreshold", n.hotThreshold)
            .putInt("coldThreshold", n.coldThreshold)
            .putBoolean("quietEnabled", n.quietEnabled)
            .putInt("quietStart", n.quietStart)
            .putInt("quietEnd", n.quietEnd)
            .putInt("refreshMinutes", n.refreshMinutes)
            .putInt("alertsAfterHour", n.alertsAfterHour)
            .putInt("alertsBeforeHour", n.alertsBeforeHour)
            .apply()
        _flow.value = n
    }

    // ---- notification de-duplication (so the same alert is not sent every refresh) ----
    fun alreadySent(key: String): Boolean = sp.getStringSet("sent", emptySet())!!.contains(key)

    fun markSent(key: String) {
        val cur = sp.getStringSet("sent", emptySet())!!.toMutableList()
        cur.add(key)
        val trimmed = cur.takeLast(300).toSet()
        sp.edit().putStringSet("sent", trimmed).apply()
    }
}
