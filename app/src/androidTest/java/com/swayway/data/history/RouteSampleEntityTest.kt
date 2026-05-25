package com.swayway.data.history

import com.swayway.domain.RouteSample
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import kotlin.test.assertEquals

/**
 * Pins the RouteSample <-> RouteSampleEntity adapter as a TDT round-trip.
 * Future RouteSample fields added without a corresponding column + ColumnInfo
 * compile cleanly but silently drop on insert/read; these cases fail loud
 * the moment domain and entity diverge.
 */
class RouteSampleEntityTest {
    @ParameterizedTest(name = "[{index}] static={2} distance={3}")
    @CsvSource(
        // timestamp        | durationSeconds | staticDurationSeconds | distanceMeters | originName | destinationName
        // All fields populated.
        " 1700000000000,      1500,             1200,                  9000,            Home,        Work",
        // Both nullables absent.
        " 1700000000000,      1500,                 ,                      ,            Home,        Work",
        // Only staticDurationSeconds absent.
        " 1700000000000,      1800,                 ,                  12000,           Home,        Work",
        // Only distanceMeters absent.
        " 1700000000000,      2400,             1800,                      ,            Work,        Home",
    )
    fun fromDomainToDomainIsIdentity(
        timestamp: Long,
        durationSeconds: Int,
        staticDurationSeconds: Int?,
        distanceMeters: Int?,
        originName: String,
        destinationName: String,
    ) {
        val original =
            RouteSample(
                timestamp = timestamp,
                durationSeconds = durationSeconds,
                staticDurationSeconds = staticDurationSeconds,
                distanceMeters = distanceMeters,
                originName = originName,
                destinationName = destinationName,
            )

        assertEquals(original, RouteSampleEntity.fromDomain(original).toDomain())
    }
}
