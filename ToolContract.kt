package com.example.novaaiagent.agent

import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory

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
        val safeSummaryFa = output.summaryFa.take(1500)
        val safeSummaryEn = output.summaryEn.take(1500)
        return output.copy(summaryFa = safeSummaryFa, summaryEn = safeSummaryEn)
    }
}
