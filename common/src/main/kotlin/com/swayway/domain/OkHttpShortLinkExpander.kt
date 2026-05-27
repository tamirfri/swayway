package com.swayway.domain

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * OkHttp-backed [ShortLinkExpander]. Issues a GET (not HEAD) so we get the
 * full HTML body — Google Maps "place" share URLs carry the actual
 * coordinate pair only inside the page's data blob, not in the redirected
 * URL itself. `followRedirects = true` (OkHttp's default) handles the
 * short-link redirect; we read both `response.request.url` (final URL) and
 * the body string into the returned ExpandedDocument.
 *
 * Critically, we **do not** set a browser-shaped User-Agent. Firebase
 * Dynamic Links (which power maps.app.goo.gl) detect browsers and serve
 * a JS-driven interstitial page that decides whether to deep-link into
 * the Maps app or fall back to the web URL. That interstitial doesn't
 * carry coordinates. Without a User-Agent the server returns a clean
 * HTTP 302 to the underlying Maps place URL, which is what we need.
 * OkHttp doesn't add User-Agent automatically, so omitting the header
 * is sufficient.
 */
fun defaultShortLinkExpander(): ShortLinkExpander = OkHttpShortLinkExpander()

internal class OkHttpShortLinkExpander(
    private val client: OkHttpClient = OkHttpClient(),
) : ShortLinkExpander {
    // suspend means "safe to call from any dispatcher" by convention. OkHttp's
    // execute() is blocking, so confine it to Dispatchers.IO here rather than
    // relying on every caller to wrap us correctly.
    override suspend fun expand(url: String): ExpandedDocument? =
        withContext(Dispatchers.IO) {
            try {
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .get()
                        .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        null
                    } else {
                        ExpandedDocument(
                            finalUrl = response.request.url.toString(),
                            body = response.body.string(),
                        )
                    }
                }
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                // Malformed URL passed in.
                null
            }
        }
}
