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
    private val cooldowns = java.util.concurrent.ConcurrentHashMap<String, Long>()
    fun isCoolingDown(id: String, now: Long = System.currentTimeMillis()): Boolean =
        maxOf(cooldowns[id] ?: 0L, _entries.value.firstOrNull { it.id == id }?.cooldownUntilMillis ?: 0L) > now
    fun cooldownRemaining(id: String, now: Long = System.currentTimeMillis()): Long =
        (maxOf(cooldowns[id] ?: 0L, _entries.value.firstOrNull { it.id == id }?.cooldownUntilMillis ?: 0L) - now).coerceAtLeast(0)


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
        nowMillis: Long = System.currentTimeMillis(),
        retryAfterMillis: Long? = null
    ) {
        val cooldownMs = when (httpCode) {
            402 -> COOLDOWN_CREDITS_MS
            429 -> COOLDOWN_RATE_LIMIT_MS
            502, 503, 504 -> COOLDOWN_PROVIDER_DOWN_MS
            else -> COOLDOWN_TRANSIENT_MS
        }
        val until = nowMillis + maxOf(cooldownMs, retryAfterMillis ?: 0L).coerceAtMost(86_400_000L)
        cooldowns[modelId] = until
        _entries.update { list ->
            list.map {
                if (it.id == modelId) {
                    it.copy(
                        cooldownUntilMillis = until,
                        lastError = reason.take(120)
                    )
                } else it
            }
        }
    }

    fun markSuccess(modelId: String) {
        cooldowns.remove(modelId)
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
        // Manual reset clears UI failures, not enforced server cooldowns for this process.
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


enum class OpenRouterFailureScope { MODEL, KEY, PLATFORM, REQUEST }
enum class AdaptiveTier { LIGHT, BALANCED, ADVANCED, UNKNOWN }

/** Catalog metadata proves compatibility, not intelligence. Tier is an approximate routing hint. */
data class AdaptiveModelProfile(
    val id: String,
    val contextLength: Int,
    val inputModalities: Set<String>,
    val supportedParameters: Set<String>,
    val tier: AdaptiveTier
) {
    fun supports(request: AiRequest, requiredContext: Int): Boolean =
        contextLength >= requiredContext && "text" in inputModalities &&
            (request.imageBase64.isNullOrBlank() || "image" in inputModalities)
}

object AdaptiveFailoverPolicy {
    const val MAX_ATTEMPTS = 5
    fun tier(id: String, parameters: Set<String>): AdaptiveTier {
        val n = id.lowercase()
        val size = Regex("""(?:^|[-/])(\d+(?:\.\d+)?)b(?:[-:/]|$)""").find(n)?.groupValues?.get(1)?.toDoubleOrNull()
        return when {
            "reasoning" in parameters || "reasoning_effort" in parameters || n.contains("reasoning") || n.contains("think") || (size ?: 0.0) >= 70 -> AdaptiveTier.ADVANCED
            size != null && size <= 8 || n.contains("mini") || n.contains("flash") || n.contains("nano") -> AdaptiveTier.LIGHT
            size != null -> AdaptiveTier.BALANCED
            else -> AdaptiveTier.UNKNOWN
        }
    }

    fun requiredContext(request: AiRequest): Int {
        // Conservative text budget estimate, never silently trim the user's prompt.
        val bytes = request.systemInstruction.toByteArray(Charsets.UTF_8).size.toLong() +
            request.userPrompt.toByteArray(Charsets.UTF_8).size + request.history.takeLast(12).sumOf { it.text.toByteArray(Charsets.UTF_8).size.toLong() }
        return (bytes + 1024L + if (request.imageBase64.isNullOrBlank()) 0L else 2048L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun candidates(request: AiRequest, configured: List<String>, profiles: Map<String, AdaptiveModelProfile>,
                   permitted: (String) -> Boolean, reliability: (String) -> Int = { 0 }): List<String> {
        val requested = request.model.trim()
        val needed = requiredContext(request)
        val preferredProfile = profiles[requested]
        val preferredTier = preferredProfile?.tier ?: tier(requested, emptySet())
        val image = !request.imageBase64.isNullOrBlank()
        val all = (configured + profiles.keys).distinct()
        val ranked = all.filter { model ->
            model != requested && OpenRouterProvider.isFreeTextRoute(model) && permitted(model) &&
                when {
                    model == "openrouter/free" -> !image // opaque router is not a verified equivalent
                    profiles[model] != null -> profiles.getValue(model).supports(request, needed)
                    else -> profiles.isEmpty() && !image && needed <= 4096 // unverified text-only legacy route; rank last
                }
        }.sortedWith(compareBy<String> {
            val profile = profiles[it]
            when {
                it == "openrouter/free" -> 5
                profile == null -> 4
                preferredTier == AdaptiveTier.UNKNOWN || profile.tier == AdaptiveTier.UNKNOWN -> 3
                else -> kotlin.math.abs(profile.tier.ordinal - preferredTier.ordinal)
            }
        }.thenByDescending { reliability(it) }.thenBy { if (it in configured) configured.indexOf(it) else Int.MAX_VALUE }.thenBy { it })
        val primary = requested.takeIf { it.isNotBlank() && permitted(it) &&
            (preferredProfile?.supports(request, needed) != false) }
        return (listOfNotNull(primary) + ranked).distinct().take(MAX_ATTEMPTS)
    }

    fun failureScope(code: Int, source: String?, providerCode: String?, shouldRetry: Boolean?): OpenRouterFailureScope = when {
        shouldRetry == false -> OpenRouterFailureScope.REQUEST
        code == 401 -> OpenRouterFailureScope.KEY
        code == 402 && source == "openrouter_key_limit" -> OpenRouterFailureScope.KEY
        code == 402 || code == 403 -> OpenRouterFailureScope.PLATFORM
        code == 429 && source.isNullOrBlank() && !providerCode.isNullOrBlank() -> OpenRouterFailureScope.MODEL
        code == 429 -> OpenRouterFailureScope.PLATFORM
        code in listOf(404, 502, 503, 504) -> OpenRouterFailureScope.MODEL
        else -> OpenRouterFailureScope.REQUEST
    }

    fun mergeContinuation(first: String, second: String): String {
        val a = first.trimEnd()
        val b = second.trimStart()
        if (b.startsWith(a)) return b
        val max = minOf(a.length, b.length, 512)
        val overlap = (max downTo 12).firstOrNull { a.endsWith(b.take(it)) } ?: 0
        return if (overlap > 0) a + b.drop(overlap) else a + "\n" + b
    }
}
