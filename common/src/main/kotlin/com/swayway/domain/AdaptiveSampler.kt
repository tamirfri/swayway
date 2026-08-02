package com.swayway.domain

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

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
}
