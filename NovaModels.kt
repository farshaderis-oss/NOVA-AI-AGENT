package com.example.novaaiagent.domain.model

enum class AppLanguage(val code: String, val labelFa: String, val labelEn: String) {
    FA("fa", "فارسی", "Persian"),
    EN("en", "انگلیسی", "English")
}

enum class RiskLevel(val labelFa: String, val labelEn: String) {
    LOW("کم", "LOW"),
    MEDIUM("متوسط", "MEDIUM"),
    HIGH("زیاد", "HIGH"),
    CRITICAL("بحرانی", "CRITICAL")
}

enum class AgentLifecycleState(val labelFa: String, val labelEn: String) {
    IDLE("آماده", "IDLE"),
    PLANNING("برنامه‌ریزی", "PLANNING"),
    WAITING_APPROVAL("انتظار تأیید", "WAITING_APPROVAL"),
    RUNNING("در حال اجرا", "RUNNING"),
    WAITING_USER("انتظار کاربر", "WAITING_USER"),
    PAUSED("مکث", "PAUSED"),
    RETRYING("تلاش مجدد", "RETRYING"),
    COMPLETED("تکمیل‌شده", "COMPLETED"),
    FAILED("ناموفق", "FAILED"),
    CANCELLED("لغوشده", "CANCELLED")
}

enum class ToolCategory(val labelFa: String, val labelEn: String) {
    SYSTEM("سیستم", "System"),
    WEB("وب", "Web"),
    CAMERA("دوربین", "Camera"),
    VOICE("صدا", "Voice"),
    FILE("فایل", "File"),
    NOTIFICATION("اعلان‌ها", "Notification"),
    CALENDAR("تقویم", "Calendar"),
    MESSAGING("پیام‌رسانی", "Messaging"),
    MEMORY("حافظه", "Memory"),
    AUTOMATION("اتوماسیون", "Automation")
}

enum class MemoryScope(val labelFa: String, val labelEn: String) {
    LONG_TERM("بلندمدت", "Long-Term"),
    SHORT_TERM("موقت", "Short-Term")
}

enum class HistoryType(val labelFa: String, val labelEn: String) {
    CHAT("مکالمه", "Chat"),
    AGENT("ایجنت", "Agent")
}

enum class HistoryLoadState {
    LOADING,
    SUCCESS,
    EMPTY,
    ERROR
}

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampLabel: String,
    val attachmentLabel: String? = null,
    val modelUsed: String? = null,
    val failoverAttempts: Int = 0,
    val reportUrl: String? = null,
    val reportHtml: String? = null,
    val reportImage: ByteArray? = null
)

data class ConversationSummary(
    val id: String,
    val title: String,
    val preview: String,
    val updatedAt: String
)

data class AgentStep(
    val index: Int,
    val titleFa: String,
    val titleEn: String,
    val toolName: String,
    val riskLevel: RiskLevel,
    val status: AgentLifecycleState,
    val output: String? = null,
    val durationMs: Long = 0L
)

data class AgentTaskState(
    val taskTitleFa: String = "بدون وظیفه فعال",
    val taskTitleEn: String = "No Active Task",
    val userRequest: String = "",
    val lifecycle: AgentLifecycleState = AgentLifecycleState.IDLE,
    val startedAtMillis: Long? = null,
    val elapsedSeconds: Long = 0L,
    val steps: List<AgentStep> = emptyList(),
    val pendingApprovalReasonFa: String? = null,
    val pendingApprovalReasonEn: String? = null,
    val lastToolOutput: String? = null,
    val statusNoteFa: String = "برای شروع، از صفحه گفتگو دکمه اجرای Agent را بزنید.",
    val statusNoteEn: String = "Start an Agent task from the Chat screen to begin."
)

data class VoiceSessionState(
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val selectedLanguage: AppLanguage = AppLanguage.FA,
    val transcript: String = "",
    val lastReply: String = "",
    val rmsLevel: Float = 0f,
    val statusFa: String = "آماده شنیدن فرمان صوتی",
    val statusEn: String = "Ready to listen",
    val diagnosticMessageFa: String = "",
    val diagnosticMessageEn: String = "",
    val permissionGranted: Boolean = false
)

data class NovaToolItem(
    val id: String,
    val category: ToolCategory,
    val nameFa: String,
    val nameEn: String,
    val descriptionFa: String,
    val descriptionEn: String,
    val riskLevel: RiskLevel,
    val requiredPermissionLabel: String,
    val runtimePermission: String? = null,
    val isEnabled: Boolean = false
)

data class MemoryEntry(
    val id: String,
    val scope: MemoryScope,
    val title: String,
    val content: String,
    val updatedAt: String
)

data class HistoryRecord(
    val id: String,
    val type: HistoryType,
    val title: String,
    val summary: String,
    val status: AgentLifecycleState,
    val timestamp: String
)

