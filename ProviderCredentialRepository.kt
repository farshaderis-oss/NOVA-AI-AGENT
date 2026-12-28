package com.example.novaaiagent.data

import com.example.novaaiagent.core.security.SecureStorageManager

/** Owns provider credential persistence; UI state holders never handle encryption details. */
class ProviderCredentialRepository(private val secureStorage: SecureStorageManager) {
    fun save(providerId: String, apiKey: String): Boolean = secureStorage.saveProviderKey(providerId, apiKey)
    fun read(providerId: String): String? = secureStorage.getProviderKey(providerId)
    fun has(providerId: String): Boolean = secureStorage.hasProviderKey(providerId)
    fun delete(providerId: String) = secureStorage.deleteProviderKey(providerId)
    fun saveGemini(apiKey: String): Boolean = secureStorage.saveApiKey(apiKey)
    fun saveOpenRouter(apiKey: String): Boolean = secureStorage.saveOpenRouterKey(apiKey)
    fun saveLocalServer(apiKey: String): Boolean = secureStorage.saveLocalServerKey(apiKey)
}
