package com.swayway.domain

import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import java.time.Duration as JavaDuration

enum class RouteForecastSamplePoint { LiveNow, ForecastMidpoint, ForecastWindowEnd, ForecastRefinement }

data class RouteForecastDeparture(
    val point: RouteForecastSamplePoint,
    val departureTime: Instant?,
)

data class RouteForecastSample(
    val point: RouteForecastSamplePoint,
    val duration: Duration?,
)

data class RouteForecastDecision(
    val liveDuration: Duration,
    val estimatedMinimumDuration: Duration,
    val tolerance: Duration,
    val dynamicTarget: Duration,
    val alertWorthy: Boolean,
    val nextDelay: Duration,
)

fun routeForecastDepartures(
    now: ZonedDateTime,
    windowEnd: ZonedDateTime,
): List<RouteForecastDeparture> {
    val nowInstant = now.toInstant()
    val endInstant = windowEnd.toInstant()
    val midpoint = nowInstant.midpointTo(endInstant)

    return listOf(
        RouteForecastDeparture(RouteForecastSamplePoint.LiveNow, departureTime = null),
        RouteForecastDeparture(RouteForecastSamplePoint.ForecastMidpoint, departureTime = midpoint),
        RouteForecastDeparture(RouteForecastSamplePoint.ForecastWindowEnd, departureTime = endInstant),
    )
}

fun routeForecastRefinementDeparture(
    now: ZonedDateTime,
    windowEnd: ZonedDateTime,
    samples: List<RouteForecastSample>,
): RouteForecastDeparture? {
    val durationsByPoint =
        samples
            .mapNotNull { sample -> sample.duration?.let { duration -> sample.point to duration } }
            .toMap()
    val liveDuration = durationsByPoint[RouteForecastSamplePoint.LiveNow] ?: return null
    val windowEndDuration = durationsByPoint[RouteForecastSamplePoint.ForecastWindowEnd] ?: return null
    val nowInstant = now.toInstant()
    val endInstant = windowEnd.toInstant()
    val midpoint = nowInstant.midpointTo(endInstant)
    val refinementInstant =
        if (liveDuration <= windowEndDuration) {
            nowInstant.midpointTo(midpoint)
        } else {
            midpoint.midpointTo(endInstant)
        }

    return RouteForecastDeparture(
        point = RouteForecastSamplePoint.ForecastRefinement,
        departureTime = refinementInstant,
    )
}

fun routeForecastDecision(
    samples: List<RouteForecastSample>,
    maxDelay: Duration,
    minDelay: Duration = 1.minutes,
    scanComplete: Boolean = true,
): RouteForecastDecision? {
    val liveDuration =
        samples
            .singleOrNull { it.point == RouteForecastSamplePoint.LiveNow }
            ?.duration
            ?: return null
    val futureDurations =
        samples
            .filter { it.point != RouteForecastSamplePoint.LiveNow }
            .mapNotNull { it.duration }
    if (futureDurations.isEmpty()) return null

    val estimatedMinimum = checkNotNull((futureDurations + liveDuration).minOrNull())
    val tolerance = toleranceFor(estimatedMinimum)
    val dynamicTarget = estimatedMinimum + tolerance
    val alertWorthy = liveDuration <= dynamicTarget
    val nextDelay =
        if (scanComplete) {
            AdaptiveSampler(minDelay = minDelay, maxDelay = maxDelay)
                .calculateNextDelay(routeDuration = liveDuration, threshold = dynamicTarget)
        } else {
            maxDelay
        }

    return RouteForecastDecision(
        liveDuration = liveDuration,
        estimatedMinimumDuration = estimatedMinimum,
        tolerance = tolerance,
        dynamicTarget = dynamicTarget,
        alertWorthy = alertWorthy,
        nextDelay = nextDelay,
    )
}

private fun toleranceFor(estimatedMinimum: Duration): Duration =
    minOf(
        maxOf(5.minutes, estimatedMinimum.percentCeil(10)),
        10.minutes,
        estimatedMinimum.percentCeil(20),
    )

private fun Instant.midpointTo(other: Instant): Instant =
    plusMillis(
        JavaDuration
            .between(this, other)
            .toMillis()
            .coerceAtLeast(0) / 2,
    )

private fun Duration.percentCeil(percent: Int): Duration = ceil(inWholeMilliseconds * percent / 100.0).toLong().milliseconds
