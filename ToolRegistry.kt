package com.example.novaaiagent.agent

import com.example.novaaiagent.domain.model.ToolCategory
import java.util.concurrent.ConcurrentHashMap

class ToolRegistry(initialTools: List<ToolContract> = emptyList()) {
    private val tools = ConcurrentHashMap<String, ToolContract>()

    init {
        initialTools.forEach { register(it) }
    }

    fun register(tool: ToolContract) {
        tools[tool.id] = tool
    }

    fun get(id: String): ToolContract? = tools[id]

    fun byCategory(category: ToolCategory): List<ToolContract> =
        tools.values.filter { it.category == category }.sortedBy { it.id }

    fun all(): List<ToolContract> = tools.values.sortedBy { it.id }
}
