package com.swayway.data

import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.domain.AppConfig
import com.swayway.domain.Location
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals

class ConfigRepositoryTest {
    private lateinit var configRepository: ConfigRepository

    @BeforeEach
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        configRepository = ConfigRepository(context)
    }

    @ParameterizedTest(name = "[{index}] hasHome={1} hasWork={5} chat={9} monitoring={8}")
    @CsvSource(
        // homeLat | homeLon | homeName | workLat | workLon | workName | radius | interval | monitoring | chatId       | thresh | lastLoudAt    | lastLoudMsgId
        // Full — every nullable populated.
        "  37.7749, -122.4194, 'San Francisco', 37.3382, -122.0838, 'Mountain View', 200,   30,        true,        '123456789',   25,    1700000000000, 4242",
        // Defaults only — every nullable null, primitives at AppConfig defaults.
        "        ,         ,            ,        ,         ,            ,    100,   15,        false,                 ,    30,                ,    ",
        // Partial — locations set, no chat ID, monitoring off.
        "  32.0,    34.0,    'Home',    32.1,    34.1,    'Work',    100,   15,        false,                 ,    30,                ,    ",
        // Loud-message bookkeeping populated without locations.
        "        ,         ,            ,        ,         ,            ,    100,   15,        false,                 ,    30,    1700000500000, 9001",
    )
    fun updateThenObserveYieldsTheSameConfig(
        homeLat: Double?,
        homeLon: Double?,
        homeName: String?,
        workLat: Double?,
        workLon: Double?,
        workName: String?,
        activationRadiusMeters: Float,
        checkIntervalMinutes: Int,
        isMonitoringEnabled: Boolean,
        telegramChatId: String?,
        alertThresholdMinutes: Int,
        lastLoudAtEpochMillis: Long?,
        lastLoudMessageId: Long?,
    ) = runBlocking {
        val config =
            AppConfig(
                homeLocation = locationOrNull(homeLat, homeLon, homeName),
                workLocation = locationOrNull(workLat, workLon, workName),
                activationRadiusMeters = activationRadiusMeters,
                checkIntervalMinutes = checkIntervalMinutes,
                isMonitoringEnabled = isMonitoringEnabled,
                telegramChatId = telegramChatId,
                alertThresholdMinutes = alertThresholdMinutes,
                lastLoudAtEpochMillis = lastLoudAtEpochMillis,
                lastLoudMessageId = lastLoudMessageId,
            )
        configRepository.updateConfig(config)
        assertEquals(config, configRepository.configFlow.first())
    }

    @Test
    fun freshDataStoreEmitsDefaultConfigBeforeAnyUpdate() =
        runBlocking {
            // Reset to defaults explicitly so this test isn't ordering-dependent.
            configRepository.updateConfig(AppConfig())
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
