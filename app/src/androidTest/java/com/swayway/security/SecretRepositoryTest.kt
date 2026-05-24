package com.swayway.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.swayway.domain.Secrets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SecretRepositoryTest {
    private lateinit var secretRepository: SecretRepository

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        secretRepository = SecretRepository(context)
        // Clear existing secrets for a clean test
        secretRepository.saveSecrets(Secrets(null, null))
    }

    @Test
    fun testSaveAndGetSecrets() {
        val testSecrets =
            Secrets(
                googleRoutesApiKey = "test_google_key",
                telegramBotToken = "test_telegram_token",
            )

        secretRepository.saveSecrets(testSecrets)

        val retrievedSecrets = secretRepository.getSecrets()

        assertEquals(testSecrets.googleRoutesApiKey, retrievedSecrets.googleRoutesApiKey)
        assertEquals(testSecrets.telegramBotToken, retrievedSecrets.telegramBotToken)
    }

    @Test
    fun testGetEmptySecrets() {
        val retrievedSecrets = secretRepository.getSecrets()
        assertNull(retrievedSecrets.googleRoutesApiKey)
        assertNull(retrievedSecrets.telegramBotToken)
    }
}
