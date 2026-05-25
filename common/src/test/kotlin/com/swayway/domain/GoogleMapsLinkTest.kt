package com.swayway.domain

import com.swayway.api.google.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GoogleMapsLinkTest {
    @ParameterizedTest(name = "[{index}] {0}")
    @CsvSource(
        // Bare pair — what Maps copies when you tap the coords strip.
        "'32.0853, 34.7818',                                                                                        32.0853,  34.7818",
        // Bare pair without space.
        "'32.0853,34.7818',                                                                                         32.0853,  34.7818",
        // Bare pair embedded in surrounding text.
        "'Here it is: 32.0853, 34.7818 — see you there',                                                            32.0853,  34.7818",
        // @lat,lon URL pattern (long Maps URL).
        "'https://www.google.com/maps/place/Tel+Aviv/@32.0853,34.7818,15z/data=!3m1!4b1',                           32.0853,  34.7818",
        // ?q=lat,lon URL pattern.
        "'https://maps.google.com/?q=32.0853,34.7818',                                                              32.0853,  34.7818",
        // ?ll=lat,lon URL pattern (legacy).
        "'https://maps.google.com/?ll=32.0853,34.7818&z=15',                                                        32.0853,  34.7818",
        // geo: URI with embedded label.
        "'geo:32.0853,34.7818?q=32.0853,34.7818(Tel Aviv)',                                                         32.0853,  34.7818",
        // Southern + eastern hemisphere — verify negative latitude parses.
        "'https://www.google.com/maps/place/Sydney/@-33.8688,151.2093,12z',                                        -33.8688, 151.2093",
        // Both negatives.
        "'-46.4131, 168.3475',                                                                                     -46.4131, 168.3475",
        // ?query= variant some apps emit.
        "'https://maps.google.com/?query=-46.4131,168.3475',                                                       -46.4131, 168.3475",
    )
    fun parsesKnownGoogleMapsShareShapes(
        text: String,
        expectedLat: Double,
        expectedLon: Double,
    ) {
        assertEquals(LatLng(latitude = expectedLat, longitude = expectedLon), parseLatLng(text))
    }

    @ParameterizedTest(name = "[{index}] rejects: {0}")
    @ValueSource(
        strings = [
            "",
            "   ",
            "hello world",
            "no coords here, just an address: 123 Main St",
            // Out of range.
            "100.0, 50.0",
            "32.0, 200.0",
            // Half a pair.
            "32.0853",
        ],
    )
    fun rejectsUnparseableInput(text: String) {
        assertNull(parseLatLng(text))
    }

    @Test
    fun parsesThreeNumberInputAsTheFirstPair() {
        // The bare-pair regex is greedy from the left; "1, 2, 3, 4, 5" should
        // pull out the (1, 2) pair if we ever loosened validation. Today our
        // range checks reject lat=1, lon=2? — they don't (both are in range).
        // So this case actually parses to (1, 2). Pin that to document
        // current behavior; if it ever needs to be stricter, this test fails.
        assertEquals(LatLng(1.0, 2.0), parseLatLng("1, 2, 3, 4, 5"))
    }

    @Test
    fun resolveSharedLocationParsesDirectlyWithoutExpander() =
        runBlocking {
            val expander = ShortLinkExpander { error("must not be called") }
            assertEquals(
                LatLng(32.0853, 34.7818),
                resolveSharedLocation("32.0853, 34.7818", expander),
            )
        }

    @Test
    fun resolveSharedLocationFollowsShortLinkWhenInputIsUnparseable() =
        runBlocking {
            val shortLink = "https://maps.app.goo.gl/abc123"
            val expanded = "https://www.google.com/maps/place/Tel+Aviv/@32.0853,34.7818,15z"
            val expander =
                ShortLinkExpander { url ->
                    assertEquals(shortLink, url)
                    expanded
                }

            assertEquals(
                LatLng(32.0853, 34.7818),
                resolveSharedLocation("Check this out: $shortLink", expander),
            )
        }

    @Test
    fun resolveSharedLocationReturnsNullWhenExpanderFails() =
        runBlocking {
            val expander = ShortLinkExpander { null }
            assertNull(resolveSharedLocation("https://maps.app.goo.gl/abc123", expander))
        }

    @Test
    fun resolveSharedLocationReturnsNullWhenNoCoordsAndNoShortLink() =
        runBlocking {
            val expander = ShortLinkExpander { error("must not be called") }
            assertNull(resolveSharedLocation("just an address line", expander))
        }
}
