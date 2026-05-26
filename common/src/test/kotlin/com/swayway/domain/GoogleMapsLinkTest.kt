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
        // text                                                                                              | lat       | lon       | expectedName (empty cell = null)
        // Bare pair — what Maps copies when you tap the coords strip.
        "'32.0853, 34.7818',                                                                                  32.0853,    34.7818, ",
        // Bare pair without space.
        "'32.0853,34.7818',                                                                                   32.0853,    34.7818, ",
        // Bare pair embedded in surrounding text.
        "'Here it is: 32.0853, 34.7818 — see you there',                                                      32.0853,    34.7818, ",
        // @lat,lon URL with /place/<name>/ — should yield BOTH coords and name.
        "'https://www.google.com/maps/place/Tel+Aviv/@32.0853,34.7818,15z/data=!3m1!4b1',                     32.0853,    34.7818, 'Tel Aviv'",
        // Place URL with a stale viewport @lat,lon plus selected-place !3d<lat>!4d<lon> — prefer the pin.
        "'https://www.google.com/maps/place/Dubnov+St+7,+Tel+Aviv-Jaffa/@32.1224704,34.7930624,14z/data=!4m6!3m5!1sabc!8m2!3d32.0781727!4d34.7785297!16sxyz', 32.0781727, 34.7785297, 'Dubnov St 7, Tel Aviv-Jaffa'",
        // Same selected-place shape when URL-encoded.
        "'https://www.google.com/maps/place/Dubnov+St+7,+Tel+Aviv-Jaffa/data=%214m6%213m5%211sabc%218m2%213d32.0781727%214d34.7785297', 32.0781727, 34.7785297, 'Dubnov St 7, Tel Aviv-Jaffa'",
        // ?q=lat,lon URL pattern.
        "'https://maps.google.com/?q=32.0853,34.7818',                                                        32.0853,    34.7818, ",
        // ?ll=lat,lon URL pattern (legacy).
        "'https://maps.google.com/?ll=32.0853,34.7818&z=15',                                                  32.0853,    34.7818, ",
        // geo: URI with embedded label.
        "'geo:32.0853,34.7818?q=32.0853,34.7818(Tel Aviv)',                                                   32.0853,    34.7818, ",
        // Southern + eastern hemisphere; URL has /place/<name>/ — name extraction must also fire.
        "'https://www.google.com/maps/place/Sydney/@-33.8688,151.2093,12z',                                  -33.8688,   151.2093, 'Sydney'",
        // Both negatives.
        "'-46.4131, 168.3475',                                                                               -46.4131,   168.3475, ",
        // ?query= variant some apps emit.
        "'https://maps.google.com/?query=-46.4131,168.3475',                                                 -46.4131,   168.3475, ",
        // Maps "place" page body: !2d<lon>!3d<lat> raw form (longitude first, latitude second).
        "'...some HTML...!2d34.7930624!3d32.1224704!...',                                                    32.1224704,  34.7930624, ",
        // Maps "place" page body: %212d / %213d URL-encoded form (the shape actually emitted in HTML).
        "'...some HTML...%212d34.7930624%213d32.1224704%212m...',                                            32.1224704,  34.7930624, ",
    )
    fun parsesKnownGoogleMapsShareShapes(
        text: String,
        expectedLat: Double,
        expectedLon: Double,
        expectedName: String?,
    ) {
        val expected =
            SharedLocation(
                latLng = LatLng(latitude = expectedLat, longitude = expectedLon),
                name = expectedName,
            )
        assertEquals(expected, parseSharedLocation(text))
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
                SharedLocation(LatLng(32.0853, 34.7818), name = null),
                resolveSharedLocation("32.0853, 34.7818", expander),
            )
        }

    @Test
    fun resolveSharedLocationFollowsShortLinkAndExtractsCoordsFromUrl() =
        runBlocking {
            val shortLink = "https://maps.app.goo.gl/abc123"
            val expander =
                ShortLinkExpander { url ->
                    assertEquals(shortLink, url)
                    ExpandedDocument(
                        finalUrl = "https://www.google.com/maps/place/Tel+Aviv/@32.0853,34.7818,15z",
                        body = "<html>doesn't matter, the URL has the coords</html>",
                    )
                }

            assertEquals(
                SharedLocation(LatLng(32.0853, 34.7818), name = "Tel Aviv"),
                resolveSharedLocation("Check this out: $shortLink", expander),
            )
        }

    @Test
    fun resolveSharedLocationUsesPlaceNameResolverForNamedPlacePages() =
        runBlocking {
            // Named Maps "place" pages often carry body coordinates that are
            // only the viewport center. The place name is the reliable input;
            // its resolver result wins over the body scrape.
            val shortLink = "https://maps.app.goo.gl/oWafBaYb9K5vwaFY7?g_st=ac"
            val expander =
                ShortLinkExpander {
                    ExpandedDocument(
                        finalUrl =
                            "https://www.google.com/maps/place/Ha-Tirosh+St+4,+Rishon+LeZion/" +
                                "data=!4m2!3m1!1s0x1502b4747219cb4f:0xc77797f4f9d47c81",
                        body = "...preload?...%212d34.7930624%213d32.1224704%212m...",
                    )
                }
            val resolver =
                PlaceNameResolver { name ->
                    assertEquals("Ha-Tirosh St 4, Rishon LeZion", name)
                    LatLng(32.1191375, 34.8028928)
                }

            val resolved = resolveSharedLocation(shortLink, expander, resolver)
            assertEquals(LatLng(32.1191375, 34.8028928), resolved?.latLng)
            assertEquals("Ha-Tirosh St 4, Rishon LeZion", resolved?.name)
        }

    @Test
    fun resolveSharedLocationFallsBackToBodyScrapeForNamelessPages() =
        runBlocking {
            val shortLink = "https://maps.app.goo.gl/pin"
            val expander =
                ShortLinkExpander {
                    ExpandedDocument(
                        finalUrl = "https://www.google.com/maps/data=!4m2!3m1!1sopaque",
                        body = "...preload?...%212d34.7930624%213d32.1224704%212m...",
                    )
                }

            val resolved = resolveSharedLocation(shortLink, expander)
            assertEquals(LatLng(32.1224704, 34.7930624), resolved?.latLng)
            assertEquals(null, resolved?.name)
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
