package com.example.novaaiagent.core.ai

import kotlinx.coroutines.CancellationException
import com.example.novaaiagent.platform.tools.DiagnosticCheckResult
import com.example.novaaiagent.platform.tools.SafeDiagnosticsContract

/**
 * Pure-Kotlin offline command router for NOVA Core (`nova-core-basic`).
 *
 * Performs zero network calls and has no Android Context dependency so it can be
 * unit-tested directly on the JVM. When no compatible MediaPipe model is loaded
 * in RAM, [LocalInferenceProvider] delegates here for deterministic local actions.
 */
class NovaCoreEngine(
    private val batteryStatus: suspend (Boolean) -> String,
    private val deviceStatus: suspend (Boolean) -> String,
    private val networkStatus: suspend (Boolean) -> String,
    private val memoryLookup: (suspend (query: String, isFa: Boolean) -> String)? = null
) {

    enum class OfflineIntent {
        BATTERY,
        DEVICE,
        NETWORK,
        MEMORY,
        HELP,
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
                OfflineIntent.BATTERY -> if (SafeDiagnosticsContract.authorize("battery") is DiagnosticCheckResult.Permitted) batteryStatus(isFa) else null
                OfflineIntent.DEVICE -> if (SafeDiagnosticsContract.authorize("ram") is DiagnosticCheckResult.Permitted) deviceStatus(isFa) else null
                OfflineIntent.NETWORK -> if (SafeDiagnosticsContract.authorize("network") is DiagnosticCheckResult.Permitted) networkStatus(isFa) else null
                OfflineIntent.MEMORY -> memoryLookup?.invoke(classified.extractedQuery, isFa)
                OfflineIntent.HELP -> buildOfflineHelp(isFa, hasMemory = memoryLookup != null)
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
        private val batteryCommands = setOf("باتری", "وضعیت باتری", "battery", "battery status")
        private val deviceCommands = setOf("دستگاه", "وضعیت دستگاه", "device info", "ram", "رم")
        private val networkCommands = setOf("شبکه", "وضعیت شبکه", "network", "network status")
        private val helpCommands = setOf("کمک", "راهنما", "قابلیت", "قابلیت‌ها", "help", "capabilities")
        private val memoryPrefixes = listOf("حافظه:", "حافظه ", "یادت هست ", "جستجو در حافظه ", "memory:", "memory ")

        fun classify(rawCommand: String): ClassifiedCommand {
            val normalized = rawCommand.trim().lowercase()
            if (normalized.isEmpty()) return ClassifiedCommand(OfflineIntent.UNKNOWN)

            return when {
                normalized in batteryCommands -> ClassifiedCommand(OfflineIntent.BATTERY)
                normalized in deviceCommands -> ClassifiedCommand(OfflineIntent.DEVICE)
                normalized in networkCommands -> ClassifiedCommand(OfflineIntent.NETWORK)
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
