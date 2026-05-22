package com.swayway.domain

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class AppConfigTest {

    @Test
    fun testSerialization() {
        val config = AppConfig(
            homeLocation = Location(10.0, 20.0, "Home"),
            geofenceRadiusMeters = 150f
        )
        val jsonString = Json.encodeToString(config)
        val decodedConfig = Json.decodeFromString<AppConfig>(jsonString)

        assertEquals(config, decodedConfig)
    }

    @Test
    fun trimsBlankOptionalConfigValuesToNull() {
        data class TestCase(
            val input: String,
            val expected: String?
        )

        val testCases = listOf(
            TestCase(input = "", expected = null),
            TestCase(input = "   ", expected = null),
            TestCase(input = " 12345 ", expected = "12345")
        )

        testCases.forEach { tC ->
            assertEquals(tC.input, tC.expected, tC.input.trimToNull())
        }
    }
}
