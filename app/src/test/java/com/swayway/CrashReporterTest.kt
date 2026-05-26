package com.swayway

import org.junit.jupiter.api.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashReporterTest {
    @Test
    fun redactCrashReportRemovesKnownSecretShapes() {
        val source =
            """
            token=123456789:abcdefghijklmnopqrstuvwxyz
            url=https://api.telegram.org/bot123456789:abcdefghijklmnopqrstuvwxyz/sendMessage
            key=AIzaSyABCDEFGHIJKLMNOPQRSTUVWXYZ123456
            """.trimIndent()

        val redacted = source.redactCrashReport()

        assertFalse(redacted.contains("123456789:abcdefghijklmnopqrstuvwxyz"))
        assertFalse(redacted.contains("AIzaSyABCDEFGHIJKLMNOPQRSTUVWXYZ123456"))
        assertTrue(redacted.contains("<telegram-token-redacted>"))
        assertTrue(redacted.contains("<google-api-key-redacted>"))
    }
}
