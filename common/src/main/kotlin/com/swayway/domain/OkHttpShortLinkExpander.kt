package com.swayway.domain

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * OkHttp-backed [ShortLinkExpander]. Issues a HEAD request, lets OkHttp
 * follow redirects, and returns the final URL. We don't care about the
 * response body — only the redirected location, which Google Maps short
 * links resolve to a long URL containing the @lat,lon pattern.
 *
 * `followRedirects = true` (OkHttp's default) does the work; we just need
 * to read `response.request.url` after execute() returns.
 */
class OkHttpShortLinkExpander(
    private val client: OkHttpClient,
) : ShortLinkExpander {
    override suspend fun expand(url: String): String? =
        try {
            val request =
                Request
                    .Builder()
                    .url(url)
                    .head()
                    .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) null else response.request.url.toString()
            }
        } catch (e: IOException) {
            null
        } catch (e: IllegalArgumentException) {
            // Malformed URL passed in.
            null
        }
}
