package com.swayway.domain

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppConfigTest {
    @Test
    fun defaultsMatchFirstRunTuning() {
        val config = AppConfig()
        assertEquals(ACTIVATION_RADIUS_DEFAULT_METERS, config.activationRadiusMeters)
        assertEquals(MIN_CHECK_INTERVAL_DEFAULT_MINUTES, config.minCheckIntervalMinutes)
        assertEquals(MAX_CHECK_INTERVAL_DEFAULT_MINUTES, config.checkIntervalMinutes)
        assertEquals(LEGACY_DURATION_TARGET_DEFAULT_MINUTES, config.homeToWorkDurationTargetMinutes)
        assertEquals(LEGACY_DURATION_TARGET_DEFAULT_MINUTES, config.workToHomeDurationTargetMinutes)
        assertEquals(TimeWindow.ofHours(startHour = 8, endHour = 11), config.homeToWorkWindow)
        assertEquals(TimeWindow.ofHours(startHour = 16, endHour = 20), config.workToHomeWindow)
    }

    @Test
    fun roundTripsThroughJson() {
        val config =
            AppConfig(
                homeLocation = Location(10.0, 20.0, "Home"),
                activationRadiusMeters = 150f,
                minCheckIntervalMinutes = 2,
            )
        assertEquals(config, Json.decodeFromString(Json.encodeToString(config)))
    }

    @ParameterizedTest
    @EnumSource(Direction::class)
    fun commuteRouteSelectsEndpoints(direction: Direction) {
        val home = Location(10.0, 20.0, "Home")
        val work = Location(30.0, 40.0, "Work")
        val route = AppConfig(homeLocation = home, workLocation = work).commuteRoute(direction)

        val expected =
            when (direction) {
                Direction.HomeToWork -> CommuteRoute(origin = home, destination = work)
                Direction.WorkToHome -> CommuteRoute(origin = work, destination = home)
            }
        assertEquals(expected, route)
    }

    @ParameterizedTest
    @EnumSource(Direction::class)
    fun commuteRouteRequiresBothLocations(direction: Direction) {
        assertNull(AppConfig(homeLocation = Location(10.0, 20.0, "Home")).commuteRoute(direction))
    }

    @ParameterizedTest
    @CsvSource(
        // minInterval | maxInterval | expectedMin | expectedMax
        "0,  1, 1,  5",
        "3, 10, 3, 10",
        "9, 99, 5, 20",
    )
    fun checkIntervalBoundsAreCoerced(
        minCheckIntervalMinutes: Int,
        checkIntervalMinutes: Int,
        expectedMinMinutes: Int,
        expectedMaxMinutes: Int,
    ) {
        val config =
            AppConfig(
                minCheckIntervalMinutes = minCheckIntervalMinutes,
                checkIntervalMinutes = checkIntervalMinutes,
            )

        assertEquals(expectedMinMinutes.toLong(), config.minCheckDelay().inWholeMinutes)
        assertEquals(expectedMaxMinutes.toLong(), config.maxCheckDelay().inWholeMinutes)
    }

    @ParameterizedTest
    @CsvSource(
        "'',         ",
        "'   ',      ",
        "' 12345 ',  '12345'",
    )
    fun trimsBlankOptionalConfigValuesToNull(
        input: String,
        expected: String?,
    ) {
        assertEquals(expected, input.trimToNull())
    }
}
