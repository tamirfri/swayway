package com.swayway.domain

import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * JSON I/O for the persisted [AppConfig] blob.
 *
 * Treat the persisted JSON as a versioned schema we own end-to-end:
 *
 * - **Reads** are *forgiving*: tolerate unknown keys (so an older binary
 *   doesn't crash on a newer blob, and a newer binary doesn't crash on an
 *   older blob with removed keys), and fall back to the default [AppConfig]
 *   on truly malformed JSON. Field defaults in [AppConfig]'s primary
 *   constructor handle missing keys automatically.
 * - **Writes** are *exact*: use the current schema's shape so on-disk JSON
 *   converges to the latest field set with each save. Exact and forgiving
 *   are separate Json instances so a future change to read-tolerance flags
 *   can't silently change the written shape.
 *
 * Centralizing the policy here means:
 *   - Pure, JVM-testable: schema-drift cases don't need a DataStore.
 *   - The repository layer is a thin adapter that doesn't decide policy.
 */
object AppConfigJson {
    private val FORGIVING_READER =
        Json {
            ignoreUnknownKeys = true
            isLenient = false
            // Don't coerce malformed values to defaults silently — we want a
            // SerializationException there so the catch block kicks in
            // explicitly. Unknown *keys* are the only schema-drift case we
            // tolerate; bad *values* are still a hard failure.
            coerceInputValues = false
        }

    private val EXACT_WRITER = Json

    fun decode(json: String?): AppConfig {
        val text = json?.takeIf { it.isNotBlank() } ?: return AppConfig()
        return try {
            FORGIVING_READER.decodeFromString<AppConfig>(withLegacyDurationTargets(text))
        } catch (_: SerializationException) {
            AppConfig()
        }
    }

    fun encode(config: AppConfig): String = EXACT_WRITER.encodeToString(config)

    fun decodeWorkerState(json: String?): WorkerState {
        val text = json?.takeIf { it.isNotBlank() } ?: return WorkerState()
        return try {
            FORGIVING_READER.decodeFromString<WorkerState>(text)
        } catch (_: SerializationException) {
            WorkerState()
        }
    }

    fun encode(state: WorkerState): String = EXACT_WRITER.encodeToString(state)

    private fun withLegacyDurationTargets(text: String): String {
        val element = FORGIVING_READER.parseToJsonElement(text)
        if (element !is JsonObject) return text

        val legacyTarget = element["alertThresholdMinutes"] ?: return text
        val migrated = element.jsonObject.toMutableMap()
        migrated.putIfAbsent("homeToWorkDurationTargetMinutes", legacyTarget)
        migrated.putIfAbsent("workToHomeDurationTargetMinutes", legacyTarget)
        return JsonObject(migrated).toString()
    }
}
