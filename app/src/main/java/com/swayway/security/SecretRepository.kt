package com.swayway.security

import android.content.Context
import com.swayway.domain.Secrets

class SecretRepository(
    context: Context,
) {
    private val sharedPreferences = context.getSharedPreferences("secrets", Context.MODE_PRIVATE)
    private val cryptoManager = CryptoManager()

    fun getSecrets(): Secrets {
        val encryptedGoogleKey = sharedPreferences.getString(KEY_GOOGLE_ROUTES_API_KEY, null)
        val encryptedTelegramToken = sharedPreferences.getString(KEY_TELEGRAM_BOT_TOKEN, null)

        return Secrets(
            googleRoutesApiKey = encryptedGoogleKey?.let { cryptoManager.decrypt(it) },
            telegramBotToken = encryptedTelegramToken?.let { cryptoManager.decrypt(it) },
        )
    }

    fun saveSecrets(secrets: Secrets) {
        sharedPreferences.edit().apply {
            putString(KEY_GOOGLE_ROUTES_API_KEY, secrets.googleRoutesApiKey?.let { cryptoManager.encrypt(it) })
            putString(KEY_TELEGRAM_BOT_TOKEN, secrets.telegramBotToken?.let { cryptoManager.encrypt(it) })
            apply()
        }
    }

    companion object {
        private const val KEY_GOOGLE_ROUTES_API_KEY = "google_routes_api_key"
        private const val KEY_TELEGRAM_BOT_TOKEN = "telegram_bot_token"
    }
}
