package com.swayway.api.factory

import com.swayway.api.google.GoogleRoutesApi
import com.swayway.api.telegram.TelegramApi
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

object ApiClientFactory {
    private val json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    private val contentType = "application/json".toMediaType()

    private val defaultClient =
        OkHttpClient
            .Builder()
            // Without callTimeout, OkHttp's per-stage 10s timeouts only fire on
            // inactivity — a slow trickle response can stretch a single
            // CommuteWorker.doWork() suspend across tens of seconds. Cap the
            // entire call at 30s so the worker's adaptive cadence stays
            // bounded even when the remote is degraded.
            .callTimeout(30, TimeUnit.SECONDS)
            .build()

    // Memoized at object scope: Retrofit and OkHttp are explicitly thread-safe
    // for concurrent reuse, and each Retrofit.build() allocates a fresh
    // ServiceMethod cache + dynamic proxy. Pre-fix, every CommuteWorker
    // instantiation (one per check cycle) rebuilt both clients for no benefit.
    private val googleRoutesApi: GoogleRoutesApi by lazy { buildGoogleRoutesApi(defaultClient) }
    private val telegramApi: TelegramApi by lazy { buildTelegramApi(defaultClient) }

    fun createGoogleRoutesApi(client: OkHttpClient = defaultClient): GoogleRoutesApi =
        if (client === defaultClient) googleRoutesApi else buildGoogleRoutesApi(client)

    fun createTelegramApi(client: OkHttpClient = defaultClient): TelegramApi =
        if (client === defaultClient) telegramApi else buildTelegramApi(client)

    private fun buildGoogleRoutesApi(client: OkHttpClient): GoogleRoutesApi =
        Retrofit
            .Builder()
            .baseUrl("https://routes.googleapis.com/directions/")
            .client(client)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(GoogleRoutesApi::class.java)

    private fun buildTelegramApi(client: OkHttpClient): TelegramApi =
        Retrofit
            .Builder()
            .baseUrl("https://api.telegram.org/")
            .client(client)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(TelegramApi::class.java)
}
