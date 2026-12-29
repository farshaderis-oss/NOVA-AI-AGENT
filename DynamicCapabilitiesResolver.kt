package com.example.novaaiagent.core.ai

enum class CapabilityState {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN
}

data class EffectiveCapabilities(
    val text: CapabilityState,
    val dictation: CapabilityState,
    val liveVoice: CapabilityState,
    val visionInput: CapabilityState,
    val localOfflineOnly: Boolean
)

/**
 * Resolves effective runtime capabilities without assuming unverified model
 * features. Keeps unknown capabilities honestly marked as [CapabilityState.UNKNOWN]
 * and enforces offline/LAN voice privacy.
 */
object DynamicCapabilitiesResolver {
    private val localOnlyProviders = setOf("local_mediapipe", "ollama", "lm_studio", "freellmapi", "custom", "local_openai")
    private val knownVisionProviders = setOf("gemini", "anthropic", "openai_api", "openrouter")

    fun resolve(
        providerId: String,
        modelId: String,
        configured: Boolean,
        hasVerifiedInternet: Boolean,
        hasSpeechRecognizer: Boolean,
        hasTts: Boolean
    ): EffectiveCapabilities {
        val isLocal = providerId in localOnlyProviders
        val canRunText = configured && (providerId == "local_mediapipe" || isLocal || hasVerifiedInternet)
        val textState = if (canRunText) CapabilityState.SUPPORTED else CapabilityState.UNSUPPORTED

        // Remote speech recognition is disallowed in local/offline sessions for privacy.
        val dictationState = if (!isLocal && canRunText && hasVerifiedInternet && hasSpeechRecognizer) {
            CapabilityState.SUPPORTED
        } else {
            CapabilityState.UNSUPPORTED
        }
        val liveVoiceState = if (dictationState == CapabilityState.SUPPORTED && hasTts) {
            CapabilityState.SUPPORTED
        } else {
            CapabilityState.UNSUPPORTED
        }

        val visionState = when {
            providerId == "local_mediapipe" -> CapabilityState.UNSUPPORTED
            modelId.isBlank() -> CapabilityState.UNKNOWN
            providerId in knownVisionProviders && (modelId.contains("gemini") || modelId.contains("claude") || modelId.contains("gpt-4o")) -> CapabilityState.SUPPORTED
            else -> CapabilityState.UNKNOWN
        }

        return EffectiveCapabilities(
            text = textState,
            dictation = dictationState,
            liveVoice = liveVoiceState,
            visionInput = visionState,
            localOfflineOnly = isLocal
        )
    }
}
