package com.swayway.ui.screens

import com.swayway.domain.RouteSample

internal data class DurationChartModel(
    val minTimestamp: Long,
    val maxTimestamp: Long,
    val minDurationSeconds: Int,
    val maxDurationSeconds: Int,
    val points: List<DurationChartPoint>,
)

internal data class DurationChartPoint(
    val sample: RouteSample,
    val xFraction: Float,
    val yFraction: Float,
)

/** The shared duration (Y) axis bounds for one or more charts shown together. */
internal data class DurationAxis(
    val minSeconds: Int,
    val maxSeconds: Int,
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
    val maxSeconds = groups.maxOf { group -> group.maxOf { it.durationSeconds } }
    if (groups.size == 1) {
        // A lone graph anchors at zero, so round the top up to a whole 10-minute
        // mark for a clean, readable scale.
        return DurationAxis(minSeconds = 0, maxSeconds = roundUpToAxisStep(maxSeconds))
    }
    val minSeconds = groups.minOf { group -> group.minOf { it.durationSeconds } }
    return DurationAxis(minSeconds = minSeconds, maxSeconds = maxSeconds)
}

// Zero-anchored axes round their top up to this step so the scale lands on a
// clean 10-minute gridline rather than an arbitrary sample value.
private const val AXIS_STEP_SECONDS = 10 * 60

private fun roundUpToAxisStep(seconds: Int): Int = ((seconds + AXIS_STEP_SECONDS - 1) / AXIS_STEP_SECONDS) * AXIS_STEP_SECONDS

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
        minDurationSeconds = axis.minSeconds,
        maxDurationSeconds = axis.maxSeconds,
        points =
            sortedSamples.map { sample ->
                DurationChartPoint(
                    sample = sample,
                    xFraction = fraction(sample.timestamp, minTimestamp, maxTimestamp),
                    yFraction = fraction(sample.durationSeconds.toLong(), axis.minSeconds.toLong(), axis.maxSeconds.toLong()),
                )
            },
    )
}

private fun fraction(
    value: Long,
    min: Long,
    max: Long,
): Float {
    val span = max - min
    return if (span <= 0L) {
        0.5f
    } else {
        ((value - min).toDouble() / span).toFloat()
    }
}
