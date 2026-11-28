package com.gadoon.pakweather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.gadoon.pakweather.R
import com.gadoon.pakweather.WeatherApp
import com.gadoon.pakweather.domain.Analysis
import com.gadoon.pakweather.domain.Codes
import com.gadoon.pakweather.domain.Units
import com.gadoon.pakweather.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class WeatherWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WeatherWidget.update(context, manager, ids)
            } finally {
                pending.finish()
            }
        }
    }
}

object WeatherWidget {
    suspend fun updateAll(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, WeatherWidgetProvider::class.java))
        if (ids.isNotEmpty()) update(ctx, mgr, ids)
    }

    suspend fun update(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val app = ctx.applicationContext as WeatherApp
        val s = app.settings.value
        val loc = app.repo.location(s.selectedId)
        val views = RemoteViews(ctx.packageName, R.layout.widget_weather)

        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, open)

        val data = loc?.let { app.repo.cached(it) }
        if (loc == null || data == null) {
            views.setTextViewText(R.id.w_place, "Pak Weather")
            views.setTextViewText(R.id.w_cond, "Open the app to load weather")
            views.setTextViewText(R.id.w_rain, "")
        } else {
            val u = Units(s)
            val c = data.current
            views.setTextViewText(R.id.w_place, loc.name)
            views.setTextViewText(R.id.w_icon, Codes.icon(c.code, c.isDay))
            views.setTextViewText(R.id.w_temp, u.temp(c.temp) + (if (s.fahrenheit) "F" else "C"))
            views.setTextViewText(R.id.w_cond, Codes.text(c.code))
            val ev = Analysis.nextRain(data, 24)
            val stale = if (data.isStale()) "  (outdated ${data.ageMinutes() / 60} h)" else ""
            val rainLine = if (ev == null) {
                "No rain forecast in the next 24 h"
            } else if (ev.ongoing) {
                "Raining now · ${ev.intensity} · until ${u.time(ev.end)} · ${u.rain(ev.totalMm)}"
            } else {
                "Rain from ${u.time(ev.start)} · ${ev.intensity} · ${ev.maxPop ?: "--"}% · ${u.rain(ev.totalMm)}"
            }
            views.setTextViewText(R.id.w_rain, rainLine + stale)
        }
        for (id in ids) mgr.updateAppWidget(id, views)
    }
}
