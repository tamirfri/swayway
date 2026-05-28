package com.swayway.domain

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals

class DurationLabelsTest {
    @ParameterizedTest(name = "{0}s -> {1}")
    @CsvSource(
        "0,     0.0m",
        "1,     0.0m",
        "2,     0.0m",
        "3,     0.1m",
        "4,     0.1m",
        "5,     0.1m",
        "6,     0.1m",
        "7,     0.1m",
        "8,     0.1m",
        "9,     0.2m",
        "10,    0.2m",
        "59,    1.0m",
        "60,    1.0m",
        "1621,  27.0m",
        "1626,  27.1m",
        "1679,  28.0m",
    )
    fun sampleDurationsRoundToOneDecimalMinute(
        seconds: Int,
        expected: String,
    ) {
        assertEquals(expected, seconds.formatSampleDuration())
    }
}
