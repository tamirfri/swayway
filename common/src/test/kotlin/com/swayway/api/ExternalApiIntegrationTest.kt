package com.swayway.api

import com.swayway.api.factory.ApiClientFactory
import com.swayway.api.google.LatLng
import com.swayway.api.google.LocationContainer
import com.swayway.api.google.Waypoint
import com.swayway.api.google.trafficAwareDrivingRoutesRequest
import com.swayway.api.telegram.telegramMethodUrl
import com.swayway.domain.toGoogleDurationOrNull
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.fail
import retrofit2.HttpException
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ExternalApiIntegrationTest {
    /**
     * Google Routes burns billable quota on every call. Gate behind the
     * explicit opt-in flag *plus* presence of an API key so a fresh
     * checkout never touches a paid endpoint by accident.
     */
    @Test
    fun googleRoutesReturnsTrafficAwareDuration() =
        runBlocking {
            val apiKey = requiredPaidEndpointEnv("SWAYWAY_GOOGLE_ROUTES_API_KEY")
            val response =
                runExternalCall("Google Routes") {
                    ApiClientFactory.createGoogleRoutesApi().computeRoutes(
                        apiKey = apiKey,
                        request =
                            trafficAwareDrivingRoutesRequest(
                                origin = Waypoint(LocationContainer(LatLng(32.0853, 34.7818))),
                                destination = Waypoint(LocationContainer(LatLng(32.0838, 34.7998))),
                            ),
                    )
                }

            val route = response.routes.firstOrNull()
            assertNotNull(route)
            assertTrue((route?.duration?.toGoogleDurationOrNull()?.inWholeSeconds ?: 0) > 0)
            assertTrue((route?.distanceMeters ?: 0) > 0)
        }

    /**
     * Telegram getMe is free and unrate-limited. Skip only if no bot token
     * is configured (no SWAYWAY_RUN_NETWORK_TESTS flag needed).
     */
    @Test
    fun telegramGetMeValidatesBotToken() =
        runBlocking {
            val botToken = freeEndpointEnv("SWAYWAY_TELEGRAM_BOT_TOKEN") ?: return@runBlocking
            val response =
                runExternalCall("Telegram getMe") {
                    ApiClientFactory.createTelegramApi().getMe(telegramMethodUrl(botToken, "getMe"))
                }

            assertTrue(response.ok)
            assertTrue(response.result?.is_bot == true)
            assertNotNull(response.result?.id)
        }

    /** Required for endpoints that cost money or burn quota. */
    private fun requiredPaidEndpointEnv(name: String): String {
        check(System.getenv("SWAYWAY_RUN_NETWORK_TESTS") == "true") {
            "Paid-endpoint tests require SWAYWAY_RUN_NETWORK_TESTS=true (this test " +
                "would call $name's quota-bearing endpoint)"
        }
        val value = System.getenv(name).orEmpty()
        check(value.isNotBlank()) { "$name is missing" }
        return value
    }

    /** Returns the env value if set, or null to skip the test (no flag needed). */
    private fun freeEndpointEnv(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

    private suspend fun <T> runExternalCall(
        name: String,
        call: suspend () -> T,
    ): T {
        try {
            return call()
        } catch (e: HttpException) {
            fail("$name failed with HTTP ${e.code()}: ${e.response()?.errorBody()?.string()?.redactSecrets().orEmpty()}")
            throw e
        } catch (e: IllegalArgumentException) {
            fail("$name request was malformed: ${e.message?.redactSecrets().orEmpty()}")
            throw e
        }
    }

    private fun String.redactSecrets(): String = replace(Regex("bot[0-9]+:[^/\\s]+"), "bot<redacted>")
}
