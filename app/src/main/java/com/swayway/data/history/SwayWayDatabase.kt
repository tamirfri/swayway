package com.swayway.data.history

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [RouteSampleEntity::class],
    version = 1,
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
                    ).build()
                    .also { instance = it }
            }
    }
}
