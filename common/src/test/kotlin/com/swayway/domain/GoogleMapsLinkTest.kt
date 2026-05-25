package com.swayway.domain

import com.swayway.api.google.LatLng
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GoogleMapsLinkTest {
    companion object {
        private val telAviv = LatLng(latitude = 32.0853, longitude = 34.7818)
        private val sydney = LatLng(latitude = -33.8688, longitude = 151.2093)
        private val invercargill = LatLng(latitude = -46.4131, longitude = 168.3475)

        @JvmStatic
        @Suppress("unused")
        fun parsableTextCases(): List<Array<Any>> =
            listOf(
                // Bare pair — what Maps copies when you tap the coords strip.
                arrayOf("32.0853, 34.7818", telAviv),
                // Bare pair without space.
                arrayOf("32.0853,34.7818", telAviv),
                // Bare pair embedded in surrounding text.
                arrayOf("Here it is: 32.0853, 34.7818 — see you there", telAviv),
                // @lat,lon URL pattern (long Maps URL).
                arrayOf(
                    "https://www.google.com/maps/place/Tel+Aviv/@32.0853,34.7818,15z/data=!3m1!4b1",
                    telAviv,
                ),
                // ?q=lat,lon URL pattern.
                arrayOf("https://maps.google.com/?q=32.0853,34.7818", telAviv),
                // ?ll=lat,lon URL pattern (legacy).
                arrayOf("https://maps.google.com/?ll=32.0853,34.7818&z=15", telAviv),
                // geo: URI with embedded label.
                arrayOf("geo:32.0853,34.7818?q=32.0853,34.7818(Tel Aviv)", telAviv),
                // Southern + western hemisphere — verify negative coords parse.
                arrayOf(
                    "https://www.google.com/maps/place/Sydney/@-33.8688,151.2093,12z",
                    sydney,
                ),
                // Both negatives.
                arrayOf("-46.4131, 168.3475", invercargill),
                // ?query= variant some apps emit.
                arrayOf("https://maps.google.com/?query=-46.4131,168.3475", invercargill),
            )

        @JvmStatic
        @Suppress("unused")
        fun rejectedTextCases(): List<String> =
            listOf(
                "",
                "   ",
                "hello world",
                "no coords here, just an address: 123 Main St",
                // Out of range.
                "100.0, 50.0",
                "32.0, 200.0",
                // Half a pair.
                "32.0853",
            )
    }

    @ParameterizedTest(name = "[{index}] {0} -> {1}")
    @MethodSource("parsableTextCases")
    fun parsesKnownGoogleMapsShareShapes(
        text: String,
        expected: LatLng,
    ) {
        assertEquals(expected, parseLatLng(text))
    }

    @ParameterizedTest(name = "[{index}] rejects: {0}")
    @MethodSource("rejectedTextCases")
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
