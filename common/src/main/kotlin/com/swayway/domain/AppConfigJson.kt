package com.swayway.domain

import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
 *   converges to the latest field set with each save.
 *
 * Centralizing the policy here means:
 *   - One place to update if we add migration logic later.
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

    /**
     * Decode [json] into an [AppConfig], or [AppConfig] defaults if the
     * input can't be parsed at all (truly malformed, not just schema drift).
     * Returns null only when the caller passes null — empty/blank input is
     * treated as "no persisted config yet" and yields defaults.
     */
    fun decode(json: String?): AppConfig {
        val text = json?.takeIf { it.isNotBlank() } ?: return AppConfig()
        return try {
            FORGIVING_READER.decodeFromString<AppConfig>(text)
        } catch (_: SerializationException) {
            AppConfig()
        }
    }

    /** Encode [config] using the current schema's exact shape. */
    fun encode(config: AppConfig): String = FORGIVING_READER.encodeToString(config)
}
