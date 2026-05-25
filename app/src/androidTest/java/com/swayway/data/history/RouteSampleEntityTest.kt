package com.swayway.data.history

import com.swayway.domain.RouteSample
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import kotlin.test.assertEquals

/**
 * Pins the RouteSample <-> RouteSampleEntity adapter as a TDT round-trip.
 * Future RouteSample fields added without a corresponding column + ColumnInfo
 * compile cleanly but silently drop on insert/read; these cases fail loud
 * the moment domain and entity diverge.
 */
class RouteSampleEntityTest {
    companion object {
        @JvmStatic
        @Suppress("unused")
        fun roundTripCases(): List<RouteSample> =
            listOf(
                // All fields populated.
                RouteSample(
                    timestamp = 1_700_000_000_000L,
                    durationSeconds = 1_500,
                    staticDurationSeconds = 1_200,
                    distanceMeters = 9_000,
                    originName = "Home",
                    destinationName = "Work",
                ),
                // Both nullables absent.
                RouteSample(
                    timestamp = 1_700_000_000_000L,
                    durationSeconds = 1_500,
                    staticDurationSeconds = null,
                    distanceMeters = null,
                    originName = "Home",
                    destinationName = "Work",
                ),
                // Only staticDurationSeconds absent.
                RouteSample(
                    timestamp = 1_700_000_000_000L,
                    durationSeconds = 1_800,
                    staticDurationSeconds = null,
                    distanceMeters = 12_000,
                    originName = "Home",
                    destinationName = "Work",
                ),
                // Only distanceMeters absent.
                RouteSample(
                    timestamp = 1_700_000_000_000L,
                    durationSeconds = 2_400,
                    staticDurationSeconds = 1_800,
                    distanceMeters = null,
                    originName = "Work",
                    destinationName = "Home",
                ),
            )
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("roundTripCases")
    fun fromDomainToDomainIsIdentity(sample: RouteSample) {
        assertEquals(sample, RouteSampleEntity.fromDomain(sample).toDomain())
    }
}
