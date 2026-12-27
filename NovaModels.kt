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
    val failoverAttempts: Int = 0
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
    val output: String? = null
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
    val selectedLanguage: AppLanguage = AppLanguage.FA,
    val transcript: String = "",
    val statusFa: String = "آماده شنیدن فرمان صوتی",
    val statusEn: String = "Ready to listen",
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

data class NovaSettingsState(
    val isDarkTheme: Boolean = true,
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
    val privacyRedactionEnabled: Boolean = true
)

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
    ABOUT("about", "درباره NOVA", "About", "نسخه و ساختار یکپارچه v0.6.0", "Version & unified build info"),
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
    val events: List<AgentActionEvent> = emptyList()
)
