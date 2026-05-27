package com.swayway.data.history

import com.swayway.domain.Direction
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.EnumSource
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

    @ParameterizedTest
    @EnumSource(TriggerSource::class)
    fun triggerSourceRoundTrips(triggerSource: TriggerSource) {
        val sample = baseSample().copy(triggerSource = triggerSource)
        assertEquals(sample, RouteSampleEntity.fromDomain(sample).toDomain())
    }

    @ParameterizedTest
    @EnumSource(Direction::class)
    fun directionRoundTrips(direction: Direction) {
        val sample = baseSample().copy(direction = direction)
        assertEquals(sample, RouteSampleEntity.fromDomain(sample).toDomain())
    }

    @Test
    fun idRoundTrips() {
        val sample = baseSample().copy(id = 42)
        assertEquals(sample, RouteSampleEntity.fromDomain(sample).toDomain())
    }

    @Test
    fun unknownTriggerSourceFallsBackToInterval() {
        // Future enum rename or downgrade-then-upgrade leaves a row with an
        // unknown string. valueOf would throw and terminate the entire history
        // Flow with no recovery; safe lookup falls back to the most-common
        // value so the UI keeps showing rows.
        val entity = baseEntity().copy(triggerSource = "FromTheFuture")
        assertEquals(TriggerSource.Interval, entity.toDomain().triggerSource)
    }

    @Test
    fun unknownDirectionFallsBackToHomeToWork() {
        val entity = baseEntity().copy(direction = "Sideways")
        assertEquals(Direction.HomeToWork, entity.toDomain().direction)
    }

    @Test
    fun emptyEnumStringFallsBackToDefault() {
        // Defensive: a row with an empty string (e.g. someone manually
        // edited the DB to clear a value) shouldn't blow up the Flow.
        val entity = baseEntity().copy(triggerSource = "", direction = "")
        val domain = entity.toDomain()
        assertEquals(TriggerSource.Interval, domain.triggerSource)
        assertEquals(Direction.HomeToWork, domain.direction)
    }

    private fun baseSample(): RouteSample =
        RouteSample(
            timestamp = 1_700_000_000_000L,
            durationSeconds = 1500,
            staticDurationSeconds = 1200,
            distanceMeters = 9000,
            originName = "Home",
            destinationName = "Work",
        )

    private fun baseEntity(): RouteSampleEntity = RouteSampleEntity.fromDomain(baseSample())
}
