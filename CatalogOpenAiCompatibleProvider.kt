package com.example.novaaiagent.core.ai

/**
 * Runtime adapter for providers whose public API follows the OpenAI Chat Completions
 * contract. Provider-specific authentication and model identifiers are supplied by
 * the catalog; native APIs (Gemini, Anthropic and OpenRouter) use dedicated adapters.
 */
class CatalogOpenAiCompatibleProvider(
    override val id: String,
    override val displayName: String,
    override val supportedModels: List<String>,
    private val baseUrlProvider: () -> String
) : AiProvider {
    private val delegate by lazy {
        OpenAiCompatibleProvider(baseUrlProvider = baseUrlProvider)
    }

    override suspend fun fetchModels(apiKey: String): AiResult<List<String>> =
        delegate.fetchModels(apiKey)

    override suspend fun sendMessage(
        apiKey: String,
        request: AiRequest
    ): AiResult<AiResponse> = delegate.sendMessage(apiKey, request)

    override suspend fun testConnection(
        apiKey: String,
        model: String
    ): AiResult<AiUsage> = delegate.testConnection(apiKey, model)
}
