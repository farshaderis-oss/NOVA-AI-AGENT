package com.example.novaaiagent.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureStorageManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val secureRandom = SecureRandom()

    private fun getOrCreateKey(forceRecreate: Boolean = false): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (forceRecreate && keyStore.containsAlias(KEY_ALIAS)) {
            runCatching { keyStore.deleteEntry(KEY_ALIAS) }
        }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(false)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun saveSecret(key: String, plainValue: String) {
        if (plainValue.isBlank()) {
            removeSecret(key)
            return
        }
        try {
            encryptAndStore(key, plainValue, forceRecreate = false)
        } catch (_: KeyPermanentlyInvalidatedException) {
            prefs.edit().clear().apply()
            encryptAndStore(key, plainValue, forceRecreate = true)
        } catch (_: Exception) {
            // Never log secret values.
        }
    }

    private fun encryptAndStore(key: String, plainValue: String, forceRecreate: Boolean) {
        val ivBytes = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(forceRecreate), GCMParameterSpec(GCM_TAG_BITS, ivBytes))
        val iv = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
        val encrypted = cipher.doFinal(plainValue.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        prefs.edit()
            .putString(key, "$FORMAT_V2_PREFIX$iv:$encoded")
            .apply()
    }

    fun getSecret(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        val payload = if (stored.startsWith(FORMAT_V2_PREFIX)) {
            stored.removePrefix(FORMAT_V2_PREFIX)
        } else {
            stored // Backward compatible with legacy v1 format
        }
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: KeyPermanentlyInvalidatedException) {
            removeSecret(key)
            null
        } catch (_: Exception) {
            null
        }
    }

    fun hasSecret(key: String): Boolean = !getSecret(key).isNullOrBlank()

    fun removeSecret(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun saveApiKey(apiKey: String) = saveSecret(KEY_GEMINI_API, apiKey.trim())
    fun getApiKey(): String? = getSecret(KEY_GEMINI_API)
    fun hasApiKey(): Boolean = hasSecret(KEY_GEMINI_API)
    fun clearApiKey() = removeSecret(KEY_GEMINI_API)

    fun saveOpenRouterKey(apiKey: String) = saveSecret(KEY_OPENROUTER_API, apiKey.trim())
    fun getOpenRouterKey(): String? = getSecret(KEY_OPENROUTER_API)
    fun hasOpenRouterKey(): Boolean = hasSecret(KEY_OPENROUTER_API)
    fun clearOpenRouterKey() = removeSecret(KEY_OPENROUTER_API)

    fun saveLocalServerKey(apiKey: String) = saveSecret(KEY_LOCAL_SERVER_API, apiKey.trim())
    fun getLocalServerKey(): String? = getSecret(KEY_LOCAL_SERVER_API)
    fun hasLocalServerKey(): Boolean = hasSecret(KEY_LOCAL_SERVER_API)
    fun clearLocalServerKey() = removeSecret(KEY_LOCAL_SERVER_API)

    // Isolated per-provider API key storage (fixes shared key leakage across local/custom providers)
    fun saveProviderKey(providerId: String, apiKey: String) {
        when (providerId) {
            "gemini" -> saveApiKey(apiKey)
            "openrouter" -> saveOpenRouterKey(apiKey)
            else -> saveSecret("provider_key_$providerId", apiKey.trim())
        }
    }

    fun getProviderKey(providerId: String): String? {
        return when (providerId) {
            "gemini" -> getApiKey()
            "openrouter" -> getOpenRouterKey()
            else -> getSecret("provider_key_$providerId")
        }
    }

    fun hasProviderKey(providerId: String): Boolean = !getProviderKey(providerId).isNullOrBlank()

    fun deleteProviderKey(providerId: String) {
        when (providerId) {
            "gemini" -> clearApiKey()
            "openrouter" -> clearOpenRouterKey()
            else -> removeSecret("provider_key_$providerId")
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nova_ai_agent_master_aes_gcm_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val GCM_IV_BYTES = 12
        private const val FORMAT_V2_PREFIX = "v2:"
        private const val PREFS_NAME = "nova_secure_vault"
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_OPENROUTER_API = "openrouter_api_key"
        private const val KEY_LOCAL_SERVER_API = "local_server_api_key"
    }
}
