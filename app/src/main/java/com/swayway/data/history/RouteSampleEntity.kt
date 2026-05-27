package com.swayway.data.history

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.swayway.domain.Direction
import com.swayway.domain.RouteSample
import com.swayway.domain.TriggerSource

@Entity(tableName = "route_samples")
data class RouteSampleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long,
    @ColumnInfo(name = "duration_seconds")
    val durationSeconds: Int,
    @ColumnInfo(name = "static_duration_seconds")
    val staticDurationSeconds: Int?,
    @ColumnInfo(name = "distance_meters")
    val distanceMeters: Int?,
    @ColumnInfo(name = "origin_name")
    val originName: String,
    @ColumnInfo(name = "destination_name")
    val destinationName: String,
    // Stored as enum names so future renames stay textually grep-able and
    // JSONL exports use the same literals as the in-memory representation.
    @ColumnInfo(name = "trigger_source")
    val triggerSource: String = TriggerSource.Interval.name,
    @ColumnInfo(name = "direction")
    val direction: String = Direction.HomeToWork.name,
) {
    fun toDomain(): RouteSample =
        RouteSample(
            id = id,
            timestamp = timestamp,
            durationSeconds = durationSeconds,
            staticDurationSeconds = staticDurationSeconds,
            distanceMeters = distanceMeters,
            originName = originName,
            destinationName = destinationName,
            // Safe lookup: a row written by a future build with a renamed or
            // added enum value would crash valueOf and terminate the entire
            // history Flow with no recovery. Fall back to the most-common
            // value so the UI keeps showing rows; the wrong label is recoverable,
            // an empty history is not.
            triggerSource = TriggerSource.entries.firstOrNull { it.name == triggerSource } ?: TriggerSource.Interval,
            direction = Direction.entries.firstOrNull { it.name == direction } ?: Direction.HomeToWork,
        )

    companion object {
        fun fromDomain(sample: RouteSample): RouteSampleEntity =
            RouteSampleEntity(
                id = sample.id,
                timestamp = sample.timestamp,
                durationSeconds = sample.durationSeconds,
                staticDurationSeconds = sample.staticDurationSeconds,
                distanceMeters = sample.distanceMeters,
                originName = sample.originName,
                destinationName = sample.destinationName,
                triggerSource = sample.triggerSource.name,
                direction = sample.direction.name,
            )
    }
}
