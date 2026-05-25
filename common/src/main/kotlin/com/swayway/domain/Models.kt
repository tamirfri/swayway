package com.swayway.domain

import kotlinx.serialization.Serializable

@Serializable
data class Location(
    val latitude: Double,
    val longitude: Double,
    val name: String = "",
)

@Serializable
data class AppConfig(
    val homeLocation: Location? = null,
    val workLocation: Location? = null,
    val geofenceRadiusMeters: Float = 100f,
    val checkIntervalMinutes: Int = 15,
    val isMonitoringEnabled: Boolean = false,
    val telegramChatId: String? = null,
    val alertThresholdMinutes: Int = 30,
    // Epoch millis of the most recent alert send. Used to suppress duplicate
    // alerts within `alertCooldownMinutes` of each other. Brief 7.2 step 11
    // ("suppress repeats until the next watch window") will subsume this once
    // per-direction watch windows land; until then, this is the minimum
    // viable suppression that prevents the worker from re-firing every cycle.
    val lastAlertAtEpochMillis: Long? = null,
    val alertCooldownMinutes: Int = 30,
)

data class Secrets(
    val googleRoutesApiKey: String? = null,
    val telegramBotToken: String? = null,
)

/**
 * Which configured place a user-supplied coordinate should be applied to.
 * Mirrors the brief's per-direction terminology so this folds cleanly into
 * the deferred sealed-ConfigChange work without a rename.
 */
enum class LocationTarget { Home, Work }

fun String.trimToNull(): String? = trim().takeIf { it.isNotEmpty() }
