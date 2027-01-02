package com.example.novaaiagent

import com.example.novaaiagent.data.local.DatabaseMigrationGuard
import com.example.novaaiagent.data.local.MigrationAuditResult
import com.example.novaaiagent.data.local.MigrationStep
import com.example.novaaiagent.data.local.NovaDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.DriverManager
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test

class Test_DatabaseMigrationGuard {
    @Test
    fun validatesContiguousNonDestructiveChain() {
        val valid = listOf(MigrationStep(1, 2), MigrationStep(2, 3), MigrationStep(3, 4))
        assertEquals(MigrationAuditResult.Valid, DatabaseMigrationGuard.validateChain(1, 4, valid))

        val gap = listOf(MigrationStep(1, 2))
        assertEquals(MigrationAuditResult.Invalid("MISSING_MIGRATION_FROM_2"), DatabaseMigrationGuard.validateChain(1, 3, gap))

        val destructive = listOf(MigrationStep(1, 2, destructive = true), MigrationStep(2, 3))
        assertEquals(MigrationAuditResult.Invalid("DESTRUCTIVE_MIGRATION_FORBIDDEN"), DatabaseMigrationGuard.validateChain(1, 3, destructive))
    }
}

/**
 * Exercises the actual production Migration objects against an isolated SQLite database.
 * Historical v1 fixture is based on NovaEntities.kt at fe40cea (Room export was disabled then).
 * This is a JVM SQL/data retention regression test, not an on-device Room-open test.
 */
class NovaMigrationSqlTest {
    private val migrations = listOf(NovaDatabase.MIGRATION_1_2, NovaDatabase.MIGRATION_2_3, NovaDatabase.MIGRATION_3_4)

    private fun execute(db: Connection, sql: String) {
        db.createStatement().use { it.execute(sql) }
    }

    private fun scalar(db: Connection, sql: String): String? =
        db.createStatement().use { st -> st.executeQuery(sql).use { rs ->
            check(rs.next()) { "Expected a row" }
            rs.getString(1)
        } }

    private fun supportDb(db: Connection): SupportSQLiteDatabase =
        Proxy.newProxyInstance(SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java)) { _, method, args ->
            check(method.name == "execSQL" && args?.size == 1) { "Unsupported migration operation: ${method.name}" }
            val sql = requireNotNull(args)[0] as String
            execute(db, sql)
            null
        } as SupportSQLiteDatabase

    private fun createV1(db: Connection) {
        execute(db, "PRAGMA foreign_keys=ON")
        execute(db, "CREATE TABLE conversations (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, preview TEXT NOT NULL, updatedAtMillis INTEGER NOT NULL)")
        execute(db, "CREATE TABLE messages (id TEXT NOT NULL PRIMARY KEY, conversationId TEXT NOT NULL, isUser INTEGER NOT NULL, text TEXT NOT NULL, timestampLabel TEXT NOT NULL, attachmentLabel TEXT, tokenCount INTEGER NOT NULL, createdAtMillis INTEGER NOT NULL, FOREIGN KEY(conversationId) REFERENCES conversations(id) ON DELETE CASCADE)")
        execute(db, "CREATE INDEX index_messages_conversationId ON messages(conversationId)")
        execute(db, "CREATE TABLE memories (id TEXT NOT NULL PRIMARY KEY, scope TEXT NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, updatedAtMillis INTEGER NOT NULL)")
        execute(db, "CREATE TABLE agent_runs (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, userRequest TEXT NOT NULL, lifecycle TEXT NOT NULL, startedAtMillis INTEGER NOT NULL, elapsedSeconds INTEGER NOT NULL)")
        execute(db, "CREATE TABLE agent_steps (id TEXT NOT NULL PRIMARY KEY, runId TEXT NOT NULL, stepIndex INTEGER NOT NULL, titleFa TEXT NOT NULL, titleEn TEXT NOT NULL, toolName TEXT NOT NULL, riskLevel TEXT NOT NULL, status TEXT NOT NULL, output TEXT, FOREIGN KEY(runId) REFERENCES agent_runs(id) ON DELETE CASCADE)")
        execute(db, "CREATE INDEX index_agent_steps_runId ON agent_steps(runId)")
        execute(db, "INSERT INTO conversations VALUES ('c','kept title','preview',1)")
        execute(db, "INSERT INTO messages VALUES ('m','c',1,'kept chat','now',NULL,12,1)")
        execute(db, "INSERT INTO memories VALUES ('memo','local','title','kept memory',1)")
        execute(db, "INSERT INTO agent_runs VALUES ('run','title','request','done',1,2)")
        execute(db, "INSERT INTO agent_steps VALUES ('step','run',0,'fa','en','tool','LOW','done','kept step')")
    }

    @Test fun productionMigrationPathsPreserveExistingRows() {
        Class.forName("org.sqlite.JDBC")
        assertEquals(MigrationAuditResult.Valid, DatabaseMigrationGuard.validateChain(
            1, 4, migrations.map { MigrationStep(it.startVersion, it.endVersion) }))
        for (startingVersion in 1..3) {
            DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
                createV1(db)
                val support = supportDb(db)
                migrations.take(startingVersion - 1).forEach { it.migrate(support) }
                if (startingVersion >= 2) {
                    execute(db, "INSERT INTO local_models VALUES ('model','name','params','size','ctx','task',1,'https://example.invalid','model.task',1,1,1,'fa','en')")
                }
                if (startingVersion >= 3) {
                    execute(db, "UPDATE messages SET reportUrl='saved report', reportHtml='html', reportImage=X'01FF' WHERE id='m'")
                }
                migrations.drop(startingVersion - 1).forEach { it.migrate(support) }
                assertEquals("kept title", scalar(db, "SELECT title FROM conversations WHERE id='c'"))
                assertEquals("kept chat", scalar(db, "SELECT text FROM messages WHERE id='m'"))
                assertEquals("12", scalar(db, "SELECT tokenCount FROM messages WHERE id='m'"))
                assertEquals("kept memory", scalar(db, "SELECT content FROM memories WHERE id='memo'"))
                assertEquals("kept step", scalar(db, "SELECT output FROM agent_steps WHERE id='step'"))
                assertEquals(if (startingVersion >= 2) "1" else "0", scalar(db, "SELECT COUNT(*) FROM local_models"))
                if (startingVersion >= 2) assertEquals("model.task", scalar(db, "SELECT localPath FROM local_models WHERE id='model'"))
                if (startingVersion >= 3) {
                    assertEquals("saved report", scalar(db, "SELECT reportUrl FROM messages WHERE id='m'"))
                    assertEquals("01FF", scalar(db, "SELECT hex(reportImage) FROM messages WHERE id='m'"))
                }
                assertEquals(null, scalar(db, "SELECT feedback FROM messages WHERE id='m'"))
                execute(db, "UPDATE messages SET feedback='positive',replyToMessageId='r',replyToPreview='reply' WHERE id='m'")
                assertEquals("positive", scalar(db, "SELECT feedback FROM messages WHERE id='m'"))
                execute(db, "INSERT INTO message_reports VALUES ('report','m','c','reason',NULL,'snippet',2)")
                assertEquals("1", scalar(db, "SELECT COUNT(*) FROM message_reports"))
                // Verify no orphan rows and SQLite integrity is sound.
                db.createStatement().use { st -> st.executeQuery("PRAGMA foreign_key_check").use { rs -> assertTrue(!rs.next()) } }
                assertEquals("ok", scalar(db, "PRAGMA integrity_check"))
            }
        }
    }
}
