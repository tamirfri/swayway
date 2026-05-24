package com.swayway.api

import com.swayway.api.factory.ApiClientFactory
import com.swayway.api.google.LatLng
import com.swayway.api.google.LocationContainer
import com.swayway.api.google.RoutesRequest
import com.swayway.api.google.Waypoint
import com.swayway.api.telegram.telegramMethodUrl
import com.swayway.domain.toGoogleDurationOrNull
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.fail
import retrofit2.HttpException
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ExternalApiIntegrationTest {
    @Test
    fun googleRoutesReturnsTrafficAwareDuration() =
        runBlocking {
            val apiKey = requiredNetworkEnv("SWAYWAY_GOOGLE_ROUTES_API_KEY")
            val response =
                runExternalCall("Google Routes") {
                    ApiClientFactory.createGoogleRoutesApi().computeRoutes(
                        apiKey = apiKey,
                        request =
                            RoutesRequest(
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

    @Test
    fun telegramGetMeValidatesBotToken() =
        runBlocking {
            val botToken = requiredNetworkEnv("SWAYWAY_TELEGRAM_BOT_TOKEN")
            val response =
                runExternalCall("Telegram getMe") {
                    ApiClientFactory.createTelegramApi().getMe(telegramMethodUrl(botToken, "getMe"))
                }

            assertTrue(response.ok)
            assertTrue(response.result?.is_bot == true)
            assertNotNull(response.result?.id)
        }

    private fun requiredNetworkEnv(name: String): String {
        check(System.getenv("SWAYWAY_RUN_NETWORK_TESTS") == "true") {
            "Network tests require SWAYWAY_RUN_NETWORK_TESTS=true"
        }
        val value = System.getenv(name).orEmpty()
        check(value.isNotBlank()) { "$name is missing" }
        return value
    }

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
