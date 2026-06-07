package com.swayway.data

import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.domain.AppConfig
import com.swayway.domain.Location
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals

class ConfigRepositoryTest {
    private lateinit var configRepository: ConfigRepository

    @BeforeEach
    fun setup() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            configRepository = ConfigRepository(context)
            // Reset DataStore to defaults so cases are isolation-safe regardless
            // of JUnit 5's non-deterministic test ordering.
            configRepository.updateConfig(AppConfig())
        }

    @AfterEach
    fun tearDown() =
        runBlocking {
            configRepository.updateConfig(AppConfig())
        }

    @ParameterizedTest(name = "[{index}] home={2} work={5} chat={10} monitoring={9}")
    @CsvSource(
        // homeLat | homeLon | homeName | workLat | workLon | workName | radius | minInterval | maxInterval | monitoring | chatId       | h2wTarget | w2hTarget
        // Full — every nullable populated. Radius and interval at the
        // upper end of the valid UI range.
        "  37.7749, -122.4194, 'San Francisco', 37.3382, -122.0838, 'Mountain View', 5000,  5,           20,          true,        '123456789',   25,  35",
        // Defaults only — every nullable null, primitives at AppConfig defaults.
        "        ,         ,            ,        ,         ,            ,    3000,  1,           10,          false,                 ,    30,  30",
        // Partial — locations set, no chat ID, monitoring off. Min radius/interval.
        "  32.0,    34.0,    'Home',    32.1,    34.1,    'Work',    2000,  1,           5,           false,                 ,    30,  20",
    )
    fun updateThenObserveYieldsTheSameConfig(
        homeLat: Double?,
        homeLon: Double?,
        homeName: String?,
        workLat: Double?,
        workLon: Double?,
        workName: String?,
        activationRadiusMeters: Float,
        minCheckIntervalMinutes: Int,
        checkIntervalMinutes: Int,
        isMonitoringEnabled: Boolean,
        telegramChatId: String?,
        homeToWorkDurationTargetMinutes: Int,
        workToHomeDurationTargetMinutes: Int,
    ) = runBlocking {
        val config =
            AppConfig(
                homeLocation = locationOrNull(homeLat, homeLon, homeName),
                workLocation = locationOrNull(workLat, workLon, workName),
                activationRadiusMeters = activationRadiusMeters,
                minCheckIntervalMinutes = minCheckIntervalMinutes,
                checkIntervalMinutes = checkIntervalMinutes,
                isMonitoringEnabled = isMonitoringEnabled,
                telegramChatId = telegramChatId,
                homeToWorkDurationTargetMinutes = homeToWorkDurationTargetMinutes,
                workToHomeDurationTargetMinutes = workToHomeDurationTargetMinutes,
            )
        configRepository.updateConfig(config)
        assertEquals(config, configRepository.configFlow.first())
    }

    @Test
    fun freshDataStoreEmitsDefaultConfigBeforeAnyUpdate() =
        runBlocking {
            assertEquals(AppConfig(), configRepository.configFlow.first())
        }

    private fun locationOrNull(
        lat: Double?,
        lon: Double?,
        name: String?,
    ): Location? {
        if (lat == null || lon == null || name.isNullOrBlank()) return null
        return Location(latitude = lat, longitude = lon, name = name)
    }
}
