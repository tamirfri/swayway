package com.swayway.data.history

import android.content.Context
import com.swayway.domain.History
import com.swayway.domain.RouteSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RouteHistoryRepository(
    context: Context,
) {
    private val dao = SwayWayDatabase.getInstance(context).routeSampleDao()

    val historyFlow: Flow<History> =
        dao
            .observeSamples()
            .map { entities -> History(entities.map { it.toDomain() }) }

    suspend fun addSample(sample: RouteSample) {
        dao.insert(RouteSampleEntity.fromDomain(sample))
    }

    suspend fun exportJsonl(): String = History(dao.listSamples().map { it.toDomain() }).toJsonl()

    suspend fun clear() {
        dao.clear()
    }
}
