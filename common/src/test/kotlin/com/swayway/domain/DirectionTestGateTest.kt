package com.swayway.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DirectionTestGateTest {
    private val home = Location(latitude = 32.0853, longitude = 34.7818, name = "Home")
    private val work = Location(latitude = 32.1133, longitude = 34.8044, name = "Work")
    private val readyConfig =
        AppConfig(
            homeLocation = home,
            workLocation = work,
            isMonitoringEnabled = true,
            telegramChatId = "12345",
            activationRadiusMeters = 3000f,
        )
    private val readySecrets = "google-key" to "telegram-token"
    private val nearHome = Coordinates(latitude = 32.0853, longitude = 34.7818)
    private val nearWork = Coordinates(latitude = 32.1133, longitude = 34.8044)
    private val acrossTown = Coordinates(latitude = 32.2000, longitude = 34.9000) // ~15 km away

    @Test
    fun monitoringPausedShortCircuitsBeforeAnythingElse() {
        val cfg = readyConfig.copy(isMonitoringEnabled = false)
        val result =
            directionTestGate(
                cfg = cfg,
                direction = Direction.HomeToWork,
                currentLocation = nearHome,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertEquals(DirectionTestResult.MonitoringPaused, result)
    }

    @ParameterizedTest
    @EnumSource(Direction::class)
    fun missingHomeOrWorkSurfacesMissingLocation(direction: Direction) {
        val cfg = readyConfig.copy(homeLocation = null)
        val result =
            directionTestGate(
                cfg = cfg,
                direction = direction,
                currentLocation = nearHome,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertEquals(DirectionTestResult.MissingLocation, result)
    }

    @Test
    fun missingDestinationAlsoTriggersMissingLocation() {
        val cfg = readyConfig.copy(workLocation = null)
        val result =
            directionTestGate(
                cfg = cfg,
                direction = Direction.HomeToWork,
                currentLocation = nearHome,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertEquals(DirectionTestResult.MissingLocation, result)
    }

    @Test
    fun nullCurrentLocationSurfacesLocationUnavailable() {
        val result =
            directionTestGate(
                cfg = readyConfig,
                direction = Direction.HomeToWork,
                currentLocation = null,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertEquals(DirectionTestResult.LocationUnavailable, result)
    }

    @Test
    fun outOfRadiusReportsDistanceAndOriginName() {
        val result =
            directionTestGate(
                cfg = readyConfig,
                direction = Direction.HomeToWork,
                currentLocation = acrossTown,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertIs<DirectionTestResult.OutsideRadius>(result)
        assertTrue(result.distanceMeters > 3000, "expected >3000 m from Home; got ${result.distanceMeters}")
        assertEquals(3000, result.radiusMeters)
        assertEquals("Home", result.originName)
    }

    @Test
    fun outOfRadiusUsesWorkAsOriginForWorkToHome() {
        // Direction reverses which place is the trip's *origin*. Tests that
        // the gate picks the right one.
        val result =
            directionTestGate(
                cfg = readyConfig,
                direction = Direction.WorkToHome,
                currentLocation = acrossTown,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertIs<DirectionTestResult.OutsideRadius>(result)
        assertEquals("Work", result.originName)
    }

    @Test
    fun outsideRadiusFallsBackToOriginPlaceholderWhenNameBlank() {
        val cfg = readyConfig.copy(homeLocation = home.copy(name = ""))
        val result =
            directionTestGate(
                cfg = cfg,
                direction = Direction.HomeToWork,
                currentLocation = acrossTown,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertIs<DirectionTestResult.OutsideRadius>(result)
        assertEquals("origin", result.originName)
    }

    @Test
    fun missingGoogleKeySurfacesMissingSecrets() {
        val result =
            directionTestGate(
                cfg = readyConfig,
                direction = Direction.HomeToWork,
                currentLocation = nearHome,
                googleRoutesKey = null,
                telegramBotToken = readySecrets.second,
            )
        assertEquals(DirectionTestResult.MissingSecrets, result)
    }

    @Test
    fun missingTelegramTokenSurfacesMissingSecrets() {
        val result =
            directionTestGate(
                cfg = readyConfig,
                direction = Direction.HomeToWork,
                currentLocation = nearHome,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = "  ",
            )
        assertEquals(DirectionTestResult.MissingSecrets, result)
    }

    @Test
    fun missingChatIdSurfacesMissingSecrets() {
        val cfg = readyConfig.copy(telegramChatId = null)
        val result =
            directionTestGate(
                cfg = cfg,
                direction = Direction.HomeToWork,
                currentLocation = nearHome,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertEquals(DirectionTestResult.MissingSecrets, result)
    }

    @ParameterizedTest
    @EnumSource(Direction::class)
    fun allGatesPassReturnsNull(direction: Direction) {
        val current = if (direction == Direction.HomeToWork) nearHome else nearWork
        val result =
            directionTestGate(
                cfg = readyConfig,
                direction = direction,
                currentLocation = current,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertNull(result, "expected gate to pass for $direction")
    }

    @Test
    fun gateOrderMonitoringBeatsLocation() {
        // If both monitoring-paused AND missing-location apply, monitoring
        // wins because that gate runs first. Pinning the priority.
        val cfg = readyConfig.copy(isMonitoringEnabled = false, homeLocation = null, workLocation = null)
        val result =
            directionTestGate(
                cfg = cfg,
                direction = Direction.HomeToWork,
                currentLocation = nearHome,
                googleRoutesKey = readySecrets.first,
                telegramBotToken = readySecrets.second,
            )
        assertEquals(DirectionTestResult.MonitoringPaused, result)
    }

    @Test
    fun gateOrderRadiusBeatsSecrets() {
        // If both out-of-radius AND missing-secrets apply, radius wins
        // because that gate runs first (same ordering: nearer-to-user issues
        // first, then service issues).
        val result =
            directionTestGate(
                cfg = readyConfig,
                direction = Direction.HomeToWork,
                currentLocation = acrossTown,
                googleRoutesKey = null,
                telegramBotToken = null,
            )
        assertIs<DirectionTestResult.OutsideRadius>(result)
    }
}
