package com.swayway.data.history

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.swayway.domain.RouteSample
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pin the RouteSample <-> RouteSampleEntity adapter as a single round-trip test.
 * Future RouteSample fields added without a corresponding column + ColumnInfo
 * will compile cleanly but silently drop on insert/read; this test fails loud
 * the moment domain and entity diverge.
 */
@RunWith(AndroidJUnit4::class)
class RouteSampleEntityTest {
    @Test
    fun fromDomainToDomainIsIdentity() {
        val original =
            RouteSample(
                timestamp = 1_700_000_000_000L,
                durationSeconds = 1_500,
                staticDurationSeconds = 1_200,
                distanceMeters = 9_000,
                originName = "Home",
                destinationName = "Work",
            )

        assertEquals(original, RouteSampleEntity.fromDomain(original).toDomain())
    }

    @Test
    fun nullableFieldsRoundTripWhenAbsent() {
        val original =
            RouteSample(
                timestamp = 1_700_000_000_000L,
                durationSeconds = 1_500,
                staticDurationSeconds = null,
                distanceMeters = null,
                originName = "Home",
                destinationName = "Work",
            )

        assertEquals(original, RouteSampleEntity.fromDomain(original).toDomain())
    }
}
