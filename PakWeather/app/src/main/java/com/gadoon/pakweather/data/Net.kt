package com.gadoon.pakweather.data

import com.google.gson.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.QueryMap
import retrofit2.http.Url
import java.util.concurrent.TimeUnit

/** One generic GET returning raw JSON. Every provider URL is passed in explicitly. */
interface WeatherApi {
    @GET
    suspend fun get(@Url url: String, @QueryMap query: Map<String, String> = emptyMap()): JsonObject
}

object Net {
    const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
    const val AIR_URL = "https://air-quality-api.open-meteo.com/v1/air-quality"
    const val GEO_URL = "https://geocoding-api.open-meteo.com/v1/search"
    const val ARCHIVE_URL = "https://archive-api.open-meteo.com/v1/archive"
    const val RAINVIEWER_URL = "https://api.rainviewer.com/public/weather-maps.json"

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", "PakWeather/1.0 (Android)")
                    .build()
            )
        }
        .build()

    val api: WeatherApi = Retrofit.Builder()
        .baseUrl("https://api.open-meteo.com/")
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(WeatherApi::class.java)

    /** Quick connectivity-independent helper used by the radar screen. */
    fun request(url: String): Request = Request.Builder().url(url).build()
}
