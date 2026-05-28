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

internal fun durationChartModel(samples: List<RouteSample>): DurationChartModel? {
    if (samples.isEmpty()) {
        return null
    }

    val sortedSamples = samples.sortedBy { it.timestamp }
    val minTimestamp = sortedSamples.first().timestamp
    val maxTimestamp = sortedSamples.last().timestamp
    val minDuration = sortedSamples.minOf { it.durationSeconds }
    val maxDuration = sortedSamples.maxOf { it.durationSeconds }

    return DurationChartModel(
        minTimestamp = minTimestamp,
        maxTimestamp = maxTimestamp,
        minDurationSeconds = minDuration,
        maxDurationSeconds = maxDuration,
        points =
            sortedSamples.map { sample ->
                DurationChartPoint(
                    sample = sample,
                    xFraction = fraction(sample.timestamp, minTimestamp, maxTimestamp),
                    yFraction = fraction(sample.durationSeconds, minDuration, maxDuration),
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

private fun fraction(
    value: Int,
    min: Int,
    max: Int,
): Float {
    val span = max - min
    return if (span <= 0) {
        0.5f
    } else {
        (value - min).toFloat() / span
    }
}
