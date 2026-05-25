package com.swayway.domain

import com.swayway.api.google.LatLng

// Pure parsers for the text Google Maps shares when a user taps Share on a
// dropped pin or a place. Maps emits several shapes (bare "lat, lon", long
// URL with @lat,lon, ?q= / ?ll= / ?query= URL, or geo: URI). Short links
// (maps.app.goo.gl, goo.gl/maps) need an HTTP follow first — see
// ShortLinkExpander + resolveSharedLocation. No I/O here; JVM-testable.

/**
 * Try to extract a [LatLng] from a single block of text that already contains
 * coordinates. Returns null if no parseable coordinate pair is found.
 */
fun parseLatLng(text: String): LatLng? {
    if (text.isBlank()) return null

    // Order matters: prefer the @lat,lon pattern (most specific to Maps URLs)
    // before falling back to "any decimal,decimal pair" which is broader.
    AT_PATTERN.find(text)?.toLatLng()?.let { return it }
    Q_PATTERN.find(text)?.toLatLng()?.let { return it }
    GEO_PATTERN.find(text)?.toLatLng()?.let { return it }
    BARE_PAIR_PATTERN.find(text)?.toLatLng()?.let { return it }
    return null
}

/**
 * Resolve a shared text into a [LatLng] by trying [parseLatLng] first, then —
 * if the text contains a Google Maps short link — expanding it via the
 * provided [ShortLinkExpander] and re-parsing the redirect target.
 *
 * The expander seam keeps :common pure of HTTP I/O while still letting the
 * end-to-end resolve flow live here.
 */
suspend fun resolveSharedLocation(
    text: String,
    expander: ShortLinkExpander,
): LatLng? {
    parseLatLng(text)?.let { return it }

    val shortLink = SHORT_LINK_PATTERN.find(text)?.value ?: return null
    val expanded = expander.expand(shortLink) ?: return null
    return parseLatLng(expanded)
}

// Signed decimal coordinate, with the lat range loosely validated downstream.
private const val DECIMAL = """-?\d+(?:\.\d+)?"""

private val AT_PATTERN = Regex("""@($DECIMAL),($DECIMAL)""")
private val Q_PATTERN = Regex("""[?&](?:q|query|ll)=($DECIMAL),($DECIMAL)""")
private val GEO_PATTERN = Regex("""geo:($DECIMAL),($DECIMAL)""")
private val BARE_PAIR_PATTERN = Regex("""($DECIMAL)\s*,\s*($DECIMAL)""")

private val SHORT_LINK_PATTERN =
    Regex("""https?://(?:maps\.app\.goo\.gl|goo\.gl/maps)/[^\s]+""")

private fun MatchResult.toLatLng(): LatLng? {
    val lat = groupValues.getOrNull(1)?.toDoubleOrNull() ?: return null
    val lon = groupValues.getOrNull(2)?.toDoubleOrNull() ?: return null
    if (lat !in -90.0..90.0) return null
    if (lon !in -180.0..180.0) return null
    return LatLng(latitude = lat, longitude = lon)
}
