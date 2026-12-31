package com.example.novaaiagent.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        MemoryEntity::class,
        AgentRunEntity::class,
        AgentStepEntity::class,
        LocalModelEntity::class,
        MessageReportEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun agentDao(): AgentDao
    abstract fun localModelDao(): LocalModelDao
    abstract fun messageReportDao(): MessageReportDao

    companion object {
        @Volatile
        private var instance: NovaDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `local_models` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `parametersLabel` TEXT NOT NULL,
                        `sizeLabel` TEXT NOT NULL,
                        `contextLabel` TEXT NOT NULL,
                        `formatBadge` TEXT NOT NULL,
                        `isMediaPipeDirect` INTEGER NOT NULL,
                        `downloadUrl` TEXT NOT NULL,
                        `localPath` TEXT,
                        `isDownloaded` INTEGER NOT NULL,
                        `isEnabled` INTEGER NOT NULL,
                        `isSelected` INTEGER NOT NULL,
                        `notesFa` TEXT NOT NULL,
                        `notesEn` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN reportUrl TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN reportHtml TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN reportImage BLOB")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN feedback TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN replyToMessageId TEXT")
                db.execSQL("ALTER TABLE messages ADD COLUMN replyToPreview TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `message_reports` (
                        `id` TEXT NOT NULL,
                        `messageId` TEXT NOT NULL,
                        `conversationId` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `note` TEXT,
                        `messageSnippet` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): NovaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    NovaDatabase::class.java,
                    "nova_ai_agent.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
