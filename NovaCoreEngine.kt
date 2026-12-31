package com.example.novaaiagent.core.ai

import kotlinx.coroutines.CancellationException
import com.example.novaaiagent.platform.tools.DiagnosticCheckResult
import com.example.novaaiagent.platform.tools.SafeDiagnosticsContract

/**
 * Pure-Kotlin offline command router for NOVA Core (`nova-core-basic`).
 *
 * Performs zero network calls and has no Android Context dependency so it can be
 * unit-tested directly on the JVM. When no compatible MediaPipe model is loaded
 * in RAM or a supported local command is requested, [LocalInferenceProvider] delegates here.
 */
class NovaCoreEngine(
    private val batteryStatus: suspend (Boolean) -> String,
    private val deviceStatus: suspend (Boolean) -> String,
    private val networkStatus: suspend (Boolean) -> String,
    private val memoryLookup: (suspend (query: String, isFa: Boolean) -> String)? = null
) {

    enum class OfflineIntent {
        TODAY,
        BATTERY,
        DEVICE,
        NETWORK,
        MEMORY,
        HELP,
        GREETING,
        WELLBEING,
        THANKS,
        IDENTITY,
        UNKNOWN
    }

    data class ClassifiedCommand(
        val intent: OfflineIntent,
        val extractedQuery: String = ""
    )

    suspend fun handle(rawCommand: String, isFa: Boolean): String? {
        val classified = classify(rawCommand)
        return try {
            when (classified.intent) {
                OfflineIntent.TODAY -> if (isFa) {
                    val locale = android.icu.util.ULocale("fa_IR@calendar=persian")
                    val date = android.icu.text.SimpleDateFormat("EEEE d MMMM yyyy", locale).format(java.util.Date())
                    "امروز $date است."
                } else "Today is ${java.time.LocalDate.now()}."
                OfflineIntent.BATTERY -> if (SafeDiagnosticsContract.authorize("battery") is DiagnosticCheckResult.Permitted) batteryStatus(isFa) else null
                OfflineIntent.DEVICE -> if (SafeDiagnosticsContract.authorize("ram") is DiagnosticCheckResult.Permitted) deviceStatus(isFa) else null
                OfflineIntent.NETWORK -> if (SafeDiagnosticsContract.authorize("network") is DiagnosticCheckResult.Permitted) networkStatus(isFa) else null
                OfflineIntent.MEMORY -> memoryLookup?.invoke(classified.extractedQuery, isFa)
                OfflineIntent.HELP -> buildOfflineHelp(isFa, hasMemory = memoryLookup != null)
                OfflineIntent.GREETING -> if (isFa) "سلام! من نوا هستم. چطور می‌توانم کمکت کنم؟" else "Hello! I’m NOVA. How can I help?"
                OfflineIntent.WELLBEING -> if (isFa) "ممنون، آماده‌ام کمکت کنم! تو خوبی؟" else "Thanks for asking! I’m ready to help. How are you?"
                OfflineIntent.THANKS -> if (isFa) "خواهش می‌کنم! هر وقت کمک خواستی، من اینجا هستم." else "You’re welcome! I’m here if you need help."
                OfflineIntent.IDENTITY -> if (isFa) "من نوا هستم، دستیار آفلاین شما. در حالت پایه می‌توانم دستورات سادهٔ دستگاه، باتری و شبکه را انجام دهم." else "I’m NOVA, your offline assistant. In basic mode I can handle simple device, battery and network diagnostics."
                OfflineIntent.UNKNOWN -> null
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (isFa) {
                "اجرای دستور محلی با خطا مواجه شد."
            } else {
                "Local command execution failed."
            }
        }
    }

    companion object {
        fun canLearn(answer: String) = answer.isNotBlank() && !LocalInferenceProvider.hasSetupNotice(answer) &&
            !answer.startsWith("نتوانستم") && !answer.startsWith("ممنون از بازخورد") && !answer.startsWith("باشه، در این گفتگو")

        // Reuse only formatting, never the earlier answer or a device reading.
        fun confirmedStyle(history: List<AiMessage>): Pair<String, String>? {
            for (i in history.lastIndex downTo 2) {
                val ack = history[i]
                val feedback = history[i - 1]
                val reply = history[i - 2]
                if (ack.isUser || !feedback.isUser || reply.isUser || !canLearn(reply.text)) continue
                if (ack.text != "باشه، در این گفتگو سبک همین پاسخ را در نظر می‌گیرم." ||
                    feedback.text.trimEnd('!', '.', '؟') !in setOf("درست بود", "همین خوبه", "همینطوری جواب بده")) continue
                return when {
                    reply.text.contains("```") -> " کد را در بلوک کد بنویس." to " Format code in fenced blocks."
                    reply.text.lines().size >= 3 -> " پاسخ را مرحله‌بندی کن." to " Use steps."
                    else -> " جواب مستقیم را اول بگو." to " Lead with the answer."
                }
            }
            return null
        }

        private fun normalizedLocalQuery(text: String) = normalizeNetworkCommand(text.lowercase())
            .replace("آدرس", "ادرس").replace("نووا", "nova").replace("نوا", "nova")
            .removePrefix("لطفا ").trim()

        fun isModelFolderQuery(text: String): Boolean {
            val command = normalizedLocalQuery(text)
            return command in setOf("ادرس پوشه nova را بده", "ادرس پوشه nova رو بده",
                "ادرس پوشه nova", "مسیر پوشه nova", "مسیر پوشه nova را بده",
                "پوشه nova کجاست", "ادرس پوشه مدل ها را بده", "مسیر مدل ها",
                "nova folder path", "show nova folder path", "where is the nova folder")
        }

        fun isTranslatePrevious(text: String): Boolean =
            normalizedLocalQuery(text) in setOf("کل پیام ترجمه شود", "کل پیام را ترجمه کن",
                "پیام قبلی را ترجمه کن", "پاسخ قبلی را ترجمه کن", "translate the previous reply")

        fun isStop(text: String) = normalizeNetworkCommand(text.lowercase()) in
            setOf("استاپ", "توقف", "بس کن", "متوقف شو", "متوقف کن", "stop")
        private val today = setOf("تاریخ امروز را بگو", "تاریخ امروز رو بگو", "تاریخ امروز", "امروز چندمه", "امروز چندم است",
            "امروز چندمه بگو", "تاریخ امروز چیه", "امروز چه روزیه", "what is today's date", "today's date")
        private val batteryCommands = setOf("باتری", "وضعیت باتری", "battery", "battery status")
        private val deviceCommands = setOf("دستگاه", "وضعیت دستگاه", "device info", "ram", "رم")
        private val networkCommands = setOf(
            "دسترسی تو به وای فای برقرار هست یا نه", "به وای فای وصلی", "وای فای وصله", "وای فای", "اینترنت وصله",
            "شبکه", "وضعیت شبکه", "network", "network status",
            "وضعیت وای فای", "وضعیت وایفای", "بررسی شبکه", "شبکه را بررسی کن",
            "وای فای را بررسی کن", "وایفای را بررسی کن",
            "اینترنت را بررسی کن", "علت کندی اینترنت را پیدا کن",
            "علت سرعت کم اینترنت را پیدا کن", "برو به وای فای و علت سرعت کم اینترنت را پیدا کن",
            "برو به وایفای و علت سرعت کم اینترنت را پیدا کن",
            "چرا اینترنت کند است", "چرا اینترنت کنده", "why is my internet slow", "check wifi", "check wi-fi"
        )
        private val helpCommands = setOf("کمک", "راهنما", "قابلیت", "قابلیت‌ها", "help", "capabilities")
        private val greetings = setOf("سلام", "درود", "سلام نوا", "سلام عزیزم", "سلام علیکم", "سلام علیکم خوبی", "سلام خوبی", "سلام حال شما چطوره", "hello", "hi", "hey", "hello nova", "hi nova")
        private val wellbeing = setOf("خوبی", "حالت چطوره", "حالت خوبه", "چطوری", "حال شما چطوره", "how are you", "how are you doing")
        private val thanks = setOf("ممنون", "مرسی", "متشکرم", "تشکر", "سپاس", "thanks", "thank you")
        private val identity = setOf("تو کی هستی", "کی هستی", "اسمت چیه", "اسم تو چیه", "who are you", "what is your name")
        private val memoryPrefixes = listOf("حافظه:", "حافظه ", "یادت هست ", "جستجو در حافظه ", "memory:", "memory ")

        fun classify(rawCommand: String): ClassifiedCommand {
            val normalized = rawCommand.trim().lowercase()
            if (normalized.isEmpty()) return ClassifiedCommand(OfflineIntent.UNKNOWN)
            // Only exact social phrases are matched. Do not treat a greeting that
            // also contains an action request as a diagnostic or execute any tool.
            val socialPhrase = normalized.trimEnd('!', '?', '؟', '.', '،', '…', ' ').trim()

            return when {
                normalizeNetworkCommand(normalized).removePrefix("لطفا ") in today -> ClassifiedCommand(OfflineIntent.TODAY)
                socialPhrase in greetings -> ClassifiedCommand(OfflineIntent.GREETING)
                socialPhrase in wellbeing -> ClassifiedCommand(OfflineIntent.WELLBEING)
                socialPhrase in thanks -> ClassifiedCommand(OfflineIntent.THANKS)
                socialPhrase in identity -> ClassifiedCommand(OfflineIntent.IDENTITY)
                normalized in batteryCommands -> ClassifiedCommand(OfflineIntent.BATTERY)
                normalized in deviceCommands -> ClassifiedCommand(OfflineIntent.DEVICE)
                normalizeNetworkCommand(normalized) in networkCommands -> ClassifiedCommand(OfflineIntent.NETWORK)
                normalized in helpCommands -> ClassifiedCommand(OfflineIntent.HELP)
                normalized == "حافظه" || normalized == "memory" -> ClassifiedCommand(OfflineIntent.MEMORY, "")
                else -> {
                    val matchedPrefix = memoryPrefixes.firstOrNull { normalized.startsWith(it) }
                    if (matchedPrefix != null) {
                        val query = rawCommand.trim().drop(matchedPrefix.length).trim()
                        ClassifiedCommand(OfflineIntent.MEMORY, query)
                    } else {
                        ClassifiedCommand(OfflineIntent.UNKNOWN)
                    }
                }
            }
        }

        private fun normalizeNetworkCommand(command: String): String =
            command.replace('ي', 'ی').replace('ك', 'ک').replace('\u200c', ' ')
                .trimEnd('!', '?', '؟', '.', '،', '…', ' ').trim()
                .replace(Regex("\\s+"), " ").replace("وایفای", "وای فای")

        private fun buildOfflineHelp(isFa: Boolean, hasMemory: Boolean): String {
            return if (isFa) {
                val memoryLine = if (hasMemory) "، جستجوی حافظه محلی («حافظه <عبارت>»)" else ""
                "نوا کور آفلاین فعال است (بدون ارسال هیچ درخواست خارجی). دستورات آماده: «باتری»، «دستگاه»، «شبکه»$memoryLine. برای چت آزاد، یک مدل سازگار را در بخش مدل‌های آفلاین بارگذاری کنید."
            } else {
                val memoryLine = if (hasMemory) ", local memory search ('memory <query>')" else ""
                "NOVA Core offline mode is active (no external requests sent). Ready commands: 'battery', 'device info', 'network status'$memoryLine. Load a compatible model in Local Models for general chat."
            }
        }
    }
}
