package com.example.novaaiagent.platform.tools

import com.example.novaaiagent.agent.ToolContract
import com.example.novaaiagent.agent.ToolInput
import com.example.novaaiagent.agent.ToolOutput
import com.example.novaaiagent.core.ai.ProviderSensitiveDataRedactor
import com.example.novaaiagent.data.local.MemoryDao
import com.example.novaaiagent.data.local.MemoryEntity
import com.example.novaaiagent.domain.model.MemoryScope
import com.example.novaaiagent.domain.model.RiskLevel
import com.example.novaaiagent.domain.model.ToolCategory
import kotlinx.coroutines.flow.first
import java.util.UUID

class MemorySearchTool(private val memoryDao: MemoryDao) : ToolContract {
    override val id = "memory_search"
    override val name = "Memory Search"
    override val description = "Search persisted long-term and short-term memory in Room"
    override val category = ToolCategory.MEMORY
    override val inputSchema = mapOf("query" to "String")
    override val outputSchema = mapOf("count" to "Int")
    override val requiredPermissions = emptyList<String>()
    override val riskLevel = RiskLevel.LOW
    override val timeoutMs = 4000L
    override val supportsCancel = true

    override suspend fun execute(input: ToolInput): ToolOutput {
        val q = input.query.trim()
        val all = memoryDao.observeAll().first()
        val matches = if (q.isEmpty()) all else all.filter {
            it.title.contains(q, ignoreCase = true) || it.content.contains(q, ignoreCase = true)
        }
        val preview = matches.take(3).joinToString(" | ") { "${it.title}: ${it.content}" }
        return ToolOutput(
            toolId = id,
            success = true,
            summaryFa = if (matches.isEmpty()) "مورد مرتبطی در حافظه یافت نشد." else "${matches.size} مورد در حافظه یافت شد: $preview",
            summaryEn = if (matches.isEmpty()) "No matching memories found." else "Found ${matches.size} memories: $preview",
            data = mapOf("count" to matches.size.toString())
        )
    }
}

class MemorySaveTool(private val memoryDao: MemoryDao) : ToolContract {
    override val id = "memory_save"
    override val name = "Memory Save"
    override val description = "Save a new memory entry into Room database"
    override val category = ToolCategory.MEMORY
    override val inputSchema = mapOf("title" to "String", "content" to "String", "scope" to "LONG_TERM|SHORT_TERM")
    override val outputSchema = mapOf("id" to "String")
    override val requiredPermissions = emptyList<String>()
    override val riskLevel = RiskLevel.MEDIUM
    override val timeoutMs = 4000L
    override val supportsCancel = true

    override suspend fun execute(input: ToolInput): ToolOutput {
        val title =ProviderSensitiveDataRedactor.redact( input.params["title"]?.trim().orEmpty().ifEmpty { "یادداشت Agent" }).take(80)
        val content = ProviderSensitiveDataRedactor.redact(input.params["content"]?.trim().orEmpty().ifEmpty { input.query.trim() }).take(1_200)
        if (content.isBlank()) {
            return ToolOutput(
                toolId = id,
                success = false,
                summaryFa = "محتوای حافظه نمی‌تواند خالی باشد.",
                summaryEn = "Memory content cannot be empty.",
                errorCode = "EMPTY_CONTENT"
            )
        }
        val scope = if (input.params["scope"] == MemoryScope.SHORT_TERM.name) {
            MemoryScope.SHORT_TERM.name
        } else {
            MemoryScope.LONG_TERM.name
        }
        val idValue = "mem-${UUID.randomUUID()}"
        memoryDao.upsert(MemoryEntity(idValue, scope, title, content, System.currentTimeMillis()))
        return ToolOutput(
            toolId = id,
            success = true,
            summaryFa = "حافظه «$title» در Room ذخیره شد.",
            summaryEn = "Saved memory \"$title\" to Room.",
            data = mapOf("id" to idValue)
        )
    }
}
