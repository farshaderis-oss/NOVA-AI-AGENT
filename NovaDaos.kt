package com.example.novaaiagent.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<ConversationEntity>>

    // Literal substring search over saved message text; no wildcard or external service.
    @Query("SELECT DISTINCT conversationId FROM messages WHERE instr(lower(text), lower(:term)) > 0")
    fun observeMessageSearchIds(term: String): Flow<List<String>>

    // REPLACE deletes the existing parent row and cascades to its messages. Upsert preserves it.
    @Upsert
    suspend fun upsert(conversation: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(conversation: ConversationEntity)

    @Query("SELECT EXISTS(SELECT 1 FROM conversations WHERE id = :id)")
    suspend fun exists(id: String): Boolean

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM conversations")
    suspend fun clearAll()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAtMillis ASC")
    fun observeByConversation(conversationId: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MessageEntity)

    @Query("SELECT SUM(tokenCount) FROM messages")
    fun observeTotalTokens(): Flow<Int?>

    @Query("UPDATE messages SET feedback = :feedback WHERE id = :messageId")
    suspend fun updateFeedback(messageId: String, feedback: String?)

    @Query("SELECT * FROM messages WHERE id = :messageId AND conversationId = :conversationId AND isUser = 1 LIMIT 1")
    suspend fun findInitiatingMessage(messageId: String, conversationId: String): MessageEntity?

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE id = :messageId AND conversationId = :conversationId)")
    suspend fun belongsToConversation(messageId: String, conversationId: String): Boolean

    @Query("DELETE FROM messages")
    suspend fun clearAll()
}

@Dao
interface MessageReportDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: MessageReportEntity)

    @Query("SELECT * FROM message_reports ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<MessageReportEntity>>

    @Query("SELECT * FROM message_reports WHERE messageId = :messageId ORDER BY createdAtMillis DESC")
    suspend fun getByMessageId(messageId: String): List<MessageReportEntity>

    @Query("DELETE FROM message_reports WHERE conversationId = :conversationId")
    suspend fun clearForConversation(conversationId: String)

    @Query("DELETE FROM message_reports")
    suspend fun clearAll()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM memories")
    suspend fun clearAll()
}

@Dao
interface AgentDao {
    @Query("SELECT * FROM agent_runs ORDER BY startedAtMillis DESC")
    fun observeRuns(): Flow<List<AgentRunEntity>>

    @androidx.room.Transaction
    suspend fun saveRun(run: AgentRunEntity, steps: List<AgentStepEntity>) {
        require(steps.all { it.runId == run.id })
        upsertRun(run)
        clearSteps(run.id)
        upsertSteps(steps)
    }

    @Query("DELETE FROM agent_steps WHERE runId = :runId")
    suspend fun clearSteps(runId: String)

    @Upsert
    suspend fun upsertRun(run: AgentRunEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSteps(steps: List<AgentStepEntity>)

    @Query("DELETE FROM agent_runs WHERE id = :id")
    suspend fun deleteRun(id: String)

    @Query("DELETE FROM agent_runs")
    suspend fun clearAllRuns()
}

@Dao
interface LocalModelDao {
    @Query("SELECT * FROM local_models ORDER BY isSelected DESC, isDownloaded DESC, isMediaPipeDirect DESC, name ASC")
    fun observeAll(): Flow<List<LocalModelEntity>>

    @Query("SELECT COUNT(*) FROM local_models")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(model: LocalModelEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(models: List<LocalModelEntity>)

    @Query("UPDATE local_models SET isSelected = 0")
    suspend fun clearSelected()

    @Query("UPDATE local_models SET isSelected = 1 WHERE id = :id")
    suspend fun setSelected(id: String)

    @Query("UPDATE local_models SET isEnabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("UPDATE local_models SET isDownloaded = 0, localPath = NULL, isSelected = 0 WHERE id = :id")
    suspend fun markDeleted(id: String)

    @Query("DELETE FROM local_models WHERE id = :id")
    suspend fun deleteById(id: String)
}
