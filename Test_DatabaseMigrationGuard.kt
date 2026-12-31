package com.example.novaaiagent

import com.example.novaaiagent.data.local.DatabaseMigrationGuard
import com.example.novaaiagent.data.local.MigrationAuditResult
import com.example.novaaiagent.data.local.MigrationStep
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
