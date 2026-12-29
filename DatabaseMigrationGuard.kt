package com.example.novaaiagent.data.local

data class MigrationStep(
    val startVersion: Int,
    val endVersion: Int,
    val destructive: Boolean = false
)

sealed class MigrationAuditResult {
    object Valid : MigrationAuditResult()
    data class Invalid(val reasonCode: String) : MigrationAuditResult()
}

/**
 * Validates that Room migration chains are strictly contiguous, incremental,
 * and non-destructive before schema upgrades are trusted.
 */
object DatabaseMigrationGuard {
    fun validateChain(
        fromVersion: Int,
        targetVersion: Int,
        steps: List<MigrationStep>
    ): MigrationAuditResult {
        if (targetVersion < fromVersion) return MigrationAuditResult.Invalid("DOWNGRADE_NOT_ALLOWED")
        if (targetVersion == fromVersion) return MigrationAuditResult.Valid
        if (steps.any { it.destructive }) return MigrationAuditResult.Invalid("DESTRUCTIVE_MIGRATION_FORBIDDEN")

        val byStart = steps.groupBy { it.startVersion }
        var current = fromVersion
        val visited = mutableSetOf<Int>()
        while (current < targetVersion) {
            if (!visited.add(current)) return MigrationAuditResult.Invalid("CYCLE_DETECTED")
            val next = byStart[current]?.firstOrNull { it.endVersion > current && it.endVersion <= targetVersion }
                ?: return MigrationAuditResult.Invalid("MISSING_MIGRATION_FROM_$current")
            current = next.endVersion
        }
        return MigrationAuditResult.Valid
    }
}
