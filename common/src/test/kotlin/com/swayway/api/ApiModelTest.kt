package com.swayway.api

import com.swayway.api.google.LatLng
import com.swayway.api.google.Route
import com.swayway.api.google.RoutesResponse
import com.swayway.api.google.trafficAwareDrivingRoutesRequest
import com.swayway.api.telegram.SendMessageRequest
import com.swayway.api.telegram.TelegramResponse
import com.swayway.api.telegram.TelegramUser
import com.swayway.api.telegram.telegramBotChatUrl
import com.swayway.api.telegram.telegramMethodUrl
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

class ApiModelTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    private val retrofitJson = Json { ignoreUnknownKeys = true }

    @Test
    fun routeRequestsUseMapsGradeTrafficAwareDriving() {
        val request =
            trafficAwareDrivingRoutesRequest(
                origin = LatLng(32.0853, 34.7818),
                destination = LatLng(32.0838, 34.7998),
            )

        assertEquals("DRIVE", request.travelMode)
        assertEquals("TRAFFIC_AWARE_OPTIMAL", request.routingPreference)
        assertFalse(request.computeAlternativeRoutes)
    }

    @Test
    fun routeRequestsSerializeTrafficFieldsWithRetrofitEncoding() {
        val request =
            trafficAwareDrivingRoutesRequest(
                origin = LatLng(32.0853, 34.7818),
                destination = LatLng(32.0838, 34.7998),
            )
        val encoded = retrofitJson.encodeToString(request)

        assertTrue(encoded.contains(""""travelMode":"DRIVE""""))
        assertTrue(encoded.contains(""""routingPreference":"TRAFFIC_AWARE_OPTIMAL""""))
        assertFalse(encoded.contains("trafficModel"))
        assertFalse(encoded.contains("departureTime"))
    }

    @Test
    fun routeRequestsSerializeFutureDepartureTimeWhenProvided() {
        val request =
            trafficAwareDrivingRoutesRequest(
                origin = LatLng(32.0853, 34.7818),
                destination = LatLng(32.0838, 34.7998),
                departureTime = Instant.parse("2026-06-07T06:45:00Z"),
            )
        val encoded = retrofitJson.encodeToString(request)

        assertTrue(encoded.contains(""""departureTime":"2026-06-07T06:45:00Z""""))
    }

    @Test
    fun parsesRoutesResponses() {
        val response =
            json.decodeFromString<RoutesResponse>(
                """
                {
                  "routes": [
                    {
                      "duration": "1500s",
                      "staticDuration": "1200s",
                      "distanceMeters": 9000,
                      "localizedValues": {}
                    }
                  ]
                }
                """.trimIndent(),
            )

        assertEquals(
            RoutesResponse(
                routes =
                    listOf(
                        Route(
                            duration = "1500s",
                            staticDuration = "1200s",
                            distanceMeters = 9000,
                        ),
                    ),
            ),
            response,
        )
    }

    @ParameterizedTest
    @CsvSource(
        "90s,   90000",
        "1.5s,   1500",
    )
    fun parsesGoogleRouteDurations(
        encoded: String,
        expectedMillis: Long,
    ) {
        val route = Route(duration = encoded, staticDuration = encoded)

        assertEquals(expectedMillis.milliseconds, route.parsedDuration)
        assertEquals(expectedMillis.milliseconds, route.parsedStaticDuration)
    }

    @ParameterizedTest
    @CsvSource(
        "90",
        "s",
        "abc",
    )
    fun rejectsMalformedGoogleRouteDurations(encoded: String) {
        val route = Route(duration = encoded, staticDuration = encoded)

        assertNull(route.parsedDuration)
        assertNull(route.parsedStaticDuration)
    }

    @Test
    fun missingGoogleRouteDurationsStayNull() {
        val route = Route()

        assertNull(route.parsedDuration)
        assertNull(route.parsedStaticDuration)
    }

    @ParameterizedTest(name = "[{index}] silent={2}")
    @CsvSource(
        // chatId | text          | silent | expected JSON
        "123,      'Route ready',  false,  '{\"chat_id\":\"123\",\"text\":\"Route ready\",\"disable_notification\":false}'",
        "123,      'sample',       true,   '{\"chat_id\":\"123\",\"text\":\"sample\",\"disable_notification\":true}'",
    )
    fun formatsTelegramSendMessageRequests(
        chatId: String,
        text: String,
        silent: Boolean,
        expected: String,
    ) {
        val request = SendMessageRequest(chat_id = chatId, text = text, disable_notification = silent)
        assertEquals(expected, json.encodeToString(request))
    }

    @Test
    fun parsesTelegramGetMeResponse() {
        val response =
            json.decodeFromString<TelegramResponse<TelegramUser>>(
                """
                {
                  "ok": true,
                  "result": {
                    "id": 12345,
                    "is_bot": true,
                    "first_name": "SwayWay",
                    "username": "swayway_test_bot",
                    "can_join_groups": true
                  }
                }
                """.trimIndent(),
            )

        assertTrue(response.ok)
        assertEquals(12345L, response.result?.id)
        assertEquals("swayway_test_bot", response.result?.username)
    }

    @Test
    fun formatsTelegramMethodUrls() {
        assertEquals(
            "https://api.telegram.org/bot123:abc/sendMessage",
            telegramMethodUrl(" 123:abc ", "sendMessage"),
        )
    }

    @Test
    fun formatsTelegramBotChatUrls() {
        assertEquals(
            "https://t.me/swayway_test_bot",
            telegramBotChatUrl(" @swayway_test_bot "),
        )
    }
}
