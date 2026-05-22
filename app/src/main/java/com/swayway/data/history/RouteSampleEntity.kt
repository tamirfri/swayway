package com.swayway.data.history

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.swayway.domain.RouteSample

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
    val destinationName: String
) {
    fun toDomain(): RouteSample {
        return RouteSample(
            timestamp = timestamp,
            durationSeconds = durationSeconds,
            staticDurationSeconds = staticDurationSeconds,
            distanceMeters = distanceMeters,
            originName = originName,
            destinationName = destinationName
        )
    }

    companion object {
        fun fromDomain(sample: RouteSample): RouteSampleEntity {
            return RouteSampleEntity(
                timestamp = sample.timestamp,
                durationSeconds = sample.durationSeconds,
                staticDurationSeconds = sample.staticDurationSeconds,
                distanceMeters = sample.distanceMeters,
                originName = sample.originName,
                destinationName = sample.destinationName
            )
        }
    }
}
