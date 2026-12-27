package com.example.novaaiagent.core.ai

class ProviderRegistry(
    providers: List<AiProvider>
) {
    private val map = providers.associateBy { it.id }.toMutableMap()

    fun register(provider: AiProvider) {
        map[provider.id] = provider
    }

    fun get(id: String): AiProvider? {
        map[id]?.let { return it }
        return when (id) {
            "local_mediapipe" -> map["local_mediapipe"]
            "gemini" -> map["gemini"]
            "openrouter" -> map["openrouter"]
            else -> map["local_openai"]
        }
    }

    fun listAll(): List<AiProvider> = map.values.toList()

    fun defaultProvider(): AiProvider? = map.values.firstOrNull()
}
