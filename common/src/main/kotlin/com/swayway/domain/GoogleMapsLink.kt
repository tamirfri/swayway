package com.swayway.domain

import com.swayway.api.google.LatLng
import java.net.URLDecoder

// Pure parsers for the text Google Maps shares when a user taps Share on a
// dropped pin or a place. Maps emits several shapes:
//
//   - Bare "lat, lon" coordinate string (long-press → tap-coordinates → share).
//   - Long URL with @lat,lon in the path.
//   - Long URL with ?q= / ?ll= / ?query= parameter.
//   - geo: URI with embedded coords.
//   - **Place page** (most "Share place" outputs): the URL itself carries no
//     coordinates, just the place name and an opaque FID. The actual
//     coordinates only appear in the HTML response body as `!2d<lon>!3d<lat>`
//     (or its URL-encoded form `%212d...%213d...`). When the final URL has a
//     place name, those body coordinates can be only the Maps viewport center,
//     so named place links resolve through [PlaceNameResolver] instead.
//   - Short link (maps.app.goo.gl, goo.gl/maps) → needs an HTTP follow first.
//
// No I/O here; JVM-testable. The HTTP follow is described by [ShortLinkExpander]
// + [resolveSharedLocation], which lives in this file but takes the seam as
// a parameter so the pure logic still tests cleanly.

/**
 * A coordinate pair plus an optional human-readable name. `name` comes from
 * the URL path (Maps place URLs encode it after `/place/`) when available;
 * otherwise null and the caller seeds with "Home" / "Work" defaults.
 */
data class SharedLocation(
    val latLng: LatLng,
    val name: String?,
)

/**
 * Try to extract a [SharedLocation] from a single block of text. Returns
 * null if no parseable coordinate pair is found anywhere.
 */
fun parseSharedLocation(text: String): SharedLocation? {
    if (text.isBlank()) return null
    val latLng = parseLatLng(text) ?: return null
    return SharedLocation(latLng = latLng, name = parsePlaceName(text))
}

/**
 * Try to extract just a [LatLng] from text. Used internally by
 * [parseSharedLocation] and kept as a smaller surface for callers that
 * don't care about the place name (or already have one).
 */
fun parseLatLng(text: String): LatLng? {
    if (text.isBlank()) return null

    // Order matters: place URLs often carry two coordinate pairs:
    // - @lat,lon: the map viewport center, which may be stale
    // - !3d<lat>!4d<lon> or !2d<lon>!3d<lat>: the selected place pin
    // Prefer the pin-specific data blob when present so a place name and
    // coordinate cannot drift apart.
    BANG_3D_4D_PATTERN.find(text)?.toLatLng()?.let { return it }
    PCT_BANG_3D_4D_PATTERN.find(text)?.toLatLng()?.let { return it }
    BANG_2D_3D_PATTERN.find(text)?.toLonLatLatLng()?.let { return it }
    PCT_BANG_2D_3D_PATTERN.find(text)?.toLonLatLatLng()?.let { return it }
    AT_PATTERN.find(text)?.toLatLng()?.let { return it }
    Q_PATTERN.find(text)?.toLatLng()?.let { return it }
    GEO_PATTERN.find(text)?.toLatLng()?.let { return it }
    BARE_PAIR_PATTERN.find(text)?.toLatLng()?.let { return it }
    return null
}

/**
 * Try to extract a place name from a Maps URL of the form
 * `https://.../maps/place/<URL-encoded name>/...`. Returns null if no
 * /place/<name>/ segment is present.
 */
private fun parsePlaceName(text: String): String? {
    val match = PLACE_NAME_PATTERN.find(text) ?: return null
    val raw = match.groupValues[1]
    return try {
        URLDecoder
            .decode(raw, Charsets.UTF_8.name())
            .replace('+', ' ')
            .takeIf { it.isNotBlank() }
    } catch (_: IllegalArgumentException) {
        null
    }
}

/**
 * Resolve a shared text into a [SharedLocation] by trying the pure parsers
 * first, then — if the text contains a Google Maps short link — expanding
 * it via [ShortLinkExpander] and re-parsing both the final URL and the
 * response body. The body-scrape covers Maps "place" share URLs that
 * encode the coordinate pair only inside the page HTML.
 */
suspend fun resolveSharedLocation(
    text: String,
    expander: ShortLinkExpander,
    placeNameResolver: PlaceNameResolver = PlaceNameResolver { null },
): SharedLocation? {
    parseSharedLocation(text)?.let { return it }

    val shortLink = SHORT_LINK_PATTERN.find(text)?.value ?: return null
    val expanded = expander.expand(shortLink) ?: return null
    // The final URL can carry both place name and pin coords; trust it first.
    parseSharedLocation(expanded.finalUrl)?.let { return it }
    val name = parsePlaceName(expanded.finalUrl) ?: parsePlaceName(expanded.body)
    if (name != null) {
        return placeNameResolver.resolve(name)?.let { coords ->
            SharedLocation(latLng = coords, name = name)
        }
    }

    val coords = parseLatLng(expanded.body) ?: return null
    return SharedLocation(latLng = coords, name = null)
}

// Signed decimal coordinate, with the lat range loosely validated downstream.
private const val DECIMAL = """-?\d+(?:\.\d+)?"""

private val AT_PATTERN = Regex("""@($DECIMAL),($DECIMAL)""")
private val Q_PATTERN = Regex("""[?&](?:q|query|ll)=($DECIMAL),($DECIMAL)""")
private val GEO_PATTERN = Regex("""geo:($DECIMAL),($DECIMAL)""")
private val BARE_PAIR_PATTERN = Regex("""($DECIMAL)\s*,\s*($DECIMAL)""")

// Maps place-page coordinate blob: !2d<longitude>!3d<latitude>. Note the
// reversed order vs. the bare/geo patterns (lon-first, then lat).
private val BANG_3D_4D_PATTERN = Regex("""!3d($DECIMAL)!4d($DECIMAL)""")
private val PCT_BANG_3D_4D_PATTERN = Regex("""%213d($DECIMAL)%214d($DECIMAL)""")
private val BANG_2D_3D_PATTERN = Regex("""!2d($DECIMAL)!3d($DECIMAL)""")
private val PCT_BANG_2D_3D_PATTERN = Regex("""%212d($DECIMAL)%213d($DECIMAL)""")

// /place/<URL-encoded name>/ — the segment Maps puts before the data blob.
private val PLACE_NAME_PATTERN = Regex("""/maps/place/([^/?#]+)""")

private val SHORT_LINK_PATTERN =
    Regex("""https?://(?:maps\.app\.goo\.gl|goo\.gl/maps)/[^\s]+""")

private fun MatchResult.toLatLng(): LatLng? {
    val lat = groupValues.getOrNull(1)?.toDoubleOrNull() ?: return null
    val lon = groupValues.getOrNull(2)?.toDoubleOrNull() ?: return null
    return validatedLatLng(lat = lat, lon = lon)
}

/** For patterns where group 1 is longitude and group 2 is latitude (Maps !2d!3d). */
private fun MatchResult.toLonLatLatLng(): LatLng? {
    val lon = groupValues.getOrNull(1)?.toDoubleOrNull() ?: return null
    val lat = groupValues.getOrNull(2)?.toDoubleOrNull() ?: return null
    return validatedLatLng(lat = lat, lon = lon)
}

private fun validatedLatLng(
    lat: Double,
    lon: Double,
): LatLng? {
    if (lat !in -90.0..90.0) return null
    if (lon !in -180.0..180.0) return null
    return LatLng(latitude = lat, longitude = lon)
}
