package com.swayway.ui.screens

import com.swayway.domain.Direction
import com.swayway.domain.DirectionTestResult
import com.swayway.domain.Location
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConfigScreenTest {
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
    fun successMessageAlwaysIncludesSeconds() {
        assertEquals(
            "21m 0s ✅",
            DirectionTestResult.Success(durationSeconds = 21 * 60).userMessage(Direction.HomeToWork),
        )
    }

    @Test
    fun mapTapAtCenterKeepsLocation() {
        val location = Location(latitude = 32.1191375, longitude = 34.8028928, name = "Home")

        val adjusted =
            assertNotNull(
                adjustedLocationForMapTap(
                    location = location,
                    tapX = 300f,
                    tapY = 120f,
                    widthPx = 600,
                    heightPx = 240,
                ),
            )

        assertEquals(location.latitude, adjusted.latitude, absoluteTolerance = 0.0000001)
        assertEquals(location.longitude, adjusted.longitude, absoluteTolerance = 0.0000001)
        assertEquals(location.name, adjusted.name)
    }

    @Test
    fun mapTapMovesLocationInExpectedDirection() {
        val location = Location(latitude = 32.1191375, longitude = 34.8028928, name = "Home")

        val adjusted =
            assertNotNull(
                adjustedLocationForMapTap(
                    location = location,
                    tapX = 600f,
                    tapY = 0f,
                    widthPx = 600,
                    heightPx = 240,
                ),
            )

        assertTrue(adjusted.latitude > location.latitude)
        assertTrue(adjusted.longitude > location.longitude)
        assertEquals(location.name, adjusted.name)
    }

    @Test
    fun mapTapRejectsEmptySize() {
        assertNull(
            adjustedLocationForMapTap(
                location = Location(latitude = 32.1191375, longitude = 34.8028928, name = "Home"),
                tapX = 0f,
                tapY = 0f,
                widthPx = 0,
                heightPx = 240,
            ),
        )
    }
}
