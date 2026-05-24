package com.swayway.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.domain.AppConfig
import com.swayway.domain.Location
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConfigRepositoryTest {
    private lateinit var configRepository: ConfigRepository

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        configRepository = ConfigRepository(context)
    }

    @Test
    fun testUpdateAndGetConfig() =
        runBlocking {
            val testConfig =
                AppConfig(
                    homeLocation = Location(37.7749, -122.4194, "San Francisco"),
                    workLocation = Location(37.3382, -122.0838, "Mountain View"),
                    geofenceRadiusMeters = 200f,
                    checkIntervalMinutes = 30,
                    isMonitoringEnabled = true,
                    telegramChatId = "123456789",
                )

            configRepository.updateConfig(testConfig)

            val retrievedConfig = configRepository.configFlow.first()

            assertEquals(testConfig, retrievedConfig)
        }
}
