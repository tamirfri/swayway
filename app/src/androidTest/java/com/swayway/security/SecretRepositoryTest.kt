package com.swayway.security

import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.domain.Secrets
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SecretRepositoryTest {
    private lateinit var secretRepository: SecretRepository

    @BeforeEach
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        secretRepository = SecretRepository(context)
        // Clear existing secrets so tests don't depend on each other.
        secretRepository.saveSecrets(Secrets(null, null))
    }

    companion object {
        @JvmStatic
        @Suppress("unused")
        fun roundTripCases(): List<Secrets> =
            listOf(
                // Both keys populated — the canonical happy path.
                Secrets(
                    googleRoutesApiKey = "test_google_key_with_some_length_AIzaSy123456",
                    telegramBotToken = "1234567890:ABCdefGhIJKlMnOpQrStUvWxYz",
                ),
                // Only Google key.
                Secrets(googleRoutesApiKey = "google_only_key", telegramBotToken = null),
                // Only Telegram token.
                Secrets(googleRoutesApiKey = null, telegramBotToken = "telegram_only_token"),
            )
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @MethodSource("roundTripCases")
    fun saveThenGetReturnsTheSameSecrets(secrets: Secrets) {
        secretRepository.saveSecrets(secrets)
        val retrieved = secretRepository.getSecrets()
        assertEquals(secrets.googleRoutesApiKey, retrieved.googleRoutesApiKey)
        assertEquals(secrets.telegramBotToken, retrieved.telegramBotToken)
    }

    @Test
    fun emptyStoreReturnsNullForBothSecrets() {
        val retrieved = secretRepository.getSecrets()
        assertNull(retrieved.googleRoutesApiKey)
        assertNull(retrieved.telegramBotToken)
    }

    @Test
    fun savingNullClearsAPreviouslyPersistedSecret() {
        secretRepository.saveSecrets(
            Secrets(googleRoutesApiKey = "to-be-cleared", telegramBotToken = "also-cleared"),
        )
        secretRepository.saveSecrets(Secrets(googleRoutesApiKey = null, telegramBotToken = null))

        val retrieved = secretRepository.getSecrets()
        assertNull(retrieved.googleRoutesApiKey)
        assertNull(retrieved.telegramBotToken)
    }
}
