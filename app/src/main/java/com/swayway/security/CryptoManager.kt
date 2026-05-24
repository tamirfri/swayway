package com.swayway.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class CryptoManager {
    private val keyStore =
        KeyStore.getInstance("AndroidKeyStore").apply {
            load(null)
        }

    private fun getKey(): SecretKey =
        synchronized(KEY_LOCK) {
            val existingKey = keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry
            existingKey?.secretKey ?: createKey()
        }

    private fun createKey(): SecretKey =
        KeyGenerator
            .getInstance(ALGORITHM)
            .apply {
                init(
                    KeyGenParameterSpec
                        .Builder(
                            ALIAS,
                            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                        ).setBlockModes(BLOCK_MODE)
                        .setEncryptionPaddings(PADDING)
                        .setUserAuthenticationRequired(false)
                        .setRandomizedEncryptionRequired(true)
                        .build(),
                )
            }.generateKey()

    private val encryptCipher get() =
        Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.ENCRYPT_MODE, getKey())
        }

    private fun getDecryptCipherForIv(iv: ByteArray): Cipher =
        Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, getKey(), GCMParameterSpec(128, iv))
        }

    fun encrypt(text: String): String? {
        if (text.isEmpty()) return null
        val cipher = encryptCipher
        val encryptedBytes = cipher.doFinal(text.toByteArray())
        val combined = cipher.iv + encryptedBytes
        return android.util.Base64.encodeToString(combined, android.util.Base64.DEFAULT)
    }

    fun decrypt(encryptedBase64: String): String? {
        if (encryptedBase64.isEmpty()) return null
        return try {
            val combined = android.util.Base64.decode(encryptedBase64, android.util.Base64.DEFAULT)
            if (combined.size < IV_BYTES) return null
            val iv = combined.copyOfRange(0, IV_BYTES)
            val encryptedBytes = combined.copyOfRange(IV_BYTES, combined.size)
            String(getDecryptCipherForIv(iv).doFinal(encryptedBytes))
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "Failed to decrypt secret; key may have been invalidated", e)
            null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Failed to decode encrypted secret", e)
            null
        }
    }

    companion object {
        private const val TAG = "CryptoManager"
        private const val ALIAS = "secret_key"
        private const val ALGORITHM = KeyProperties.KEY_ALGORITHM_AES
        private const val BLOCK_MODE = KeyProperties.BLOCK_MODE_GCM
        private const val PADDING = KeyProperties.ENCRYPTION_PADDING_NONE
        private const val TRANSFORMATION = "$ALGORITHM/$BLOCK_MODE/$PADDING"
        private const val IV_BYTES = 12
        private val KEY_LOCK = Any()
    }
}