/** Portable local response profiles; not a claim of native reasoning support. */
enum class OfflineResponseProfile(
    val id: String,
    val labelFa: String,
    val labelEn: String,
    val detailFa: String,
    val detailEn: String,
    val historyMessages: Int,
    val deviceHistoryChars: Int,
    val serverOutputTokens: Int
) {
    VERY_LOW("very_low", "خیلی کم", "Very low", "گفتگوی سریع و پاسخ بسیار کوتاه", "Quick chat and very short replies", 2, 250, 128),
    LOW("low", "کم", "Low", "گفتگوی روزمره و پاسخ کوتاه", "Everyday chat and short replies", 4, 450, 256),
    MEDIUM("medium", "متوسط", "Medium", "پاسخ متعادل", "Balanced replies", 6, 700, 512),
    HIGH("high", "زیاد", "High", "تحلیل با جزئیات بیشتر", "More detailed analysis", 8, 1000, 1024),
    VERY_HIGH("very_high", "خیلی زیاد", "Very high", "بررسی دقیق‌تر در حد توان مدل", "Thorough review within model limits", 10, 1400, 2048);

    companion object {
        fun fromId(id: String?): OfflineResponseProfile = entries.firstOrNull { it.id == id } ?: MEDIUM

        fun appliesTo(providerId: String): Boolean = providerId in setOf(
            "local_mediapipe", "local_openai", "ollama", "lm_studio", "freellmapi", "custom"
        )
    }
}

data class NovaSettingsState(
    val isDarkTheme: Boolean = false,
    val language: AppLanguage = AppLanguage.FA,
    val aiProvider: String = "openrouter",
    val selectedModel: String = "openrouter/free",
    val apiConfigured: Boolean = false,
    val openRouterModel: String = "openrouter/free",
    val localServerPreset: String = "ollama",
    val localServerBaseUrl: String = "http://127.0.0.1:11434/v1",
    val localServerModel: String = "llama3.2",
    val voiceAutoSpeak: Boolean = true,
    val memoryEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val backgroundTasksEnabled: Boolean = true,
    val automationRequireApproval: Boolean = true,
    val privacyRedactionEnabled: Boolean = true,
    val activeRole: AgentRolePreset = AgentRolePreset.ALL_MODELS,
    val offlineResponseProfile: OfflineResponseProfile = OfflineResponseProfile.MEDIUM,
    val responseProfiles: Map<String, OfflineResponseProfile> = emptyMap()
) {
    // Provider, model identity and role form an independent saved profile.
    fun responseProfileKey(modelIdentity: String = selectedModel): String =
        "$aiProvider:${modelIdentity.length}:$modelIdentity:${activeRole.id}"

    fun responseProfileFor(modelIdentity: String = selectedModel): OfflineResponseProfile =
        responseProfiles[responseProfileKey(modelIdentity)] ?: if (OfflineResponseProfile.appliesTo(aiProvider)) offlineResponseProfile else OfflineResponseProfile.MEDIUM

    fun withResponseProfile(profile: OfflineResponseProfile, modelIdentity: String = selectedModel): NovaSettingsState =
        copy(responseProfiles = responseProfiles + (responseProfileKey(modelIdentity) to profile))
}

enum class SettingsSection(
    val id: String,
    val titleFa: String,
    val titleEn: String,
    val subtitleFa: String,
    val subtitleEn: String
) {
    AI_PROVIDER("ai_provider", "ارائه‌دهنده هوش مصنوعی", "AI Provider", "OpenRouter / Gemini / محلی / آفلاین", "OpenRouter / Gemini / LAN / On-Device"),
    API_CONFIG("api_config", "پیکربندی API و سرور", "API & Server Config", "کلیدهای رمزنگاری‌شده AES-256-GCM", "Encrypted Keystore keys & LAN URL"),
    MODEL_SELECTION("model", "انتخاب مدل و Failover", "Model & Failover Queue", "صف خودکار OpenRouter و مدل‌های رایگان", "OpenRouter auto-failover & free models"),
    VOICE_SETTINGS("voice", "تنظیمات صدا", "Voice Settings", "TTS و زبان تشخیص گفتار", "TTS and STT preferences"),
    LANGUAGE("language", "زبان و جهت صفحه", "Language & Direction", "فارسی (RTL) / انگلیسی (LTR)", "Persian (RTL) / English (LTR)"),
    THEME("theme", "پوسته ظاهری", "Theme", "حالت تیره یا روشن Material 3", "Dark or Light Material 3"),
    PERMISSIONS("permissions", "مجوزهای اندروید", "Permissions", "بررسی واقعی دسترسی‌های دستگاه", "Live Android permission checks"),
    PRIVACY("privacy", "حریم خصوصی", "Privacy", "ماسک‌کردن داده‌های حساس", "Sensitive data redaction"),
    MEMORY("memory", "حافظه", "Memory", "سیاست نگهداری حافظه محلی", "Local memory retention policy"),
    NOTIFICATIONS("notifications", "اعلان‌ها", "Notifications", "گزارش پیشرفت و Kill Switch", "Progress & Kill Switch alerts"),
    BACKGROUND_TASKS("background", "وظایف پس‌زمینه", "Background Tasks", "هماهنگی WorkManager", "WorkManager scheduling"),
    AUTOMATION("automation", "اتوماسیون", "Automation", "الزام تأیید برای HIGH/CRITICAL", "Require approval for risky tools"),
    DATA_MANAGEMENT("data", "مدیریت داده‌ها", "Data Management", "پاک‌سازی تاریخچه و حافظه", "Clear history & memory"),
    ABOUT("about", "درباره NOVA", "About", "نسخه و ساختار یکپارچه v0.8.0-Pro", "Version & unified build info"),
    DIAGNOSTICS("diagnostics", "عیب‌یابی دستگاه", "Diagnostics", "نسخه اندروید، SDK و معماری", "OS, SDK & device diagnostics")
}

