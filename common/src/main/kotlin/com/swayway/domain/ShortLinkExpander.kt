package com.swayway.domain

/**
 * Resolves a short URL (e.g. https://maps.app.goo.gl/abc) to its redirect
 * target. Modeled as a `fun interface` so :common can describe the seam
 * without importing Android or OkHttp; the production implementation lives
 * in :app and is injected at call time.
 *
 * Returns null on transport failure; callers should treat that as
 * "couldn't resolve" rather than retry — the user can try sharing again.
 */
fun interface ShortLinkExpander {
    suspend fun expand(url: String): String?
}
