package com.swayway.ui.screens

import com.swayway.domain.RouteSample
import kotlin.math.ceil
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

internal data class DurationChartModel(
    val minTimestamp: Long,
    val maxTimestamp: Long,
    val minDuration: Duration,
    val maxDuration: Duration,
    val points: List<DurationChartPoint>,
)

internal data class DurationChartPoint(
    val sample: RouteSample,
    val xFraction: Float,
    val yFraction: Float,
)

/** The shared duration (Y) axis bounds for one or more charts shown together. */
internal data class DurationAxis(
    val min: Duration,
    val max: Duration,
)

/**
 * The duration axis shared by a set of charts drawn together. It spans the
 * minimal minimum to the maximal maximum across every non-empty group so the
 * charts are visually comparable. A single graph has nothing to compare against,
 * so its axis is anchored at zero for absolute context. Null when no group has
 * any samples.
 */
internal fun durationAxis(sampleGroups: List<List<RouteSample>>): DurationAxis? {
    val groups = sampleGroups.filter { it.isNotEmpty() }
    if (groups.isEmpty()) {
        return null
    }
    val max = groups.maxOf { group -> group.maxOf { it.durationSeconds } }.seconds
    if (groups.size == 1) {
        // A lone graph anchors at zero, so round the top up to a whole 10-minute
        // mark for a clean, readable scale.
        return DurationAxis(min = Duration.ZERO, max = roundUpToAxisStep(max))
    }
    val min = groups.minOf { group -> group.minOf { it.durationSeconds } }.seconds
    return DurationAxis(min = min, max = max)
}

// Zero-anchored axes round their top up to this step so the scale lands on a
// clean 10-minute gridline rather than an arbitrary sample value.
private val AXIS_STEP = 10.minutes

private fun roundUpToAxisStep(duration: Duration): Duration = AXIS_STEP * ceil(duration / AXIS_STEP).toInt()

internal fun durationChartModel(
    samples: List<RouteSample>,
    axis: DurationAxis,
): DurationChartModel? {
    if (samples.isEmpty()) {
        return null
    }

    val sortedSamples = samples.sortedBy { it.timestamp }
    val minTimestamp = sortedSamples.first().timestamp
    val maxTimestamp = sortedSamples.last().timestamp

    return DurationChartModel(
        minTimestamp = minTimestamp,
        maxTimestamp = maxTimestamp,
        minDuration = axis.min,
        maxDuration = axis.max,
        points =
            sortedSamples.map { sample ->
                DurationChartPoint(
                    sample = sample,
                    xFraction = timeFraction(sample.timestamp, minTimestamp, maxTimestamp),
                    yFraction = axisFraction(sample.durationSeconds.seconds, axis),
                )
            },
    )
}

// Where a sample's duration sits on the axis, 0 at the bottom and 1 at the top.
// A zero-span axis (a single distinct value) falls back to the vertical center.
private fun axisFraction(
    duration: Duration,
    axis: DurationAxis,
): Float {
    val span = axis.max - axis.min
    return if (span <= Duration.ZERO) {
        0.5f
    } else {
        ((duration - axis.min) / span).toFloat()
    }
}

private fun timeFraction(
    timestamp: Long,
    min: Long,
    max: Long,
): Float {
    val span = max - min
    return if (span <= 0L) {
        0.5f
    } else {
        ((timestamp - min).toDouble() / span).toFloat()
    }
}
