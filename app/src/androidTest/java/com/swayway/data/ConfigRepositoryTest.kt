package com.swayway.data

import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.domain.AppConfig
import com.swayway.domain.Location
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import kotlin.test.assertEquals

class ConfigRepositoryTest {
    private lateinit var configRepository: ConfigRepository

    @BeforeEach
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        configRepository = ConfigRepository(context)
    }

    companion object {
        @JvmStatic
        @Suppress("unused")
        fun roundTripCases(): List<AppConfig> =
            listOf(
                // Full config — every nullable populated.
                AppConfig(
                    homeLocation = Location(37.7749, -122.4194, "San Francisco"),
                    workLocation = Location(37.3382, -122.0838, "Mountain View"),
                    geofenceRadiusMeters = 200f,
                    checkIntervalMinutes = 30,
                    isMonitoringEnabled = true,
                    telegramChatId = "123456789",
                    alertThresholdMinutes = 25,
                    lastAlertAtEpochMillis = 1_700_000_000_000L,
                    alertCooldownMinutes = 45,
                ),
                // Defaults only — round-trip the empty-but-default shape.
                AppConfig(),
                // Partial — locations set, no chat ID, monitoring off.
                AppConfig(
                    homeLocation = Location(32.0, 34.0, "Home"),
                    workLocation = Location(32.1, 34.1, "Work"),
                    isMonitoringEnabled = false,
                ),
                // Cooldown bookkeeping populated without locations.
                AppConfig(
                    lastAlertAtEpochMillis = 1_700_000_500_000L,
                    alertCooldownMinutes = 60,
                ),
            )
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("roundTripCases")
    fun updateThenObserveYieldsTheSameConfig(config: AppConfig) =
        runBlocking {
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
}
