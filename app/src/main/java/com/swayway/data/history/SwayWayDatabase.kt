package com.swayway.data.history

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RouteSampleEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class SwayWayDatabase : RoomDatabase() {
    abstract fun routeSampleDao(): RouteSampleDao
}

internal fun createSwayWayDatabase(context: Context): SwayWayDatabase =
    Room
        .databaseBuilder(context.applicationContext, SwayWayDatabase::class.java, "swayway.db")
        // Preserve the existing pre-ship schema policy; the application graph owns the instance.
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()
