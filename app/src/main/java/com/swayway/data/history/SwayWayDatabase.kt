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

    companion object {
        @Volatile
        private var instance: SwayWayDatabase? = null

        fun getInstance(context: Context): SwayWayDatabase =
            instance ?: synchronized(this) {
                instance ?: Room
                    .databaseBuilder(
                        context.applicationContext,
                        SwayWayDatabase::class.java,
                        "swayway.db",
                    )
                    // Pre-ship: schema changes drop existing route history
                    // rather than running a hand-written Migration. Once the
                    // app ships, replace this with explicit Migration objects
                    // for any additional columns.
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
    }
}
