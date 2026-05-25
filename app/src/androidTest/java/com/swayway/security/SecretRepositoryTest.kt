package com.swayway.security

import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.domain.Secrets
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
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

    @ParameterizedTest(name = "[{index}] google={0} telegram={1}")
    @CsvSource(
        // googleRoutesApiKey                    | telegramBotToken
        // Both keys populated — canonical happy path.
        "'test_google_key_AIzaSy123456',          '1234567890:ABCdefGhIJKlMnOp'",
        // Only Google key.
        "'google_only_key',                                                    ",
        // Only Telegram token.
        "                                  ,      'telegram_only_token'",
    )
    fun saveThenGetReturnsTheSameSecrets(
        googleKey: String?,
        telegramToken: String?,
    ) {
        val secrets = Secrets(googleRoutesApiKey = googleKey, telegramBotToken = telegramToken)
        secretRepository.saveSecrets(secrets)
        val retrieved = secretRepository.getSecrets()
        assertEquals(googleKey, retrieved.googleRoutesApiKey)
        assertEquals(telegramToken, retrieved.telegramBotToken)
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