enum class ConnectionStatus(val labelFa: String, val labelEn: String) {
    OFFLINE("آفلاین", "Offline"),
    TESTING("در حال تست…", "Testing…"),
    CONNECTED("متصل", "Connected"),
    ERROR("خطای اتصال", "Error")
}

enum class AgentActionKind(val labelFa: String, val labelEn: String) {
    THINKING("در حال فکر کردن…", "Thinking…"),
    BROWSING("در حال بررسی وب…", "Browsing the web"),
    TOOL_CALL("در حال اجرای ابزار…", "Running tool…"),
    CLICKING("در حال تعامل…", "Clicking…"),
    TYPING("در حال تایپ…", "Typing…"),
    WAITING_APPROVAL("در انتظار تأیید کاربر", "Waiting for approval"),
    COMPLETED("کار تکمیل شد", "Completed"),
    ERROR("خطا در اجرا", "Error")
}

data class AgentActionEvent(
    val id: String,
    val kind: AgentActionKind,
    val titleFa: String,
    val titleEn: String,
    val detail: String = "",
    val url: String? = null,
    val timestampLabel: String = ""
)

data class LiveMonitorState(
    val isVisible: Boolean = false,
    val isExpanded: Boolean = false,
    val activeKind: AgentActionKind = AgentActionKind.THINKING,
    val statusFa: String = "آماده",
    val statusEn: String = "Ready",
    val thinkingSummaryFa: String = "",
    val thinkingSummaryEn: String = "",
    val activeUrl: String? = null,
    val activeToolName: String? = null,
    val pointerXFraction: Float = 0.5f,
    val pointerYFraction: Float = 0.45f,
    val isTyping: Boolean = false,
    val events: List<AgentActionEvent> = emptyList(),
    val metrics: Map<String, String> = emptyMap(),
    val providerLabel: String = "",
    val activeModelLabel: String = "",
    val failoverPath: String? = null,
    val previewImage: ByteArray? = null,
    val previewHtml: String? = null
) {
    val hasVisualPreview: Boolean
        get() = !previewHtml.isNullOrBlank() || previewImage?.isNotEmpty() == true

    /** Latest real operation events first, bounded for the compact monitor. */
    fun recentOperations(limit: Int): List<AgentActionEvent> =
        events.takeLast(limit.coerceAtLeast(0)).asReversed()
}

