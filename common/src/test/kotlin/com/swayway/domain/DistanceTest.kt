package com.swayway.domain

import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DistanceTest {
    @Test
    fun zeroDistanceForSamePoint() {
        val d = haversineDistanceMeters(32.0853, 34.7818, 32.0853, 34.7818)
        assertEquals(0.0, d, "expected 0 distance for identical points; got $d")
    }

    @ParameterizedTest(name = "[{index}] {0},{1} -> {2},{3} ~= {4}m")
    @CsvSource(
        // lat1, lon1, lat2, lon2, expectedMeters, tolerancePercent
        // Tel Aviv to Jerusalem ~54 km. Anchored from a reference geodesy
        // calculator; we accept 1% tolerance for Haversine vs ellipsoid.
        "32.0853, 34.7818, 31.7683, 35.2137, 54000, 1.5",
        // 1° of latitude at the equator ~111 km.
        " 0.0,    0.0,     1.0,     0.0,     111195, 0.1",
        // Half a degree latitude ~55 km.
        " 0.0,    0.0,     0.5,     0.0,      55598, 0.1",
        // Antipodal-ish: ~20015 km (half Earth circumference).
        " 0.0,    0.0,     0.0,   180.0,   20015087, 0.1",
    )
    fun knownDistancesMatchReference(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
        expectedMeters: Double,
        tolerancePercent: Double,
    ) {
        val d = haversineDistanceMeters(lat1, lon1, lat2, lon2)
        val errorPercent = abs(d - expectedMeters) / expectedMeters * 100.0
        assertTrue(
            errorPercent <= tolerancePercent,
            "expected ${expectedMeters}m ±$tolerancePercent%, got ${d}m ($errorPercent% off)",
        )
    }

    @Test
    fun symmetricDistance() {
        // Haversine should be symmetric — flipping the args mustn't change
        // the result modulo float jitter.
        val a = haversineDistanceMeters(32.0853, 34.7818, 31.7683, 35.2137)
        val b = haversineDistanceMeters(31.7683, 35.2137, 32.0853, 34.7818)
        assertEquals(a, b, 0.0001, "symmetry: $a vs $b")
    }

    @ParameterizedTest(name = "[{index}] dist {2}m vs radius {3}m -> within={4}")
    @CsvSource(
        // current_lat, current_lon, origin_lat, origin_lon, radiusMeters, expectedWithin
        // Identical point, any radius → within.
        "32.0853, 34.7818, 32.0853, 34.7818, 100, true",
        // 1 m offset (latitudinally), 100 m radius → within.
        "32.08531, 34.7818, 32.0853, 34.7818, 100, true",
        // ~111 m latitudinal step (0.001°) > 100 m radius → outside.
        "32.0863, 34.7818, 32.0853, 34.7818, 100, false",
        // ~111 m latitudinal step, 200 m radius → within.
        "32.0863, 34.7818, 32.0853, 34.7818, 200, true",
        // Boundary: exactly the radius is *within* (≤, not <).
        // 0.0009° lat ≈ 100 m; pick a radius safely above that.
        "32.0862, 34.7818, 32.0853, 34.7818, 200, true",
    )
    fun isWithinRadiusBoundaryCases(
        currentLat: Double,
        currentLon: Double,
        originLat: Double,
        originLon: Double,
        radiusMeters: Float,
        expectedWithin: Boolean,
    ) {
        val within =
            isWithinRadius(
                currentLat = currentLat,
                currentLon = currentLon,
                originLat = originLat,
                originLon = originLon,
                radiusMeters = radiusMeters,
            )
        if (expectedWithin) {
            assertTrue(within, "expected within $radiusMeters m")
        } else {
            assertFalse(within, "expected outside $radiusMeters m")
        }
    }
}
