package com.example.novaaiagent.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SecureStorageManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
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
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun saveSecret(key: String, plainValue: String) {
        if (plainValue.isBlank()) {
            removeSecret(key)
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val encrypted = cipher.doFinal(plainValue.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        prefs.edit()
            .putString(key, "$iv:$encoded")
            .apply()
    }

    fun getSecret(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) return null
        return runCatching {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        }.getOrNull()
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

    fun saveProviderKey(providerId: String, apiKey: String) {
        when (providerId) {
            "gemini" -> saveApiKey(apiKey)
            "openrouter" -> saveOpenRouterKey(apiKey)
            "local_openai", "ollama", "lm_studio", "freellmapi" -> saveLocalServerKey(apiKey)
            else -> saveSecret("provider_key_$providerId", apiKey.trim())
        }
    }

    fun getProviderKey(providerId: String): String? {
        return when (providerId) {
            "gemini" -> getApiKey()
            "openrouter" -> getOpenRouterKey()
            "local_openai", "ollama", "lm_studio", "freellmapi" -> getLocalServerKey()
            else -> getSecret("provider_key_$providerId")
        }
    }

    fun hasProviderKey(providerId: String): Boolean = !getProviderKey(providerId).isNullOrBlank()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nova_ai_agent_master_aes_gcm_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "nova_secure_vault"
        private const val KEY_GEMINI_API = "gemini_api_key"
        private const val KEY_OPENROUTER_API = "openrouter_api_key"
        private const val KEY_LOCAL_SERVER_API = "local_server_api_key"
    }
}
