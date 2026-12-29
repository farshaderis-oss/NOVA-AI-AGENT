package com.example.novaaiagent.core.ai

class ProviderRegistry(
    providers: List<AiProvider>
) {
    private val map = providers.associate { it.id to ReliableAiProvider(it) }.toMutableMap()

    fun register(provider: AiProvider) {
        map[provider.id] = ReliableAiProvider(provider)
    }

    /** Returns only the explicitly registered provider; unknown IDs must never route to a different backend. */
    fun get(id: String): AiProvider? = map[id]

    internal fun geminiForSummary(selectedId: String?): AiProvider? =
        if (selectedId == "gemini") get("gemini") else null

    fun listAll(): List<AiProvider> = map.values.toList()

    fun defaultProvider(): AiProvider? = map.values.firstOrNull()
}
