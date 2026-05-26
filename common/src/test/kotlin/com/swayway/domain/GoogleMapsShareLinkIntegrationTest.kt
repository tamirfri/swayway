package com.swayway.domain

import com.swayway.api.google.LatLng
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Round-trip tests against real Google Maps short-links. Runs unconditionally:
 * the maps.app.goo.gl endpoint is free, unrate-limited, and doesn't burn any
 * BYOK credentials — only Routes-API tests need to be gated.
 *
 * These exist because the parser's pattern matrix is brittle to silent
 * Maps-frontend changes: Google can rename the `!2d!3d` blob, swap the
 * `/place/<name>/` segment shape, or start serving a different response
 * variant. Pure-text fixture tests can't catch that — this test will,
 * the moment someone runs the pipeline.
 */
class GoogleMapsShareLinkIntegrationTest {
    private val client =
        OkHttpClient
            .Builder()
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    private val expander = OkHttpShortLinkExpander(client)

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(
        strings = [
            // The user's reported failure case — a real Maps "place" share with
            // the g_st=ac tracking param. Coords were verified by hand:
            // Ha-Tirosh St 4, Rishon LeZion ≈ (32.1224704, 34.7930624).
            "https://maps.app.goo.gl/oWafBaYb9K5vwaFY7?g_st=ac",
        ],
    )
    fun resolvesRealGoogleMapsShortLinkThroughExtractedPlaceName(shortLink: String) {
        runBlocking {
            val resolved =
                resolveSharedLocation(
                    shortLink,
                    expander,
                    PlaceNameResolver { name ->
                        assertEquals("Ha-Tirosh St 4, Rishon LeZion", name)
                        // Common owns the link parser, not Android geocoding.
                        // Return a stable fixture coordinate once the real
                        // short link proves the place name still extracts.
                        LatLng(32.1191375, 34.8028928)
                    },
                )

            val location = assertNotNull(resolved)
            // Coordinate sanity — the link is in Rishon LeZion (Israel).
            assertTrue(
                location.latLng.latitude in 32.0..32.5 && location.latLng.longitude in 34.5..35.0,
                "Resolved coordinates ${location.latLng} aren't in the expected Israel bounding box.",
            )
            assertEquals("Ha-Tirosh St 4, Rishon LeZion", location.name)
        }
    }
}
