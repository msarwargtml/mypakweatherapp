package com.gadoon.pakweather.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gadoon.pakweather.WeatherApp
import com.gadoon.pakweather.widget.WeatherWidget
import java.util.concurrent.TimeUnit

/**
 * Background refresh + alert evaluation. Uses WorkManager only (no foreground/background service),
 * requires a network connection, and is batched by the OS, which is gentle on battery and data.
 * Only locations with notifications enabled (plus the selected one for the widget) are fetched.
 */
class RefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as WeatherApp
        val repo = app.repo
        val settings = app.settings
        val selected = settings.value.selectedId
        val targets = repo.allLocations().filter { it.notify || it.id == selected }
        var failures = 0
        for (loc in targets) {
            try {
                val data = repo.refresh(loc)
                Notifier.process(applicationContext, loc, data, settings)
            } catch (e: Exception) {
                failures++
            }
        }
        runCatching { WeatherWidget.updateAll(applicationContext) }
        return if (failures > 0 && targets.isNotEmpty() && failures == targets.size && runAttemptCount < 4)
            Result.retry() else Result.success()
    }
}

object Scheduler {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedulePeriodic(ctx: Context, minutes: Int) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES)
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("refresh", ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /**
     * Queues a one-off refresh that WorkManager will only run once the device is online again.
     * Called when a manual refresh fails, so cached data refreshes itself when internet returns.
     */
    fun refreshWhenOnline(ctx: Context) {
        val req = OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(online).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("refresh_when_online", ExistingWorkPolicy.REPLACE, req)
    }
}
