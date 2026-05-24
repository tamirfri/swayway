package com.swayway.security

import android.content.Context
import android.content.SharedPreferences
import com.swayway.domain.Secrets
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

class SecretRepository(
    context: Context,
) {
    private val sharedPreferences = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)
    private val cryptoManager = CryptoManager()

    /**
     * Cold flow that emits the current decrypted secrets on collection and again whenever
     * SharedPreferences changes (i.e. saveSecrets writes). Decryption happens inside the
     * collector's dispatcher — wire `.flowOn(Dispatchers.IO)` at the consumer if you want
     * to keep crypto off Main.
     */
    val secretsFlow: Flow<Secrets> =
        callbackFlow {
            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == KEY_GOOGLE_ROUTES_API_KEY || key == KEY_TELEGRAM_BOT_TOKEN) {
                        trySend(getSecrets())
                    }
                }
            trySend(getSecrets())
            sharedPreferences.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { sharedPreferences.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

    fun getSecrets(): Secrets {
        val encryptedGoogleKey = sharedPreferences.getString(KEY_GOOGLE_ROUTES_API_KEY, null)
        val encryptedTelegramToken = sharedPreferences.getString(KEY_TELEGRAM_BOT_TOKEN, null)

        return Secrets(
            googleRoutesApiKey = encryptedGoogleKey?.let { cryptoManager.decrypt(it) },
            telegramBotToken = encryptedTelegramToken?.let { cryptoManager.decrypt(it) },
        )
    }

    /**
     * Writes both encrypted secrets synchronously. Uses commit() (not apply())
     * because a BYOK setup flow expects "Save returned" to mean "the key is
     * durable on disk" — a process kill between apply()'s in-memory write and
     * its async fsync would lose the user's just-pasted token. AppViewModel
     * already calls this from Dispatchers.IO so the Main thread never blocks.
     */
    fun saveSecrets(secrets: Secrets) {
        sharedPreferences.edit().apply {
            putString(KEY_GOOGLE_ROUTES_API_KEY, secrets.googleRoutesApiKey?.let { cryptoManager.encrypt(it) })
            putString(KEY_TELEGRAM_BOT_TOKEN, secrets.telegramBotToken?.let { cryptoManager.encrypt(it) })
            commit()
        }
    }

    companion object {
        private const val KEY_GOOGLE_ROUTES_API_KEY = "google_routes_api_key"
        private const val KEY_TELEGRAM_BOT_TOKEN = "telegram_bot_token"
    }
}
