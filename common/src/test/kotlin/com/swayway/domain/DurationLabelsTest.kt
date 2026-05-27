package com.swayway.domain

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals

class DurationLabelsTest {
    @ParameterizedTest(name = "{0}s -> {1}")
    @CsvSource(
        "0,     0m 0s",
        "1,     0m 1s",
        "59,    0m 59s",
        "60,    1m 0s",
        "1261, 21m 1s",
    )
    fun sampleDurationsAlwaysIncludeSeconds(
        seconds: Int,
        expected: String,
    ) {
        assertEquals(expected, seconds.formatSampleDuration())
    }
}
