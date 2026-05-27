package com.swayway.data.history

import android.content.Context
import android.util.Log
import com.swayway.domain.History
import com.swayway.domain.RouteSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RouteHistoryRepository internal constructor(
    private val dao: RouteSampleDao,
) {
    constructor(context: Context) : this(SwayWayDatabase.getInstance(context).routeSampleDao())

    // catch{} keeps a transient SQLite error from cancelling the upstream Flow
    // and stranding the StateFlow at History() forever. We log + emit empty
    // so the UI degrades gracefully rather than freezing on the initial value.
    val historyFlow: Flow<History> =
        dao
            .observeSamples()
            .map { entities -> History(entities.map { it.toDomain() }) }
            // Room re-emits on every transaction touching route_samples, even
            // when the result list is identical. Without distinctUntilChanged,
            // every CommuteWorker addSample triggers a recomposition for every
            // history-watching screen even if observers can't tell the
            // difference. data class equality on History is structural.
            .distinctUntilChanged()
            .catch { e ->
                Log.e(TAG, "history flow failed; emitting empty", e)
                emit(History())
            }

    suspend fun addSample(sample: RouteSample) {
        dao.insert(RouteSampleEntity.fromDomain(sample))
    }

    suspend fun exportJsonl(): String = History(dao.listSamples().map { it.toDomain() }).toJsonl()

    suspend fun deleteSamples(ids: Set<Long>) {
        val rowIds = ids.filter { it > 0 }
        if (rowIds.isNotEmpty()) dao.deleteByIds(rowIds)
    }

    suspend fun clear() {
        dao.clear()
    }

    companion object {
        private const val TAG = "RouteHistoryRepository"
    }
}
