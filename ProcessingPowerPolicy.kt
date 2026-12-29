package com.example.novaaiagent.core.ai

enum class ProcessingPowerMode {
    LOW,
    MEDIUM,
    HIGH,
    AUTO
}

/**
 * Pure per-(provider, model) processing power preferences decoupled from UI
 * composer and chat layout.
 */
class ProcessingPowerPolicy(initial: Map<String, ProcessingPowerMode> = emptyMap()) {
    private val modes = initial.toMutableMap()

    @Synchronized
    fun setMode(providerId: String, modelId: String, mode: ProcessingPowerMode) {
        modes[keyOf(providerId, modelId)] = mode
    }

    @Synchronized
    fun getMode(providerId: String, modelId: String): ProcessingPowerMode {
        return modes[keyOf(providerId, modelId)] ?: ProcessingPowerMode.AUTO
    }

    @Synchronized
    fun maxTokensFor(providerId: String, modelId: String, autoFallbackTokens: Int): Int {
        return when (getMode(providerId, modelId)) {
            ProcessingPowerMode.LOW -> 256
            ProcessingPowerMode.MEDIUM -> 512
            ProcessingPowerMode.HIGH -> 1_024
            ProcessingPowerMode.AUTO -> autoFallbackTokens.coerceIn(128, 2_048)
        }
    }

    @Synchronized
    fun snapshot(): Map<String, ProcessingPowerMode> = modes.toMap()

    companion object {
        fun keyOf(providerId: String, modelId: String): String =
            "${providerId.trim().lowercase()}::${modelId.trim().lowercase()}"
    }
}
