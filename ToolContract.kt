package com.example.novaaiagent.agent

import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

data class ToolInput(
    val query: String = "",
    val params: Map<String, String> = emptyMap()
)

data class ToolOutput(
    val toolId: String,
    val success: Boolean,
    val summaryFa: String,
    val summaryEn: String,
    val data: Map<String, String> = emptyMap(),
    val errorCode: String? = null,
    // Ephemeral visual result; deliberately separate from data sent to providers or logs.
    val previewImage: ByteArray? = null,
    val previewHtml: String? = null
)

interface ToolContract {
    val id: String
    val name: String
    val description: String
    val category: ToolCategory
    val inputSchema: Map<String, String>
    val outputSchema: Map<String, String>
    val requiredPermissions: List<String>
    val riskLevel: RiskLevel
    val timeoutMs: Long
    val supportsCancel: Boolean

    suspend fun execute(input: ToolInput): ToolOutput
}

object ResultValidator {
    fun validate(tool: ToolContract, output: ToolOutput): ToolOutput {
        if (output.toolId != tool.id) {
            return ToolOutput(
                toolId = tool.id,
                success = false,
                summaryFa = "خطای اعتبارسنجی: شناسه ابزار با خروجی مطابقت ندارد.",
                summaryEn = "Validation failed: toolId mismatch.",
                errorCode = "TOOL_ID_MISMATCH"
            )
        }
        if (output.summaryFa.isBlank() && output.summaryEn.isBlank()) {
            return ToolOutput(
                toolId = tool.id,
                success = false,
                summaryFa = "خطای اعتبارسنجی: خروجی ابزار خالی است.",
                summaryEn = "Validation failed: empty tool output.",
                errorCode = "EMPTY_OUTPUT"
            )
        }
        if (output.success && (output.errorCode != null || tool.outputSchema.any { (key, type) ->
                val value = output.data[key]
                value == null || !validField(type, value)
            } || (tool.id == "sys_battery_status" && tool.outputSchema.containsKey("percent") &&
                (output.data["percent"]?.toIntOrNull() ?: -1) !in 0..100))) {
            return ToolOutput(tool.id, false, "خروجی ابزار با قرارداد معتبر مطابقت ندارد.",
                "Tool output violates its registered contract.", errorCode = "INVALID_TOOL_EVIDENCE")
        }
        // Reconstruct a battery report from validated evidence so a contradictory
        // prose summary can never override an actual measurement.
        if (output.success && tool.id == "sys_battery_status" &&
            tool.outputSchema.keys.containsAll(setOf("percent", "charging"))) {
            val percent = output.data.getValue("percent").toInt()
            val charging = output.data.getValue("charging") == "true"
            return output.copy(
                summaryFa = "میزان باتری: $percent% (${if (charging) "در حال شارژ" else "دشارژ"})",
                summaryEn = "Battery level: $percent% (${if (charging) "charging" else "discharging"})"
            )
        }
        val safeSummaryFa = output.summaryFa.take(1500)
        val safeSummaryEn = output.summaryEn.take(1500)
        return output.copy(summaryFa = safeSummaryFa, summaryEn = safeSummaryEn)
    }

    private fun validField(type: String, value: String): Boolean = when (type) {
        "String" -> value.isNotBlank()
        "Int" -> value.toIntOrNull() != null
        "Long" -> value.toLongOrNull() != null
        "Boolean" -> value == "true" || value == "false"
        "RamPair" -> value.split('/').let { parts ->
            val free = parts.getOrNull(0)?.toLongOrNull()
            val total = parts.getOrNull(1)?.toLongOrNull()
            parts.size == 2 && free != null && total != null && free >= 0 && total > 0 && free <= total
        }
        else -> false
    }
}


/** A single additional read, never an automatic repeat of a state-changing action. */
object VerifiedToolRecovery {
    private val readOnlyIds = setOf("sys_battery_status", "sys_device_info")
    private val retryable = setOf("TIMEOUT", "TOOL_EXECUTION_FAILED", "TOOL_FAILED", "EMPTY_OUTPUT", "INVALID_TOOL_EVIDENCE", "TOOL_ID_MISMATCH")

    suspend fun recover(
        tool: ToolContract,
        input: ToolInput,
        first: ToolOutput,
        stillAuthorized: suspend () -> Boolean,
        onRetry: () -> Unit = {}
    ): ToolOutput {
        val initial = ResultValidator.validate(tool, first)
        if (initial.success || initial.errorCode !in retryable || tool.id !in readOnlyIds ||
            tool.riskLevel != RiskLevel.LOW || !tool.supportsCancel || tool.outputSchema.isEmpty()) return initial
        // Recheck at the actual retry boundary; a changed policy or cancelled task wins.
        if (!stillAuthorized()) return initial
        delay(150)
        if (!stillAuthorized()) return initial
        onRetry()
        val second = try {
            withTimeoutOrNull(tool.timeoutMs.coerceIn(1L, 15_000L)) { tool.execute(input) }
                ?: ToolOutput(tool.id, false, "مهلت بررسی مجدد پایان یافت.", "Diagnostic retry timed out.", errorCode = "TIMEOUT")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ToolOutput(tool.id, false, "بررسی مجدد ناموفق بود.", "Diagnostic retry failed.", errorCode = "TOOL_EXECUTION_FAILED")
        }
        return ResultValidator.validate(tool, second)
    }
}
