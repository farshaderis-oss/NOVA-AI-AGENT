package com.example.novaaiagent.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val preview: String,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val isUser: Boolean,
    val text: String,
    val timestampLabel: String,
    val attachmentLabel: String? = null,
    val tokenCount: Int = 0,
    val createdAtMillis: Long
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey val id: String,
    val scope: String,
    val title: String,
    val content: String,
    val updatedAtMillis: Long
)

@Entity(tableName = "agent_runs")
data class AgentRunEntity(
    @PrimaryKey val id: String,
    val title: String,
    val userRequest: String,
    val lifecycle: String,
    val startedAtMillis: Long,
    val elapsedSeconds: Long
)

@Entity(
    tableName = "agent_steps",
    foreignKeys = [
        ForeignKey(
            entity = AgentRunEntity::class,
            parentColumns = ["id"],
            childColumns = ["runId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("runId")]
)
data class AgentStepEntity(
    @PrimaryKey val id: String,
    val runId: String,
    val stepIndex: Int,
    val titleFa: String,
    val titleEn: String,
    val toolName: String,
    val riskLevel: String,
    val status: String,
    val output: String? = null
)
