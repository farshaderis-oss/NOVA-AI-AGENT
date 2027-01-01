package com.example.novaaiagent.core.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyInfo
import javax.crypto.SecretKeyFactory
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

/** Reports the actual existing vault key protection; never generates or exposes key material. */
enum class VaultProtectionLevel(val fa: String, val en: String) {
    STRONGBOX("سخت‌افزار StrongBox", "StrongBox hardware"),
    TRUSTED_ENVIRONMENT("سخت‌افزار TEE", "Trusted execution environment"),
    HARDWARE_UNSPECIFIED("سخت‌افزار امن؛ نوع نامشخص", "Secure hardware; type unspecified"),
    SOFTWARE("نرم‌افزاری", "Software-backed"),
    NO_KEY("هنوز کلیدی ساخته نشده", "No existing vault key"),
    UNKNOWN("قابل تأیید نیست", "Not verified");

    fun label(isFa: Boolean) = if (isFa) fa else en

    companion object {
        fun fromSecurityLevel(level: Int): VaultProtectionLevel = when (level) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> STRONGBOX
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> TRUSTED_ENVIRONMENT
            KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> HARDWARE_UNSPECIFIED
            KeyProperties.SECURITY_LEVEL_SOFTWARE -> SOFTWARE
            else -> UNKNOWN
        }
    }
}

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

    private fun existingKey(): SecretKey? =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }.getKey(KEY_ALIAS, null) as? SecretKey

    @Suppress("DEPRECATION")
    fun protectionLevel(): VaultProtectionLevel = try {
        val key = existingKey()
        if (key == null) VaultProtectionLevel.NO_KEY
        else {
            val factory = SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE)
            val info = factory.getKeySpec(key, KeyInfo::class.java) as KeyInfo
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                VaultProtectionLevel.fromSecurityLevel(info.securityLevel)
            else if (info.isInsideSecureHardware) VaultProtectionLevel.HARDWARE_UNSPECIFIED
            else VaultProtectionLevel.SOFTWARE
        }
    } catch (_: Exception) {
        VaultProtectionLevel.UNKNOWN
    }

    @Volatile
    var lastWriteResult: SecretWriteResult = SecretWriteResult.SAVED
        private set

    @Synchronized
    fun saveSecret(key: String, plainValue: String): Boolean {
        if (plainValue.isBlank()) {
            removeSecret(key)
            lastWriteResult = SecretWriteResult.REMOVED
            return true
        }
        return try {
            encryptAndStore(key, plainValue, forceRecreate = false)
            lastWriteResult = SecretWriteResult.SAVED
            true
        } catch (_: KeyPermanentlyInvalidatedException) {
            // User explicitly submitted a new secret. A permanently invalidated key cannot decrypt old ciphertext.
            // Recreate only that invalid key; preserve all other stored ciphertext and report the reset.
            // No vault-wide data deletion, even if re-encryption subsequently fails.
            try {
                encryptAndStore(key, plainValue, forceRecreate = true)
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

    private fun encryptAndStore(key: String, plainValue: String, forceRecreate: Boolean) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // Let Android Keystore generate a fresh nonce while randomized encryption is enforced.
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(forceRecreate))
        val ivBytes = requireNotNull(cipher.iv)
        require(ivBytes.size == GCM_IV_BYTES) { "Unexpected AES-GCM IV size" }
        val iv = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
        val encrypted = cipher.doFinal(plainValue.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(encrypted, Base64.NO_WRAP)
        check(prefs.edit()
            .putString(key, "$FORMAT_V2_PREFIX$iv:$encoded")
            .commit()) { "Secure preference commit failed" }
    }

    fun getSecret(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        val version2 = stored.startsWith(FORMAT_V2_PREFIX)
        val payload = if (version2) {
            stored.removePrefix(FORMAT_V2_PREFIX)
        } else {
            stored // Backward compatible with legacy v1 format
        }
        val parts = payload.split(":", limit = 2)
        if (parts.size != 2) return null
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            if ((version2 && iv.size != GCM_IV_BYTES) || data.size < GCM_TAG_BITS / 8) return null
            val keyMaterial = existingKey() ?: return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, keyMaterial, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: KeyPermanentlyInvalidatedException) {
            // Reading an invalidated/missing key is non-destructive.
            null
        } catch (_: Exception) {
            null
        }
    }

    fun hasSecret(key: String): Boolean = !getSecret(key).isNullOrBlank()

    fun removeSecret(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun saveApiKey(apiKey: String): Boolean = saveSecret(KEY_GEMINI_API, apiKey.trim())
    fun getApiKey(): String? = getSecret(KEY_GEMINI_API)
    fun hasApiKey(): Boolean = hasSecret(KEY_GEMINI_API)
    fun clearApiKey() = removeSecret(KEY_GEMINI_API)

    fun saveOpenRouterKey(apiKey: String): Boolean = saveSecret(KEY_OPENROUTER_API, apiKey.trim())
    fun getOpenRouterKey(): String? = getSecret(KEY_OPENROUTER_API)
    fun hasOpenRouterKey(): Boolean = hasSecret(KEY_OPENROUTER_API)
    fun clearOpenRouterKey() = removeSecret(KEY_OPENROUTER_API)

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
