package com.swayway.data.history

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RouteSampleDao {
    @Query("SELECT * FROM route_samples ORDER BY timestamp DESC, id DESC")
    fun observeSamples(): Flow<List<RouteSampleEntity>>

    @Query("SELECT * FROM route_samples ORDER BY timestamp DESC, id DESC")
    suspend fun listSamples(): List<RouteSampleEntity>

    @Insert
    suspend fun insert(sample: RouteSampleEntity)

    @Query("DELETE FROM route_samples WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM route_samples")
    suspend fun clear()
}
