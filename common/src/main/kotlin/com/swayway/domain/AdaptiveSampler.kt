package com.swayway.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class AdaptiveSampler(
    private val minDelay: Duration = 1.minutes,
    private val maxDelay: Duration = 10.minutes,
) {
    init {
        require(!minDelay.isNegative()) { "minDelay must be non-negative" }
        require(maxDelay >= minDelay) { "maxDelay must be greater than or equal to minDelay" }
    }

    fun calculateNextDelay(
        routeDuration: Duration?,
        threshold: Duration,
    ): Duration {
        if (routeDuration == null) return maxDelay

        val rawDelay = routeDuration - threshold
        if (rawDelay <= Duration.ZERO) return minDelay

        return rawDelay.coerceIn(minDelay, maxDelay)
    }

    fun calculateNextDelayMinutes(
        durationString: String?,
        thresholdMinutes: Int,
    ): Double {
        val routeDuration = durationString?.toGoogleDurationOrNull()
        return calculateNextDelay(routeDuration, thresholdMinutes.minutes)
            .inWholeSeconds / 60.0
    }
}

fun String.toGoogleDurationOrNull(): Duration? {
    if (!endsWith("s")) return null
    val seconds = removeSuffix("s").toDoubleOrNull() ?: return null
    return seconds.seconds
}

private fun Duration.coerceIn(
    minimumValue: Duration,
    maximumValue: Duration,
): Duration =
    when {
        this < minimumValue -> minimumValue
        this > maximumValue -> maximumValue
        else -> this
    }
