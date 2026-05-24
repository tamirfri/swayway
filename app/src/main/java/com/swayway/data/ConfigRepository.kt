package com.swayway.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.swayway.domain.AppConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "config")

class ConfigRepository(
    private val context: Context,
) {
    private val configKey = stringPreferencesKey("app_config")

    val configFlow: Flow<AppConfig> =
        context.dataStore.data.map { preferences ->
            val jsonString = preferences[configKey] ?: return@map AppConfig()
            try {
                Json.decodeFromString<AppConfig>(jsonString)
            } catch (e: SerializationException) {
                Log.e(
                    TAG,
                    "Persisted AppConfig failed to decode; falling back to defaults. " +
                        "Investigate before the next write overwrites the on-disk blob.",
                    e,
                )
                AppConfig()
            }
        }

    suspend fun updateConfig(config: AppConfig) {
        context.dataStore.edit { preferences ->
            preferences[configKey] = Json.encodeToString(config)
        }
    }

    companion object {
        private const val TAG = "ConfigRepository"
    }
}
