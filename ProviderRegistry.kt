package com.example.novaaiagent.core.ai

class ProviderRegistry(
    providers: List<AiProvider>
) {
    private val map = providers.associateBy { it.id }.toMutableMap()

    fun register(provider: AiProvider) {
        map[provider.id] = provider
    }

    /**
     * Returns only an explicitly registered provider.
     * Never silently falls back to another provider.
     */
    fun get(id: String): AiProvider? = map[id]

    fun listAll(): List<AiProvider> = map.values.toList()

    fun defaultProvider(): AiProvider? = map.values.firstOrNull()
}
