package com.swayway.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Why a sample exists. [Interval] = the worker's scheduled run inside a watch
 * window (geofence + time-of-day + monitoring flag all aligned). [Test] = a
 * one-shot user-initiated check from Settings, used to verify the wiring
 * without waiting for the next window.
 *
 * Orthogonal to [Direction] (which tip of the commute) so that adding a third
 * trigger source later doesn't 2× the value space.
 */
enum class TriggerSource { Interval, Test, Forecast }

@Serializable
data class RouteSample(
    // Room row id for in-app selection/deletion. Default keeps older JSONL
    // exports readable because they did not include record ids.
    val id: Long = 0,
    val timestamp: Long,
    val durationSeconds: Int,
    val staticDurationSeconds: Int? = null,
    val distanceMeters: Int? = null,
    val originName: String = "",
    val destinationName: String = "",
    // Default Interval so older JSONL rows (before the trigger column existed)
    // round-trip as worker-originated. Test samples ship with the explicit
    // value because they're the new minority.
    val triggerSource: TriggerSource = TriggerSource.Interval,
    // Default HomeToWork mirrors the brief's primary case for back-compat.
    // New code paths always pass Direction explicitly.
    val direction: Direction = Direction.HomeToWork,
) {
    val trafficDelaySeconds: Int?
        get() = staticDurationSeconds?.let { maxOf(durationSeconds - it, 0) }

    val durationMinutes: Int
        get() = durationSeconds / 60
}

/**
 * True for a live, in-window observation — the only samples that feed
 * fastest/slowest/latest summaries and charts. Excludes [TriggerSource.Forecast]
 * (future projections) and [TriggerSource.Test] (one-shot wiring checks). The
 * single home for "does this sample count as a real reading?" so the history,
 * dashboard, and summary views stay in lockstep when a new [TriggerSource] lands.
 */
val RouteSample.isObserved: Boolean
    get() = triggerSource == TriggerSource.Interval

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
    val observedSamples: List<RouteSample> = samples.filter { it.isObserved }

    private val fastestDurationSeconds = observedSamples.minOfOrNull { it.durationSeconds }
    private val slowestDurationSeconds = observedSamples.maxOfOrNull { it.durationSeconds }

    // All samples tied at the fastest/slowest duration. Spec: "If multiple
    // samples tie for fastest or slowest, highlight every tied sample."
    val fastestSamples: List<RouteSample> =
        fastestDurationSeconds?.let { fastest -> observedSamples.filter { it.durationSeconds == fastest } }
            ?: emptyList()
    val slowestSamples: List<RouteSample> =
        slowestDurationSeconds?.let { slowest -> observedSamples.filter { it.durationSeconds == slowest } }
            ?: emptyList()

    fun isFastest(sample: RouteSample): Boolean = sample.matchesDuration(fastestDurationSeconds)

    fun isSlowest(sample: RouteSample): Boolean = sample.matchesDuration(slowestDurationSeconds)
}

// A sample is "fastest"/"slowest" when its duration ties the group's extreme
// duration. Shared by [RouteHistoryInterval] and [DashboardSampleSummary] so the
// highlight rule has one definition; a null target means the group is empty.
fun RouteSample.matchesDuration(seconds: Int?): Boolean = seconds != null && durationSeconds == seconds

private fun RouteSample.localDate(zoneId: ZoneId): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zoneId).toLocalDate()

private fun RouteSample.intervalLabel(): String = "$originName -> $destinationName"
