package com.swayway.domain

import kotlinx.serialization.Serializable

@Serializable
data class Location(
    val latitude: Double,
    val longitude: Double,
    val name: String = ""
)

@Serializable
data class AppConfig(
    val homeLocation: Location? = null,
    val workLocation: Location? = null,
    val geofenceRadiusMeters: Float = 100f,
    val checkIntervalMinutes: Int = 15,
    val isMonitoringEnabled: Boolean = false,
    val telegramChatId: String? = null,
    val alertThresholdMinutes: Int = 30
)

data class Secrets(
    val googleRoutesApiKey: String? = null,
    val telegramBotToken: String? = null
)

fun String.trimToNull(): String? {
    return trim().takeIf { it.isNotEmpty() }
}