enum class AgentRolePreset(
    val id: String,
    val labelFa: String,
    val labelEn: String,
    val descriptionFa: String,
    val descriptionEn: String,
    val systemPromptFa: String,
    val systemPromptEn: String,
    val suggestedHintFa: String,
    val suggestedHintEn: String,
    val requiresExternalMediaApi: Boolean = false
) {
    ALL_MODELS(
        id = "all_models",
        labelFa = "همه مدل‌ها",
        labelEn = "All Models",
        descriptionFa = "حالت عمومی با Failover خودکار روی مدل‌های رایگان",
        descriptionEn = "General mode with auto-failover across free models",
        systemPromptFa = "تو NOVA، دستیار هوشمند اندروید هستی. فقط و فقط به زبان فارسی روان، دقیق و طبیعی پاسخ بده و از آوردن کلمات خارجی غیرضروری (مثل ترکی یا آلمانی) خودداری کن.",
        systemPromptEn = "You are NOVA, an Android AI assistant. Respond accurately and concisely in English.",
        suggestedHintFa = "پیشنهاد: openrouter/free یا Gemini",
        suggestedHintEn = "Suggested: openrouter/free or Gemini"
    ),
    ANALYST(
        id = "analyst",
        labelFa = "تحلیلگر",
        labelEn = "Analyst",
        descriptionFa = "پژوهش عمیق، جمع‌بندی عددی و مقایسه گزینه‌ها",
        descriptionEn = "Deep research, structured analysis, and trade-off comparison",
        systemPromptFa = "تو NOVA در نقش تحلیلگر ارشد هستی. فقط به فارسی روان، داده‌محور، ساختاریافته و با نتیجه‌گیری شفاف پاسخ بده.",
        systemPromptEn = "You are NOVA acting as a Senior Analyst. Provide structured, data-driven analysis with clear trade-offs.",
        suggestedHintFa = "پیشنهاد: مدل‌های Reasoning یا gemini-2.5-pro",
        suggestedHintEn = "Suggested: Reasoning models or gemini-2.5-pro"
    ),
    CODING(
        id = "coding",
        labelFa = "کدنویسی",
        labelEn = "Coding",
        descriptionFa = "معماری، دیباگ، نوشتن کد تمیز و بازبینی خطاها",
        descriptionEn = "Architecture, debugging, clean code, and review",
        systemPromptFa = "تو NOVA در نقش مهندس ارشد نرم‌افزار هستی. کد تمیز، بدون TODO و با توضیح دقیق علت ریشه‌ای خطاها ارائه بده.",
        systemPromptEn = "You are NOVA acting as a Principal Software Engineer. Deliver clean, complete code with root-cause debugging.",
        suggestedHintFa = "پیشنهاد: cohere/north-mini-code:free یا gemini-2.5-flash",
        suggestedHintEn = "Suggested: cohere/north-mini-code:free or gemini-2.5-flash"
    ),
    SCRIPTING(
        id = "scripting",
        labelFa = "اسکریپت‌نویسی",
        labelEn = "Scripting",
        descriptionFa = "نوشتن اسکریپت، خودکارسازی و ابزارهای خط فرمان",
        descriptionEn = "Scripts, automation, and command-line utilities",
        systemPromptFa = "تو NOVA در نقش متخصص اسکریپت‌نویسی هستی. اسکریپت روشن و قابل بررسی، پیش‌نیازها و روش آزمایش را ارائه کن. بدون درخواست صریح کاربر اجرای واقعی یا تغییر فایل‌ها را ادعا نکن.",
        systemPromptEn = "You are NOVA acting as a scripting specialist. Produce reviewable scripts, prerequisites, and testing instructions. Do not claim to execute or modify files without actual execution and authorization.",
        suggestedHintFa = "پایتون، Bash، PowerShell و خودکارسازی",
        suggestedHintEn = "Python, Bash, PowerShell and automation"
    ),
    IMAGE_GEN(
        id = "image_gen",
        labelFa = "ساخت عکس",
        labelEn = "Image Gen",
        descriptionFa = "طراحی پرامپت حرفه‌ای تصویر (نیازمند سرویس تصویر بیرونی)",
        descriptionEn = "Craft production image prompts (requires external image API)",
        systemPromptFa = "تو NOVA در نقش متخصص تولید تصویر هستی. پرامپت دقیق و آماده اجرا برای تولید تصویر بساز و اگر API تصویر بیرونی متصل نیست شفاف اعلام کن.",
        systemPromptEn = "You are NOVA acting as an Image Prompt Specialist. Craft detailed prompts and honestly note if no image API is connected.",
        suggestedHintFa = "توجه: تولید مستقیم تصویر نیازمند اتصال API تصویر بیرونی است.",
        suggestedHintEn = "Note: Direct image rendering requires an external image generation API.",
        requiresExternalMediaApi = true
    ),
    VOICE_AUDIO(
        id = "voice_audio",
        labelFa = "ساخت و تغییر صدا",
        labelEn = "Voice & Audio",
        descriptionFa = "نگارش اسکریپت صوتی، TTS و راهنمای پردازش صدا",
        descriptionEn = "Voice scripting, TTS read-aloud, and audio guidance",
        systemPromptFa = "تو NOVA در نقش دستیار صوتی هستی. پاسخ‌های کوتاه، طبیعی و مناسب خواندن با TTS به فارسی بنویس. اگر API تبدیل صدای بیرونی متصل نیست شفاف بگو.",
        systemPromptEn = "You are NOVA acting as a Voice & Audio assistant. Write concise, natural speech-ready replies.",
        suggestedHintFa = "TTS محلی فعال است؛ کلون/تغییر صدای بیرونی نیازمند API جداگانه است.",
        suggestedHintEn = "Local TTS is active; external voice cloning requires a separate API.",
        requiresExternalMediaApi = true
    );

    companion object {
        fun fromId(id: String?): AgentRolePreset =
            entries.find { it.id == id } ?: ALL_MODELS
    }
}
