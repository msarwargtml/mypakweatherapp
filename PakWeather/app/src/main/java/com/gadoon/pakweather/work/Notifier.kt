package com.gadoon.pakweather.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gadoon.pakweather.R
import com.gadoon.pakweather.data.SavedLocation
import com.gadoon.pakweather.data.Settings
import com.gadoon.pakweather.data.SettingsData
import com.gadoon.pakweather.domain.Alert
import com.gadoon.pakweather.domain.AlertType
import com.gadoon.pakweather.domain.Analysis
import com.gadoon.pakweather.domain.WeatherData
import com.gadoon.pakweather.ui.MainActivity

object Notifier {
    const val CH_RAIN = "rain"
    const val CH_SEVERE = "severe"
    const val CH_TEMP = "temperature"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_RAIN, "Rain alerts", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_SEVERE, "Severe weather", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_TEMP, "Temperature, fog and other alerts", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun canNotify(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun isQuiet(s: SettingsData, hour: Int): Boolean {
        if (!s.quietEnabled) return false
        return if (s.quietStart > s.quietEnd) hour >= s.quietStart || hour < s.quietEnd
        else hour in s.quietStart until s.quietEnd
    }

    private fun channelFor(a: Alert): String = when (a.type) {
        AlertType.RAIN_SOON, AlertType.HEAVY_RAIN -> CH_RAIN
        AlertType.THUNDER, AlertType.HAIL, AlertType.FLOOD, AlertType.DUST, AlertType.SNOW, AlertType.WIND -> CH_SEVERE
        else -> CH_TEMP
    }

    private fun enabled(s: SettingsData, a: Alert): Boolean = when (a.type) {
        AlertType.RAIN_SOON -> s.notifyRain
        AlertType.HEAVY_RAIN -> s.notifyHeavyRain
        AlertType.THUNDER, AlertType.HAIL -> s.notifyThunder
        AlertType.HEAT -> s.notifyHeat
        AlertType.COLD -> s.notifyCold
        AlertType.USER_HOT, AlertType.USER_COLD -> s.notifyUserTemp
        AlertType.FOG -> s.notifyFog
        AlertType.FLOOD, AlertType.DUST, AlertType.SNOW, AlertType.WIND -> s.notifySevere && a.severity >= 2
        AlertType.WESTERN_DISTURBANCE, AlertType.MONSOON -> false   // informational, shown in-app only
    }

    /**
     * Evaluates alerts for one location and posts notifications that are enabled, inside the
     * allowed time window, and not already sent. Severity-3 alerts bypass quiet hours.
     */
    fun process(ctx: Context, loc: SavedLocation, data: WeatherData, settings: Settings) {
        if (!loc.notify || !canNotify(ctx)) return
        val s = settings.value
        val hour = data.nowLocal().hour
        val alerts = Analysis.alerts(data, s.hotThreshold, s.coldThreshold, s.rainThreshold)
        for (a in alerts) {
            if (!enabled(s, a)) continue
            val inWindow = hour >= s.alertsAfterHour && hour < s.alertsBeforeHour
            if (a.severity < 3 && (isQuiet(s, hour) || !inWindow)) continue
            val dedupe = "${loc.id}|${a.key}"
            if (settings.alreadySent(dedupe)) continue
            send(ctx, loc, a)
            settings.markSent(dedupe)
        }
    }

    private fun send(ctx: Context, loc: SavedLocation, a: Alert) {
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("locationId", loc.id)
        }
        val pi = PendingIntent.getActivity(
            ctx, loc.id.toInt(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, channelFor(a))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("${loc.name}: ${a.title}")
            .setContentText(a.detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(a.detail + "\n(Model-derived alert, not an official warning)"))
            .setPriority(if (a.severity >= 2) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java).notify((loc.id.toString() + a.key).hashCode(), n)
        } catch (_: SecurityException) {
        }
    }

    /** Lets the user verify that notifications are allowed on their phone. */
    fun test(ctx: Context) {
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_RAIN)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Pak Weather test")
            .setContentText("Notifications are working.")
            .setAutoCancel(true)
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java).notify(1, n)
        } catch (_: SecurityException) {
        }
    }
}
