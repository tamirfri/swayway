package com.swayway.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class AdaptiveSamplerTest {

    private val sampler = AdaptiveSampler(
        minDelay = 1.minutes,
        maxDelay = 10.minutes
    )

    @Test
    fun calculatesNextDelay() {
        data class TestCase(
            val desc: String,
            val routeDuration: Duration?,
            val threshold: Duration,
            val expected: Duration
        )

        val testCases = listOf(
            TestCase(
                desc = "at threshold clamps to minimum delay",
                routeDuration = 30.minutes,
                threshold = 30.minutes,
                expected = 1.minutes
            ),
            TestCase(
                desc = "slightly above threshold clamps to minimum delay",
                routeDuration = 30.minutes + 30.seconds,
                threshold = 30.minutes,
                expected = 1.minutes
            ),
            TestCase(
                desc = "far above threshold clamps to maximum delay",
                routeDuration = 45.minutes,
                threshold = 30.minutes,
                expected = 10.minutes
            ),
            TestCase(
                desc = "fractional delay is preserved",
                routeDuration = 31.minutes + 30.seconds,
                threshold = 30.minutes,
                expected = 90.seconds
            ),
            TestCase(
                desc = "missing route duration uses maximum delay",
                routeDuration = null,
                threshold = 30.minutes,
                expected = 10.minutes
            )
        )

        testCases.forEach { tC ->
            assertEquals(tC.desc, tC.expected, sampler.calculateNextDelay(tC.routeDuration, tC.threshold))
        }
    }

    @Test
    fun parsesGoogleDurationStrings() {
        data class TestCase(
            val input: String,
            val expected: Duration?
        )

        val testCases = listOf(
            TestCase(input = "90s", expected = 90.seconds),
            TestCase(input = "1.5s", expected = 1500.milliseconds),
            TestCase(input = "90", expected = null),
            TestCase(input = "s", expected = null),
            TestCase(input = "abc", expected = null)
        )

        testCases.forEach { tC ->
            assertEquals(tC.input, tC.expected, tC.input.toGoogleDurationOrNull())
        }
    }
}
