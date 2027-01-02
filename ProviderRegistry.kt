package com.example.novaaiagent.core.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Explicit opt-outs survive provider selection, discovery and process restart. */
class AgentAvailabilityPolicy(
    initialDisabled: Set<String> = emptySet(),
    private val persist: (Set<String>) -> Boolean = { true }
) {
    private val state = MutableStateFlow(initialDisabled.toSet())
    val disabled = state.asStateFlow()
    private var durable = initialDisabled.toSet()
    fun isEnabled(id: String): Boolean = id !in state.value

    @Synchronized
    fun setEnabled(id: String, enabled: Boolean): Boolean {
        val next = if (enabled) state.value - id else state.value + id
        if (next == state.value && next == durable) return true
        // A failed write must not activate a model against the last durable decision.
        val saved = runCatching { persist(next) }.getOrDefault(false)
        if (saved) durable = next
        if (saved || !enabled) state.value = next
        return saved
    }
}

private class AvailabilityGuard(
    private val delegate: AiProvider,
    private val availability: AgentAvailabilityPolicy
) : AiProvider by delegate {
    private fun disabled() = AiResult.Failure(403, "این ایجنت غیرفعال است؛ آن را در تنظیمات فعال کنید.", "This agent is disabled. Enable it in settings.")
    override suspend fun sendMessage(apiKey: String, request: AiRequest): AiResult<AiResponse> =
        if (availability.isEnabled(id)) {
            val result = delegate.sendMessage(apiKey, request)
            if (availability.isEnabled(id)) result else disabled()
        } else disabled()
    override suspend fun testConnection(apiKey: String, model: String): AiResult<AiUsage> =
        if (availability.isEnabled(id)) delegate.testConnection(apiKey, model) else disabled()
    override suspend fun fetchModels(apiKey: String): AiResult<List<String>> =
        if (availability.isEnabled(id)) delegate.fetchModels(apiKey) else disabled()
}

class ProviderRegistry(
    providers: List<AiProvider>,
    val availability: AgentAvailabilityPolicy = AgentAvailabilityPolicy()
) {
    private fun guarded(provider: AiProvider): AiProvider = ReliableAiProvider(AvailabilityGuard(provider, availability))
    private val map = providers.associate { it.id to guarded(it) }.toMutableMap()

    fun register(provider: AiProvider) {
        map[provider.id] = guarded(provider)
    }

    /** Returns only the explicitly registered provider; unknown IDs must never route to a different backend. */
    fun get(id: String): AiProvider? = map[id]

    internal fun geminiForSummary(selectedId: String?): AiProvider? =
        if (selectedId == "gemini" && availability.isEnabled("gemini")) get("gemini") else null

    fun listAll(): List<AiProvider> = map.values.toList()

    fun defaultProvider(): AiProvider? = map.values.firstOrNull { availability.isEnabled(it.id) }
}
