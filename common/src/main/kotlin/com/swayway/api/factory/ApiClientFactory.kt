package com.swayway.api.factory

import com.swayway.api.google.GoogleRoutesApi
import com.swayway.api.telegram.TelegramApi
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

object ApiClientFactory {
    private val json =
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

    private val contentType = "application/json".toMediaType()

    private val defaultClient = OkHttpClient.Builder().build()

    fun createGoogleRoutesApi(client: OkHttpClient = defaultClient): GoogleRoutesApi =
        Retrofit
            .Builder()
            .baseUrl("https://routes.googleapis.com/directions/")
            .client(client)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(GoogleRoutesApi::class.java)

    fun createTelegramApi(client: OkHttpClient = defaultClient): TelegramApi =
        Retrofit
            .Builder()
            .baseUrl("https://api.telegram.org/")
            .client(client)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(TelegramApi::class.java)
}
