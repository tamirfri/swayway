package com.swayway.domain

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals

class AppConfigTest {
    @Test
    fun defaultsMatchFirstRunTuning() {
        val config = AppConfig()
        assertEquals(DEFAULT_ACTIVATION_RADIUS_METERS, config.activationRadiusMeters)
        assertEquals(DEFAULT_CHECK_INTERVAL_MINUTES, config.checkIntervalMinutes)
        assertEquals(DEFAULT_ALERT_THRESHOLD_MINUTES, config.homeToWorkDurationTargetMinutes)
        assertEquals(DEFAULT_ALERT_THRESHOLD_MINUTES, config.workToHomeDurationTargetMinutes)
    }

    @ParameterizedTest
    @CsvSource(
        "HomeToWork, 24",
        "WorkToHome, 36",
    )
    fun durationTargetIsDirectionSpecific(
        direction: Direction,
        expectedMinutes: Int,
    ) {
        val config =
            AppConfig(
                homeToWorkDurationTargetMinutes = 24,
                workToHomeDurationTargetMinutes = 36,
            )

        assertEquals(expectedMinutes, config.durationTargetMinutesFor(direction))
    }

    @Test
    fun roundTripsThroughJson() {
        val config =
            AppConfig(
                homeLocation = Location(10.0, 20.0, "Home"),
                activationRadiusMeters = 150f,
            )
        assertEquals(config, Json.decodeFromString(Json.encodeToString(config)))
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
