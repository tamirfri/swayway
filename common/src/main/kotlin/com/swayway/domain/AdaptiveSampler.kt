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
        if (rawDelay <= Duration.ZERO) return maxDelay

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

/**
 * One shared explanation surfaced behind both ⓘ buttons that mention the
 * "Max Check Interval" — the Config slider and the Dashboard's "Next Sample".
 * One source of truth so the two screens never drift in vocabulary or
 * algorithm description. **markers** wrap project terms; the UI layer
 * renders them as bold (this module stays Compose-free).
 */
const val MAX_CHECK_INTERVAL_LABEL: String = "Max Check Interval"

const val ADAPTIVE_SAMPLING_INFO_TITLE: String = "Adaptive sampling"

const val ADAPTIVE_SAMPLING_INFO_BODY: String =
    "***$MAX_CHECK_INTERVAL_LABEL*** is the longest gap SwayWay will wait between two route checks. " +
        "Inside a **watch window**, the adaptive sampler picks the next check from the route duration " +
        "and your **alert threshold**:\n" +
        "• If the route is already below the threshold, or the duration is unavailable, it waits " +
        "the full ***$MAX_CHECK_INTERVAL_LABEL***.\n" +
        "• If traffic is above the threshold, it checks sooner — around when the route could cross " +
        "back, clamped between 1 minute and ***$MAX_CHECK_INTERVAL_LABEL***.\n" +
        "Outside watch windows, it sleeps until the next window."
