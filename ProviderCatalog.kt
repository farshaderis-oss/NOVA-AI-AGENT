package com.example.novaaiagent.core.ai

enum class ProviderAuthKind {
    API_KEY,
    LOCAL_OPTIONAL_KEY,
    ON_DEVICE,
    MANUAL_KEY_ONLY
}

data class ProviderCatalogEntry(
    val id: String,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val authKind: ProviderAuthKind = ProviderAuthKind.API_KEY,
    val noteFa: String = "سازگار با فرمت OpenAI API",
    val noteEn: String = "OpenAI-compatible endpoint"
)

object ProviderCatalog {
    val entries: List<ProviderCatalogEntry> = listOf(
        ProviderCatalogEntry("302ai", "302.AI", "https://api.302.ai/v1", "gpt-4o-mini"),
        ProviderCatalogEntry("anthropic", "Anthropic", "https://api.anthropic.com/v1", "claude-3-5-sonnet-20241022", ProviderAuthKind.API_KEY, "کلید API دستی Anthropic", "Anthropic manual API key"),
        ProviderCatalogEntry("baseten", "Baseten", "https://inference.baseten.co/v1", "meta-llama/Llama-3.3-70B-Instruct"),
        ProviderCatalogEntry("cerebras", "Cerebras", "https://api.cerebras.ai/v1", "llama3.1-8b"),
        ProviderCatalogEntry("deepinfra", "DeepInfra", "https://api.deepinfra.com/v1/openai", "meta-llama/Llama-3.3-70B-Instruct"),
        ProviderCatalogEntry("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
        ProviderCatalogEntry("fireworks", "Fireworks AI", "https://api.fireworks.ai/inference/v1", "accounts/fireworks/models/llama-v3p1-8b-instruct"),
        ProviderCatalogEntry("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash", ProviderAuthKind.API_KEY, "API رسمی گوگل جمینای", "Official Google Gemini API"),
        ProviderCatalogEntry("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
        ProviderCatalogEntry("huggingface", "Hugging Face", "https://router.huggingface.co/v1", "Qwen/Qwen2.5-7B-Instruct"),
        ProviderCatalogEntry("kilo_gateway", "Kilo Gateway", "https://api.kilo.ai/api/gateway/v1", "openrouter/auto"),
        ProviderCatalogEntry("lm_studio", "LM Studio", "http://127.0.0.1:1234/v1", "local-model", ProviderAuthKind.LOCAL_OPTIONAL_KEY, "سرور محلی LM Studio روی پورت 1234", "Local LM Studio server on port 1234"),
        ProviderCatalogEntry("mistral", "Mistral", "https://api.mistral.ai/v1", "mistral-small-latest"),
        ProviderCatalogEntry("moonshot", "Moonshot AI", "https://api.moonshot.ai/v1", "kimi-k2-0711-preview"),
        ProviderCatalogEntry("nebius", "Nebius Token Factory", "https://api.studio.nebius.com/v1", "meta-llama/Llama-3.3-70B-Instruct"),
        ProviderCatalogEntry("novita", "Novita AI", "https://api.novita.ai/v3/openai", "meta-llama/llama-3.3-70b-instruct"),
        ProviderCatalogEntry("nvidia_nim", "NVIDIA NIM", "https://integrate.api.nvidia.com/v1", "meta/llama-3.3-70b-instruct", ProviderAuthKind.MANUAL_KEY_ONLY, "نیازمند کلید nvapi دستی", "Requires manual nvapi key"),
        ProviderCatalogEntry("ollama", "Ollama", "http://127.0.0.1:11434/v1", "llama3.2", ProviderAuthKind.LOCAL_OPTIONAL_KEY, "سرور محلی Ollama روی پورت 11434", "Local Ollama server on port 11434"),
        ProviderCatalogEntry("ollama_cloud", "Ollama Cloud", "https://ollama.com/v1", "gpt-oss:120b"),
        ProviderCatalogEntry("local_mediapipe", "NOVA Core / On-device", "local://mediapipe", "gemma3-1b-it-mediapipe", ProviderAuthKind.ON_DEVICE, "اجرای آفلاین روی دستگاه (بدون اینترنت)", "Offline on-device inference (no internet)"),
        ProviderCatalogEntry("openai_api", "OpenAI API", "https://api.openai.com/v1", "gpt-4o-mini"),
        ProviderCatalogEntry("opencode_zen", "OpenCode Zen", "https://opencode.ai/zen/v1", "gpt-5-nano"),
        ProviderCatalogEntry("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "openrouter/free", ProviderAuthKind.API_KEY, "دارای صف Failover خودکار و مدل‌های رایگان", "Auto-failover queue & free models"),
        ProviderCatalogEntry("poe", "Poe", "https://api.poe.com/v1", "Assistant"),
        ProviderCatalogEntry("requesty", "Requesty", "https://router.requesty.ai/v1", "openai/gpt-4o-mini"),
        ProviderCatalogEntry("siliconflow", "SiliconFlow", "https://api.siliconflow.com/v1", "Qwen/Qwen2.5-7B-Instruct"),
        ProviderCatalogEntry("together", "Together AI", "https://api.together.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct-Turbo"),
        ProviderCatalogEntry("venice", "Venice AI", "https://api.venice.ai/api/v1", "llama-3.3-70b"),
        ProviderCatalogEntry("vercel_ai_gateway", "Vercel AI Gateway", "https://ai-gateway.vercel.sh/v1", "openai/gpt-4o-mini"),
        ProviderCatalogEntry("xai", "xAI", "https://api.x.ai/v1", "grok-3-mini"),
        ProviderCatalogEntry("z_ai", "Z.AI", "https://api.z.ai/api/paas/v4", "glm-4.5-flash"),
        ProviderCatalogEntry("zhipu_ai", "Zhipu AI", "https://open.bigmodel.cn/api/paas/v4", "glm-4-flash"),
        ProviderCatalogEntry("freellmapi", "FreeLLMAPI (LAN)", "http://127.0.0.1:31415/v1", "default", ProviderAuthKind.LOCAL_OPTIONAL_KEY, "سرور محلی FreeLLMAPI", "Local FreeLLMAPI server")
    )

    fun findById(id: String): ProviderCatalogEntry? {
        if (id == "local_openai") return entries.find { it.id == "ollama" }
        return entries.find { it.id == id }
    }
}
