package com.swayway.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Great-circle distance between two coordinates, in meters.
 *
 * Haversine formula: accurate within ~0.5% for terrestrial distances. The
 * worker uses this to gate the route check on whether the device is near the
 * trip's origin — sub-percent accuracy is more than enough for activation
 * radii in the 100-1500 m range we expose in Settings.
 */
fun haversineDistanceMeters(
    lat1: Double,
    lon1: Double,
    lat2: Double,
    lon2: Double,
): Double {
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val r1 = Math.toRadians(lat1)
    val r2 = Math.toRadians(lat2)
    val a = sin(dLat / 2).pow(2) + cos(r1) * cos(r2) * sin(dLon / 2).pow(2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return EARTH_RADIUS_METERS * c
}

/** True iff the great-circle distance is at most [radiusMeters]. */
fun isWithinRadius(
    currentLat: Double,
    currentLon: Double,
    originLat: Double,
    originLon: Double,
    radiusMeters: Float,
): Boolean = haversineDistanceMeters(currentLat, currentLon, originLat, originLon) <= radiusMeters

// Mean Earth radius per IUGG. Haversine assumes a sphere; the ~21 km
// equator/pole difference is below the formula's own approximation error
// at the radii we care about, so a single constant is fine here.
private const val EARTH_RADIUS_METERS = 6_371_000.0
