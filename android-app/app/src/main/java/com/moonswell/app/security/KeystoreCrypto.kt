package com.moonswell.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM encryption for API keys & MCP bearer tokens.
 */
object KeystoreCrypto {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "moonswell_api_vault_v2"
    private const val LEGACY_KEY_ALIAS = "antigravity_api_vault_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX = "enc_v2:"
    private const val LEGACY_PREFIX = "enc_v1:"

    private fun readKey(alias: String): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        return (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.secretKey
    }

    @Synchronized
    private fun getOrCreateKey(): SecretKey {
        readKey(KEY_ALIAS)?.let { return it }

        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE).apply {
            init(spec)
        }.generateKey()
    }

    fun needsEncryption(value: String) =
        value.isNotBlank() && !value.startsWith(PREFIX) && !value.startsWith(LEGACY_PREFIX)

    class EncryptionUnavailable(cause: Exception) : Exception(cause)

    fun encrypt(plainText: String): String {
        if (plainText.isBlank()) return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val dataB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "$PREFIX$ivB64:$dataB64"
        } catch (failure: Exception) {
            throw EncryptionUnavailable(failure)
        }
    }

    fun decrypt(stored: String): String {
        if (stored.isBlank()) return ""
        val legacy = stored.startsWith(LEGACY_PREFIX)
        if (!legacy && !stored.startsWith(PREFIX)) return stored
        return runCatching {
            val parts = stored.removePrefix(if (legacy) LEGACY_PREFIX else PREFIX).split(":")
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val key = readKey(if (legacy) LEGACY_KEY_ALIAS else KEY_ALIAS) ?: return ""
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun maskKey(plainKey: String): String {
        val trimmed = plainKey.trim()
        return when {
            trimmed.length <= 12 -> "••••"
            else -> "${trimmed.take(5)}••••${trimmed.takeLast(4)}"
        }
    }
}
