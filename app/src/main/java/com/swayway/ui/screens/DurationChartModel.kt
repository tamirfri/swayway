package com.swayway.ui.screens

import com.swayway.domain.RouteSample
import kotlin.math.ceil

internal data class DurationChartModel(
    val minTimestamp: Long,
    val maxTimestamp: Long,
    val minDurationMinutes: Float,
    val maxDurationMinutes: Float,
    val points: List<DurationChartPoint>,
)

internal data class DurationChartPoint(
    val sample: RouteSample,
    val xFraction: Float,
    val yFraction: Float,
)

/** The shared duration (Y) axis bounds, in minutes, for one or more charts shown together. */
internal data class DurationAxis(
    val minMinutes: Float,
    val maxMinutes: Float,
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
    val maxMinutes = groups.maxOf { group -> group.maxOf { it.durationSeconds } }.secondsToMinutes()
    if (groups.size == 1) {
        // A lone graph anchors at zero, so round the top up to a whole 10-minute
        // mark for a clean, readable scale.
        return DurationAxis(minMinutes = 0f, maxMinutes = roundUpToAxisStep(maxMinutes))
    }
    val minMinutes = groups.minOf { group -> group.minOf { it.durationSeconds } }.secondsToMinutes()
    return DurationAxis(minMinutes = minMinutes, maxMinutes = maxMinutes)
}

// Zero-anchored axes round their top up to this step (minutes) so the scale
// lands on a clean 10-minute gridline rather than an arbitrary sample value.
private const val AXIS_STEP_MINUTES = 10f

private fun roundUpToAxisStep(minutes: Float): Float = ceil(minutes / AXIS_STEP_MINUTES) * AXIS_STEP_MINUTES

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
        minDurationMinutes = axis.minMinutes,
        maxDurationMinutes = axis.maxMinutes,
        points =
            sortedSamples.map { sample ->
                DurationChartPoint(
                    sample = sample,
                    xFraction = fraction(sample.timestamp.toDouble(), minTimestamp.toDouble(), maxTimestamp.toDouble()),
                    yFraction =
                        fraction(
                            sample.durationSeconds.secondsToMinutes().toDouble(),
                            axis.minMinutes.toDouble(),
                            axis.maxMinutes.toDouble(),
                        ),
                )
            },
    )
}

// The chart works in minutes so axes and point positions share one unit.
private const val SECONDS_PER_MINUTE = 60f

private fun Int.secondsToMinutes(): Float = this / SECONDS_PER_MINUTE

private fun fraction(
    value: Double,
    min: Double,
    max: Double,
): Float {
    val span = max - min
    return if (span <= 0.0) {
        0.5f
    } else {
        ((value - min) / span).toFloat()
    }
}
