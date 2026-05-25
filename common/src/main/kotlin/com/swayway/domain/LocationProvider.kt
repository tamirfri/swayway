package com.swayway.domain

/**
 * Seam for "where is the device right now". One-shot, not a stream — both
 * call sites (worker tick, manual test) want a single fresh fix and don't
 * need callbacks.
 *
 * Implementations live in :app (FusedLocationProviderClient under the hood).
 * Tests in :common can pass a fake without pulling in Play Services.
 *
 * Returns null when location is unavailable: missing permission, GPS
 * disabled, no fix within the implementation's timeout, etc. Callers must
 * treat null as "I can't tell" — typically: skip the route check and
 * surface a permission/availability error.
 */
fun interface LocationProvider {
    suspend fun current(): Coordinates?
}

/**
 * Plain lat/lon pair — separate from [Location] which carries a name and is
 * used for configured places (Home, Work). [Coordinates] is for an
 * instantaneous device reading where naming wouldn't make sense.
 */
data class Coordinates(
    val latitude: Double,
    val longitude: Double,
)
