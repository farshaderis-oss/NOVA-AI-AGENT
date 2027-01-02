package com.example.novaaiagent.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class SecretWriteResult { SAVED, SAVED_AFTER_KEY_RESET, REMOVED, FAILED }

class SecureStorageManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private fun getOrCreateKey(forceRecreate: Boolean = false): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (forceRecreate && keyStore.containsAlias(KEY_ALIAS)) {
            keyStore.deleteEntry(KEY_ALIAS)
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
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    @Volatile
    var lastWriteResult: SecretWriteResult = SecretWriteResult.SAVED
        private set

    @Synchronized
    fun saveSecret(key: String, plainValue: String): Boolean {
        if (plainValue.isBlank()) {
            return removeSecretConfirmed(key)
        }
        return try {
            encryptAndStore(key, plainValue, forceRecreate = false)
            lastWriteResult = SecretWriteResult.SAVED
            true
        } catch (_: KeyPermanentlyInvalidatedException) {
            // Keystore invalidation makes old ciphertext unreadable. Clear only this vault,
            // recreate the key and persist the currently submitted secret; report the reset.
            try {
                // Commit the reset and new ciphertext together; do not clear first.
                encryptAndStore(key, plainValue, forceRecreate = true, clearVault = true)
                lastWriteResult = SecretWriteResult.SAVED_AFTER_KEY_RESET
                true
            } catch (_: Exception) {
                lastWriteResult = SecretWriteResult.FAILED
                false
            }
        } catch (_: Exception) {
            lastWriteResult = SecretWriteResult.FAILED
            false
        }
    }

    private fun encryptAndStore(key: String, plainValue: String, forceRecreate: Boolean, clearVault: Boolean = false) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // Let Android Keystore generate a fresh nonce while randomized encryption is enforced.
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(forceRecreate))
        val ivBytes = requireNotNull(cipher.iv)
        require(ivBytes.size == GCM_IV_BYTES) { "Unexpected AES-GCM IV size" }
        val iv = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
        val encrypted = cipher.doFinal(plainValue.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        val editor = prefs.edit()
        if (clearVault) editor.clear()
        check(editor.putString(key, "$FORMAT_V2_PREFIX$iv:$encoded").commit()) { "Secure preference commit failed" }
    }

    @Synchronized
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
            // Reading must never create a fresh key for existing ciphertext.
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey ?: return null
            cipher.init(Cipher.DECRYPT_MODE, existingKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: KeyPermanentlyInvalidatedException) {
            // Leave ciphertext untouched; only an explicit write can reset the vault.
            null
        } catch (_: Exception) {
            null
        }
    }

    fun hasSecret(key: String): Boolean = !getSecret(key).isNullOrBlank()

    @Synchronized
    fun removeSecret(key: String) {
        removeSecretConfirmed(key)
    }

    private fun removeSecretConfirmed(key: String): Boolean {
        val removed = try { prefs.edit().remove(key).commit() } catch (_: Exception) { false }
        lastWriteResult = if (removed) SecretWriteResult.REMOVED else SecretWriteResult.FAILED
        return removed
    }

    fun saveApiKey(apiKey: String): Boolean = saveSecret(KEY_GEMINI_API, apiKey.trim())
    fun getApiKey(): String? = getSecret(KEY_GEMINI_API)
    fun hasApiKey(): Boolean = hasSecret(KEY_GEMINI_API)
    fun clearApiKey() = removeSecret(KEY_GEMINI_API)

    fun saveOpenRouterKey(apiKey: String): Boolean = saveSecret(KEY_OPENROUTER_API, apiKey.trim())
    fun getOpenRouterKey(): String? = getSecret(KEY_OPENROUTER_API)
    fun hasOpenRouterKey(): Boolean = hasSecret(KEY_OPENROUTER_API)
    fun clearOpenRouterKey() = removeSecret(KEY_OPENROUTER_API)

    // Three user-provided standby keys; no automatic creation, export, or plaintext storage.
    @Synchronized
    fun saveOpenRouterBackupKey(slot: Int, key: String): Boolean {
        if (slot !in 1..3 || key.trim().length !in 12..512 || key.any { it.isWhitespace() }) return false
        val clean = key.trim()
        if (clean == getOpenRouterKey() || (1..3).any { it != slot && getOpenRouterBackupKey(it) == clean }) return false
        return saveSecret("openrouter_backup_$slot", clean)
    }
    private fun getOpenRouterBackupKey(slot: Int): String? = if (slot in 1..3) getSecret("openrouter_backup_$slot") else null
    fun openRouterBackupSlots(): Set<Int> = (1..3).filter { !getOpenRouterBackupKey(it).isNullOrBlank() }.toSet()
    @Synchronized
    fun removeOpenRouterBackupKey(slot: Int): Boolean = slot in 1..3 && removeSecretConfirmed("openrouter_backup_$slot")
    fun authorizedOpenRouterBackupKeys(primary: String): List<String> = if (primary.isNotBlank() && primary == getOpenRouterKey())
        (1..3).mapNotNull(::getOpenRouterBackupKey).filter { it.isNotBlank() && it != primary }.distinct() else emptyList()

    fun saveLocalServerKey(apiKey: String): Boolean = saveSecret(KEY_LOCAL_SERVER_API, apiKey.trim())
    fun getLocalServerKey(): String? = getSecret(KEY_LOCAL_SERVER_API)
    fun hasLocalServerKey(): Boolean = hasSecret(KEY_LOCAL_SERVER_API)
    fun clearLocalServerKey() = removeSecret(KEY_LOCAL_SERVER_API)

    // Isolated per-provider API key storage (fixes shared key leakage across local/custom providers)
    fun saveProviderKey(providerId: String, apiKey: String): Boolean {
        val safeId = providerId.lowercase().replace(Regex("[^a-z0-9_.-]"), "_")
        return when (safeId) {
            "gemini" -> saveApiKey(apiKey)
            "openrouter" -> saveOpenRouterKey(apiKey)
            else -> saveSecret("provider_key_$safeId", apiKey.trim())
        }
    }

    fun getProviderKey(providerId: String): String? {
        val safeId = providerId.lowercase().replace(Regex("[^a-z0-9_.-]"), "_")
        return when (safeId) {
            "gemini" -> getApiKey()
            "openrouter" -> getOpenRouterKey()
            else -> getSecret("provider_key_$safeId")
        }
    }

    fun hasProviderKey(providerId: String): Boolean = !getProviderKey(providerId).isNullOrBlank()

    fun deleteProviderKey(providerId: String) {
        val safeId = providerId.lowercase().replace(Regex("[^a-z0-9_.-]"), "_")
        when (safeId) {
            "gemini" -> clearApiKey()
            "openrouter" -> clearOpenRouterKey()
            else -> removeSecret("provider_key_$safeId")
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
