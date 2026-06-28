package com.swayway.domain

import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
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
    // Free-flow ("dry") time for the route, used as the shared baseline when
    // estimating the window minimum. A scan-level fact (one route, one
    // free-flow time), not a per-sample one. Null falls back to a plain min.
    dry: Duration? = null,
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

    val estimatedMinimum = estimateWindowMinimum(durations = futureDurations + liveDuration, dry = dry)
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

/**
 * Estimate the window's best achievable duration from the sampled durations.
 *
 * Free-flow ("dry") time is near-constant across samples — same route, same
 * distance — so all the variation lives in the traffic *delay*. We split each
 * sample into `dry + delay`, harmonic-mean the two smallest delays, and re-add
 * the (shared) live dry time. Harmonic mean leans toward the smaller delay,
 * which suits a "best you could do" floor; decomposing first means the mean
 * acts on the part that actually varies instead of being swamped by the dry term.
 *
 * - Delays are floored at zero: a live duration at or under free-flow (a good
 *   day, or live beating Google's model) contributes a 0 delay rather than a
 *   negative one that would corrupt the harmonic mean.
 * - If either of the two smallest samples is at or below dry, both delays
 *   collapse toward zero and the estimate is simply the dry time — there is no
 *   traffic to forecast away.
 * - Falls back to the plain minimum when dry time is unavailable.
 */
private fun estimateWindowMinimum(
    durations: List<Duration>,
    dry: Duration?,
): Duration {
    if (dry == null) return durations.min()

    // durations always has >= 2 entries (caller returns when no future
    // samples exist), so the two smallest are well-defined. harmonicMeanOfTwo
    // floors negative delays itself, so no clamping here.
    val (first, second) = durations.sorted()
    return dry + harmonicMeanOfTwo(first - dry, second - dry)
}

// Harmonic mean of two delays: 2ab/(a+b), in whole milliseconds so it's exact
// (no float reciprocals to round). Negative delays clamp to zero — a route at
// or under free-flow has no delay to average. Zero is then absorbing: 2ab is
// zero whenever either input is, so a single free-flow sample drives the mean
// to zero. The only edge left to guard is a + b == 0 dividing by zero.
private fun harmonicMeanOfTwo(
    a: Duration,
    b: Duration,
): Duration {
    val aMillis = a.coerceAtLeast(Duration.ZERO).inWholeMilliseconds
    val bMillis = b.coerceAtLeast(Duration.ZERO).inWholeMilliseconds
    if (aMillis + bMillis == 0L) return Duration.ZERO
    return (2 * aMillis * bMillis / (aMillis + bMillis)).milliseconds
}

// Tolerance follows a tuned quadratic in the estimated minimum, capped at 10 min.
// In minutes the curve is -0.00045·m² + 0.15·m + 1: a 1-min floor rising through
// the typical commute range, with the 10-min ceiling taking over between roughly
// 79 and 255 min. The code is that same curve rescaled to seconds (x in seconds)
// — the granularity everything downstream works in.
private fun toleranceFor(estimatedMinimum: Duration): Duration {
    val x = estimatedMinimum.inWholeSeconds.toDouble()
    val seconds = 0.15 * x * (1 - 0.00005 * x) + 60.0
    return minOf(10.minutes, seconds.roundToLong().seconds)
}

private fun Instant.midpointTo(other: Instant): Instant =
    plusMillis(
        JavaDuration
            .between(this, other)
            .toMillis()
            .coerceAtLeast(0) / 2,
    )
