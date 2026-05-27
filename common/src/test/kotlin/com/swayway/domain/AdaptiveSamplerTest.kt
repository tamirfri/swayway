package com.swayway.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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

    @ParameterizedTest(name = "[{index}] route={0}s, threshold={1}s -> {2}s")
    @CsvSource(
        // route(s) | threshold(s) | expected(s)
        // Below or at threshold backs off to the upper limit.
        "  1500,      1800,          600",
        "  1800,      1800,          600",
        // Slightly above threshold clamps to min.
        "  1830,      1800,           60",
        // Far above threshold clamps to maximum delay.
        "  2700,      1800,          600",
        // Fractional delay is preserved.
        "  1890,      1800,           90",
        // Missing route duration uses maximum delay.
        "      ,      1800,          600",
    )
    fun calculatesNextDelay(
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

    @Test
    fun preservesSubSecondGranularityInClampedDelays() {
        // Google Routes responses can return fractional-second durations
        // (e.g. "1890.5s"); the sampler must not floor sub-second components
        // when the rawDelay falls between minDelay and maxDelay.
        val routeDuration = 1890.seconds + 500.milliseconds
        val threshold = 1800.seconds

        val expected = 90.seconds + 500.milliseconds
        assertEquals(expected, sampler.calculateNextDelay(routeDuration, threshold))
    }

    @ParameterizedTest(name = "[{index}] min={0}s max={1}s")
    @CsvSource(
        // minDelay(s) | maxDelay(s)
        // Negative min delay is never schedulable.
        " -1,  60",
        // Max must not be lower than min.
        " 60,  30",
    )
    fun rejectsInvalidDelayBounds(
        minSeconds: Long,
        maxSeconds: Long,
    ) {
        assertFailsWith<IllegalArgumentException> {
            AdaptiveSampler(
                minDelay = minSeconds.seconds,
                maxDelay = maxSeconds.seconds,
            )
        }
    }

    @ParameterizedTest(name = "[{index}] duration={0} threshold={1} -> {2}m")
    @CsvSource(
        // duration | thresholdMinutes | expectedMinutes
        // Null/invalid Routes duration falls back to max delay.
        "       ,     30,              10.0",
        "broken,      30,              10.0",
        // At or below threshold backs off to the upper limit.
        "1500s,       30,              10.0",
        "1800s,       30,              10.0",
        // Fractional minutes are preserved through the string adapter.
        "1890s,       30,               1.5",
    )
    fun calculatesNextDelayMinutesFromGoogleDurationStrings(
        durationString: String?,
        thresholdMinutes: Int,
        expectedMinutes: Double,
    ) {
        assertEquals(
            expectedMinutes,
            sampler.calculateNextDelayMinutes(durationString, thresholdMinutes),
        )
    }
}
