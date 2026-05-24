package com.swayway.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Serializable
data class RouteSample(
    val timestamp: Long,
    val durationSeconds: Int,
    val staticDurationSeconds: Int? = null,
    val distanceMeters: Int? = null,
    val originName: String = "",
    val destinationName: String = "",
) {
    val delaySeconds: Int
        get() = staticDurationSeconds?.let { durationSeconds - it } ?: 0

    val durationMinutes: Int
        get() = durationSeconds / 60
}

@Serializable
data class History(
    val samples: List<RouteSample> = emptyList(),
) {
    // Newest-first matches the in-app ordering and the conventional log shape.
    // Pinning the sort here means the export stays deterministic regardless of
    // how the producer assembled `samples` (Room ORDER BY today; future merges,
    // tests, or filtered subsets tomorrow).
    fun toJsonl(): String =
        samples
            .sortedByDescending { it.timestamp }
            .joinToString("\n") { Json.encodeToString(it) }

    fun summaries(zoneId: ZoneId = ZoneId.systemDefault()): List<RouteHistoryDay> =
        samples
            .sortedByDescending { it.timestamp }
            .groupBy { it.localDate(zoneId) }
            .map { (date, daySamples) ->
                RouteHistoryDay(
                    date = date,
                    intervals =
                        daySamples
                            .groupBy { it.intervalLabel() }
                            .map { (label, intervalSamples) ->
                                RouteHistoryInterval(
                                    label = label,
                                    samples = intervalSamples,
                                )
                            },
                )
            }.sortedByDescending { it.date }

    companion object {
        fun fromJsonl(jsonl: String): History {
            val samples =
                jsonl
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .map { Json.decodeFromString<RouteSample>(it) }
                    .toList()

            return History(samples)
        }
    }
}

data class RouteHistoryDay(
    val date: LocalDate,
    val intervals: List<RouteHistoryInterval>,
)

data class RouteHistoryInterval(
    val label: String,
    val samples: List<RouteSample>,
) {
    private val fastestDurationSeconds = samples.minOfOrNull { it.durationSeconds }
    private val slowestDurationSeconds = samples.maxOfOrNull { it.durationSeconds }

    // All samples tied at the fastest/slowest duration. Spec: "If multiple
    // samples tie for fastest or slowest, highlight every tied sample."
    val fastestSamples: List<RouteSample> =
        fastestDurationSeconds?.let { fastest -> samples.filter { it.durationSeconds == fastest } }
            ?: emptyList()
    val slowestSamples: List<RouteSample> =
        slowestDurationSeconds?.let { slowest -> samples.filter { it.durationSeconds == slowest } }
            ?: emptyList()

    fun isFastest(sample: RouteSample): Boolean = fastestDurationSeconds != null && sample.durationSeconds == fastestDurationSeconds

    fun isSlowest(sample: RouteSample): Boolean = slowestDurationSeconds != null && sample.durationSeconds == slowestDurationSeconds
}

private fun RouteSample.localDate(zoneId: ZoneId): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()

private fun RouteSample.intervalLabel(): String = "$originName -> $destinationName"
