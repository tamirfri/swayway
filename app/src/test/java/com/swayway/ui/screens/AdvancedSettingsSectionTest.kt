package com.swayway.ui.screens

import com.swayway.domain.Direction
import com.swayway.domain.DirectionTestResult
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals

class AdvancedSettingsSectionTest {
    @ParameterizedTest(name = "{0}m -> {1}")
    @CsvSource(
        "0, 0 m",
        "999, 999 m",
        "1000, 1 km",
        "1500, 1.5 km",
        "17631, 17.6 km",
        "3000, 3 km",
    )
    fun formatDistanceUsesMetersBelowOneKilometerAndOneDecimalKilometers(
        meters: Int,
        expected: String,
    ) {
        assertEquals(expected, meters.formatDistance())
    }

    @Test
    fun outsideRadiusMessagePointsHomeToWorkTowardHome() {
        val result =
            DirectionTestResult.OutsideRadius(
                distanceMeters = 17_631,
                radiusMeters = 3_000,
                originName = "Ha-Tirosh St 4",
            )

        assertEquals(
            "17.6 km from Home (radius 3 km). Get closer to Home.",
            result.userMessage(Direction.HomeToWork),
        )
    }

    @Test
    fun outsideRadiusMessagePointsWorkToHomeTowardWork() {
        val result =
            DirectionTestResult.OutsideRadius(
                distanceMeters = 999,
                radiusMeters = 500,
                originName = "Dubnov St 7",
            )

        assertEquals(
            "999 m from Work (radius 500 m). Get closer to Work.",
            result.userMessage(Direction.WorkToHome),
        )
    }

    @Test
    fun successMessageShowsOneDecimalMinute() {
        assertEquals(
            "21.0m ✅",
            DirectionTestResult.Success(durationSeconds = 21 * 60).userMessage(Direction.HomeToWork),
        )
    }
}
