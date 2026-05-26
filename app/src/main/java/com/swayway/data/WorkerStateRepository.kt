package com.swayway.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.swayway.domain.AppConfigJson
import com.swayway.domain.WorkerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.workerStateDataStore by preferencesDataStore(name = "worker_state")

/**
 * Persistence for worker-only bookkeeping (loud-message tracking, pin id).
 * Lives in its own DataStore file so writes from CommuteWorker don't churn
 * the AppConfig flow that ConfigScreen's draft state observes — the draft
 * would otherwise reset on every loud-alert tick and silently discard any
 * unsaved user edits.
 *
 * Reads use a read-modify-write transform inside `dataStore.edit { }` so the
 * worker can update one field (e.g. lastLoudAtEpochMillis) without holding
 * a stale snapshot of the whole struct across network I/O.
 */
class WorkerStateRepository(
    private val context: Context,
) {
    private val key = stringPreferencesKey("worker_state")

    val stateFlow: Flow<WorkerState> =
        context.workerStateDataStore.data.map { preferences ->
            AppConfigJson.decodeWorkerState(preferences[key])
        }

    /**
     * Atomic read-modify-write. The transform runs inside DataStore's `edit`
     * block, so two concurrent writers see a consistent snapshot rather than
     * each holding a copy from before the other's update.
     */
    suspend fun update(transform: (WorkerState) -> WorkerState) {
        context.workerStateDataStore.edit { preferences ->
            val current = AppConfigJson.decodeWorkerState(preferences[key])
            preferences[key] = AppConfigJson.encode(transform(current))
        }
    }
}
