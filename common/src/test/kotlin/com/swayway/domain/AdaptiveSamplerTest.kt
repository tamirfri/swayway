package com.swayway.domain

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class AdaptiveSamplerTest {
    private val sampler =
        AdaptiveSampler(
            minDelay = 1.minutes,
            maxDelay = 10.minutes,
        )

    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource(
        "at threshold clamps to minimum delay,        1800, 1800,    60",
        "slightly above threshold clamps to min,      1830, 1800,    60",
        "far above threshold clamps to maximum delay, 2700, 1800,   600",
        "fractional delay is preserved,               1890, 1800,    90",
        "missing route duration uses maximum delay,      , 1800,   600",
    )
    fun calculatesNextDelay(
        @Suppress("UNUSED_PARAMETER") desc: String,
        routeSeconds: Int?,
        thresholdSeconds: Int,
        expectedSeconds: Int,
    ) {
        val routeDuration: Duration? = routeSeconds?.seconds
        val threshold = thresholdSeconds.seconds
        val expected = expectedSeconds.seconds

        assertEquals(expected, sampler.calculateNextDelay(routeDuration, threshold))
    }

    @ParameterizedTest
    @CsvSource(
        "90s,   90000",
        "1.5s,   1500",
        "90,         ",
        "s,          ",
        "abc,        ",
    )
    fun parsesGoogleDurationStrings(
        input: String,
        expectedMillis: Long?,
    ) {
        val expected: Duration? = expectedMillis?.milliseconds
        assertEquals(expected, input.toGoogleDurationOrNull())
    }
}
