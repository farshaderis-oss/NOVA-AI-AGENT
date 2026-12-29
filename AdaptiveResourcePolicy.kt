package com.example.novaaiagent.platform.localai

enum class ResourceProfile {
    LITE,
    BALANCED,
    PERFORMANCE
}

enum class ResourcePressure {
    NORMAL,
    ELEVATED,
    CRITICAL
}

data class ResourceBudget(
    val profile: ResourceProfile,
    val pressure: ResourcePressure,
    val maxContextChars: Int,
    val maxOutputTokens: Int,
    val allowHeavyOfflineModel: Boolean,
    val shouldUnloadIdleModel: Boolean,
    val maxConcurrentOps: Int
)

/**
 * Pure-Kotlin evaluator turning a [ResourceSnapshot] into bounded execution
 * limits to reduce OOM and thermal throttling risk without Android dependencies.
 */
object AdaptiveResourcePolicy {
    private val criticalThermals = setOf("Severe", "Critical")
    private val elevatedThermals = setOf("Moderate", "Elevated")

    fun evaluate(snapshot: ResourceSnapshot): ResourceBudget {
        val ramRatio = snapshot.availableRamMb.toDouble() / snapshot.totalRamMb.coerceAtLeast(1L).toDouble()
        val thermalCritical = snapshot.thermalStatusLabel in criticalThermals
        val thermalElevated = snapshot.thermalStatusLabel in elevatedThermals
        val lowBattery = !snapshot.isCharging && snapshot.batteryPercent < 15
        val moderateBattery = !snapshot.isCharging && snapshot.batteryPercent in 15..29

        val pressure = when {
            thermalCritical || snapshot.availableRamMb < 900L || ramRatio < 0.12 || lowBattery -> ResourcePressure.CRITICAL
            thermalElevated || snapshot.availableRamMb < 1800L || ramRatio < 0.25 || moderateBattery -> ResourcePressure.ELEVATED
            else -> ResourcePressure.NORMAL
        }

        val profile = when (pressure) {
            ResourcePressure.CRITICAL -> ResourceProfile.LITE
            ResourcePressure.ELEVATED -> ResourceProfile.BALANCED
            ResourcePressure.NORMAL -> ResourceProfile.PERFORMANCE
        }

        return when (profile) {
            ResourceProfile.LITE -> ResourceBudget(
                profile = profile,
                pressure = pressure,
                maxContextChars = 2_000,
                maxOutputTokens = 256,
                allowHeavyOfflineModel = false,
                shouldUnloadIdleModel = true,
                maxConcurrentOps = 1
            )
            ResourceProfile.BALANCED -> ResourceBudget(
                profile = profile,
                pressure = pressure,
                maxContextChars = 6_000,
                maxOutputTokens = 512,
                allowHeavyOfflineModel = snapshot.canLoadHeavyOfflineModel && !thermalElevated,
                shouldUnloadIdleModel = thermalElevated,
                maxConcurrentOps = 2
            )
            ResourceProfile.PERFORMANCE -> ResourceBudget(
                profile = profile,
                pressure = pressure,
                maxContextChars = 16_000,
                maxOutputTokens = 1_024,
                allowHeavyOfflineModel = snapshot.canLoadHeavyOfflineModel,
                shouldUnloadIdleModel = false,
                maxConcurrentOps = 3
            )
        }
    }

    fun boundContext(text: String, budget: ResourceBudget): String {
        val limit = budget.maxContextChars.coerceAtLeast(0)
        return if (text.length <= limit) text else text.takeLast(limit)
    }
}
