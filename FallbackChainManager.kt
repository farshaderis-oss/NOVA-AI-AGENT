package com.example.novaaiagent.core.ai

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class FallbackModelEntry(
    val id: String,
    val label: String,
    val enabled: Boolean = true,
    val cooldownUntilMillis: Long = 0L,
    val lastError: String? = null
)

class FallbackChainManager(
    initialModels: List<FallbackModelEntry> = defaultFreeModels(),
    initialDisabledModelIds: Set<String> = emptySet(),
    persistDisabledModelIds: (Set<String>) -> Boolean = { true }
) {
    private val availability = AgentAvailabilityPolicy(initialDisabledModelIds + initialModels.filterNot { it.enabled }.map { it.id }, persistDisabledModelIds)
    val disabledModelIds: StateFlow<Set<String>> = availability.disabled
    fun isModelEnabled(id: String): Boolean = availability.isEnabled(id)
    // The upstream auto-router cannot guarantee exclusions for individual models.
    fun canRouteModel(id: String): Boolean = isModelEnabled(id) &&
        (id != "openrouter/free" || availability.disabled.value.none { it != "openrouter/free" })
    private val _entries = MutableStateFlow(initialModels.map { it.copy(enabled = isModelEnabled(it.id)) })
    val entries: StateFlow<List<FallbackModelEntry>> = _entries.asStateFlow()

    @Synchronized
    fun getAvailableCandidates(
        preferredModel: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): List<String> {
        val allEntries = _entries.value
        val enabled = allEntries.filter { canRouteModel(it.id) }
        val ordered = if (!preferredModel.isNullOrBlank()) {
            val configuredPreferred = allEntries.find { it.id == preferredModel }
            // A configured model disabled by the user must never be reintroduced as the preferred model.
            val preferred = when {
                !canRouteModel(preferredModel) -> null
                configuredPreferred?.enabled == true -> configuredPreferred
                configuredPreferred != null -> null
                else -> FallbackModelEntry(preferredModel, preferredModel)
            }
            listOfNotNull(preferred) + enabled.filterNot { it.id == preferredModel }
        } else {
            enabled
        }
        val active = ordered.filter { it.cooldownUntilMillis <= nowMillis }.map { it.id }
        return when {
            active.isNotEmpty() -> active
            ordered.isNotEmpty() -> ordered.map { it.id } // Last-resort retry when every enabled model is cooling down.
            else -> emptyList() // Respect an explicit user choice to disable every model.
        }
    }

    fun markFailed(
        modelId: String,
        httpCode: Int?,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val cooldownMs = when (httpCode) {
            402 -> COOLDOWN_CREDITS_MS
            429 -> COOLDOWN_RATE_LIMIT_MS
            502, 503, 504 -> COOLDOWN_PROVIDER_DOWN_MS
            else -> COOLDOWN_TRANSIENT_MS
        }
        _entries.update { list ->
            list.map {
                if (it.id == modelId) {
                    it.copy(
                        cooldownUntilMillis = nowMillis + cooldownMs,
                        lastError = reason.take(120)
                    )
                } else it
            }
        }
    }

    fun markSuccess(modelId: String) {
        _entries.update { list ->
            list.map {
                if (it.id == modelId) it.copy(cooldownUntilMillis = 0L, lastError = null) else it
            }
        }
    }

    @Synchronized
    fun toggleEnabled(modelId: String): Boolean {
        if (_entries.value.none { it.id == modelId }) return false
        return setModelEnabled(modelId, !isModelEnabled(modelId))
    }

    /** Applies to any discovered ID, without adding it to the automatic free failover chain. */
    @Synchronized
    fun setModelEnabled(modelId: String, enabled: Boolean): Boolean {
        if (modelId.isBlank()) return false
        val saved = availability.setEnabled(modelId, enabled)
        _entries.update { list -> list.map { if (it.id == modelId) it.copy(enabled = isModelEnabled(modelId)) else it } }
        return saved
    }

    fun moveUp(modelId: String) {
        _entries.update { list ->
            val idx = list.indexOfFirst { it.id == modelId }
            if (idx <= 0) return@update list
            val mutable = list.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx - 1, item)
            mutable
        }
    }

    fun moveDown(modelId: String) {
        _entries.update { list ->
            val idx = list.indexOfFirst { it.id == modelId }
            if (idx < 0 || idx >= list.lastIndex) return@update list
            val mutable = list.toMutableList()
            val item = mutable.removeAt(idx)
            mutable.add(idx + 1, item)
            mutable
        }
    }

    fun resetCooldowns() {
        _entries.update { list ->
            list.map { it.copy(cooldownUntilMillis = 0L, lastError = null) }
        }
    }

    @Synchronized
    fun replaceWithLiveFreeModels(liveIds: List<String>) {
        val cleaned = liveIds
            .map { it.trim() }
            .filter { it == "openrouter/free" || it.endsWith(":free") }
            .distinct()
        if (cleaned.isEmpty()) return
        val prioritized = if ("openrouter/free" in cleaned) {
            listOf("openrouter/free") + cleaned.filterNot { it == "openrouter/free" }
        } else {
            listOf("openrouter/free") + cleaned
        }
        val existingMap = _entries.value.associateBy { it.id }
        _entries.value = prioritized.take(25).map { id ->
            (existingMap[id] ?: FallbackModelEntry(id = id, label = formatModelLabel(id))).copy(enabled = isModelEnabled(id))
        }
    }

    companion object {
        const val COOLDOWN_TRANSIENT_MS = 45_000L
        const val COOLDOWN_PROVIDER_DOWN_MS = 60_000L
        const val COOLDOWN_RATE_LIMIT_MS = 90_000L
        const val COOLDOWN_CREDITS_MS = 300_000L

        fun formatModelLabel(id: String): String {
            if (id == "openrouter/free") return "OpenRouter Free Auto-Router"
            return id.substringAfter("/").removeSuffix(":free")
        }

        // Verified free-tier OpenRouter model slugs (prioritizing clean Persian capability)
        fun defaultFreeModels(): List<FallbackModelEntry> = listOf(
            FallbackModelEntry("google/gemma-4-31b-it:free", "Gemma 4 31B IT (Best Persian, 262K)"),
            FallbackModelEntry("google/gemma-4-26b-a4b-it:free", "Gemma 4 26B A4B (Multimodal, Persian)"),
            FallbackModelEntry("nvidia/nemotron-3-ultra-550b-a55b:free", "Nemotron 3 Ultra 550B (Agentic)"),
            FallbackModelEntry("nvidia/nemotron-3.5-super-vl:free", "Nemotron 3.5 Super VL (1M, Vision)"),
            FallbackModelEntry("nvidia/nemotron-3.5-lightning:free", "Nemotron 3.5 Lightning (1M, Tools)"),
            FallbackModelEntry("cohere/north-mini-code:free", "Cohere North Mini Code (256K)"),
            FallbackModelEntry("openrouter/free", "OpenRouter Free Auto-Router (Fallback)")
        )
    }
}


/** Only published free routes are guaranteed free; other IDs may incur usage fees. */
enum class OpenRouterModelFilter { FREE, POTENTIALLY_PAID, ALL }

object OpenRouterModelCatalog {
    fun isFree(id: String): Boolean = OpenRouterProvider.isFreeTextRoute(id)
    fun filter(ids: List<String>, query: String, filter: OpenRouterModelFilter): List<String> =
        ids.asSequence().filter { it.isNotBlank() }.distinct()
            .filter { it.contains(query.trim(), ignoreCase = true) }
            .filter { id -> when (filter) {
                OpenRouterModelFilter.FREE -> isFree(id)
                OpenRouterModelFilter.POTENTIALLY_PAID -> !isFree(id)
                OpenRouterModelFilter.ALL -> true
            } }.sortedWith(compareBy<String> { it != "openrouter/free" }.thenBy { it }).toList()
}
