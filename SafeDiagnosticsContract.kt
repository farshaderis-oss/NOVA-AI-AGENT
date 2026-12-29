package com.example.novaaiagent.platform.tools

enum class DiagnosticScope {
    BATTERY,
    DEVICE_RAM,
    NETWORK_STATE,
    THERMAL,
    STORAGE
}

sealed class DiagnosticCheckResult {
    data class Permitted(val scope: DiagnosticScope, val readOnly: Boolean = true) : DiagnosticCheckResult()
    data class Denied(val reasonCode: String) : DiagnosticCheckResult()
}

/**
 * Allowlisted, strictly read-only diagnostic contract. Explicitly rejects
 * arbitrary shell execution, port scanning, or mutation requests.
 */
object SafeDiagnosticsContract {
    private val forbiddenPatterns = listOf(
        "rm ", "sudo ", "chmod ", "chown ", "su ", "sh -c", "bash -c",
        "nmap", "scan ", "curl ", "wget ", "iptables", "reboot"
    )

    private val scopeByCommand = mapOf(
        "battery" to DiagnosticScope.BATTERY,
        "ram" to DiagnosticScope.DEVICE_RAM,
        "memory_status" to DiagnosticScope.DEVICE_RAM,
        "network" to DiagnosticScope.NETWORK_STATE,
        "thermal" to DiagnosticScope.THERMAL,
        "storage" to DiagnosticScope.STORAGE
    )

    fun authorize(command: String): DiagnosticCheckResult {
        val normalized = command.trim().lowercase()
        if (normalized.isEmpty()) return DiagnosticCheckResult.Denied("EMPTY_COMMAND")
        if (forbiddenPatterns.any { normalized.contains(it) }) {
            return DiagnosticCheckResult.Denied("FORBIDDEN_SHELL_OR_SCAN")
        }
        val scope = scopeByCommand[normalized]
            ?: return DiagnosticCheckResult.Denied("UNLISTED_DIAGNOSTIC_SCOPE")
        return DiagnosticCheckResult.Permitted(scope = scope, readOnly = true)
    }
}
