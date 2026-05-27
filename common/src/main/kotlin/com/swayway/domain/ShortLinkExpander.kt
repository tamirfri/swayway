package com.swayway.domain

import com.swayway.api.google.LatLng

/**
 * Resolves a short URL (e.g. https://maps.app.goo.gl/abc) to its final
 * redirect target *plus* the response body, so the parser layer can try
 * URL-based extraction first and fall back to body scraping when the
 * shared link points at a Maps "place" page that carries the coordinate
 * pair only inside the HTML (an !2d<lon>!3d<lat> blob).
 *
 * Modeled as a `fun interface` so :common can describe the seam without
 * leaking a transport library into :app; [defaultShortLinkExpander] provides
 * the production implementation. Returns null on transport failure; callers
 * treat that as "couldn't resolve" rather than retry.
 */
fun interface ShortLinkExpander {
    suspend fun expand(url: String): ExpandedDocument?
}

fun interface PlaceNameResolver {
    suspend fun resolve(name: String): LatLng?
}

/**
 * Result of expanding a short link. [finalUrl] reflects all redirect
 * follows; [body] is the response body (typically HTML for Maps place
 * pages). Either may carry the coordinates; resolveSharedLocation tries
 * the URL first since it's smaller and more stable to parse.
 */
data class ExpandedDocument(
    val finalUrl: String,
    val body: String,
)
