package com.gadoon.pakweather

import android.app.Application
import com.gadoon.pakweather.data.Settings
import com.gadoon.pakweather.data.WeatherRepository
import com.gadoon.pakweather.work.Notifier
import com.gadoon.pakweather.work.Scheduler
import org.osmdroid.config.Configuration

class WeatherApp : Application() {
    lateinit var repo: WeatherRepository
        private set
    lateinit var settings: Settings
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        repo = WeatherRepository(this)
        settings = Settings(this)
        Notifier.createChannels(this)
        Scheduler.schedulePeriodic(this, settings.value.refreshMinutes)

        // osmdroid: identify the app to OSM tile servers and keep its cache private
        Configuration.getInstance().userAgentValue = packageName
        Configuration.getInstance().osmdroidBasePath = filesDir
        Configuration.getInstance().osmdroidTileCache = cacheDir
    }

    companion object {
        lateinit var instance: WeatherApp
            private set
    }
}
