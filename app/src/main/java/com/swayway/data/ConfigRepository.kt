package com.swayway.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.swayway.domain.AppConfig
import com.swayway.domain.AppConfigJson
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "config")

/**
 * Thin DataStore adapter over [AppConfigJson]. JSON policy (unknown-key
 * tolerance, default fallback) lives in [AppConfigJson] so it's
 * JVM-testable without an Android DataStore.
 */
class ConfigRepository(
    private val context: Context,
) {
    private val configKey = stringPreferencesKey("app_config")

    val configFlow: Flow<AppConfig> =
        context.dataStore.data.map { preferences ->
            AppConfigJson.decode(preferences[configKey])
        }

    suspend fun updateConfig(config: AppConfig) {
        context.dataStore.edit { preferences ->
            preferences[configKey] = AppConfigJson.encode(config)
        }
    }
}
