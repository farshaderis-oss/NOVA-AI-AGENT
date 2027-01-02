package com.example.novaaiagent

import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.NovaAppearanceStyle
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.HistoryLoadState
import com.example.novaaiagent.domain.model.MemoryScope
import com.example.novaaiagent.domain.model.ToolCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NovaStateUnitTest {
    @Test
    fun unavailableAgentCannotReportSuccess() {
        val holder = NovaStateHolder()
        holder.startAgentTask("test")
        holder.approveAgentAction()
        val state = holder.agentState.value
        assertEquals(com.example.novaaiagent.domain.model.AgentLifecycleState.FAILED, state.lifecycle)
        assertTrue(state.steps.isEmpty())
        assertEquals(null, state.lastToolOutput)
    }

    @Test
    fun translatorRecoveryPreservesBothPreviousFiles() {
        val dir = java.nio.file.Files.createTempDirectory("nova_recovery").toFile()
        try {
            val part = java.io.File(dir, "model.part")
            part.writeText("one")
            val first = com.example.novaaiagent.platform.localai.GemmaTextStoragePolicy.quarantine(part)
            assertFalse(part.exists())
            part.writeText("two")
            val second = com.example.novaaiagent.platform.localai.GemmaTextStoragePolicy.quarantine(part)
            assertEquals("one", first.readText())
            assertEquals("two", second.readText())
            assertFalse(part.exists())
        } finally { dir.deleteRecursively() }
    }


    @Test
    fun allTenToolCategoriesExist() {
        assertEquals(10, ToolCategory.entries.size)
        val holder = NovaStateHolder()
        assertEquals(10, holder.tools.value.size)
    }

    @Test
    fun themeAndLanguageToggleWork() {
        val holder = NovaStateHolder()
        val initialTheme = holder.settings.value.isDarkTheme
        holder.toggleTheme()
        assertEquals(!initialTheme, holder.settings.value.isDarkTheme)

        holder.setLanguage(AppLanguage.EN)
        assertEquals(AppLanguage.EN, holder.settings.value.language)
        assertEquals(AppLanguage.EN, holder.voiceState.value.selectedLanguage)
    }

    @Test
    fun systemThemeAndStartupPreferenceKeepSafeDefaults() {
        val holder = NovaStateHolder()
        assertFalse(holder.settings.value.openAgentOnStart)
        assertFalse(holder.settings.value.followSystemTheme)
        holder.setThemeMode("system")
        assertTrue(holder.settings.value.followSystemTheme)
        holder.setThemeMode("dark")
        assertFalse(holder.settings.value.followSystemTheme)
        assertTrue(holder.settings.value.isDarkTheme)
        holder.setThemeMode("light")
        assertFalse(holder.settings.value.isDarkTheme)
        holder.setOpenAgentOnStart(true)
        assertTrue(holder.settings.value.openAgentOnStart)
        holder.setOpenAgentOnStart(false)
        assertFalse(holder.settings.value.openAgentOnStart)
    }

    @Test
    fun appearanceStyleIsIndependentOfColorAndLanguage() {
        val holder = NovaStateHolder()
        assertEquals(NovaAppearanceStyle.LIVING_WATER, holder.settings.value.appearanceStyle)
        holder.setThemeMode("dark")
        holder.setLanguage(AppLanguage.EN)
        holder.setAppearanceStyle(NovaAppearanceStyle.CLASSIC_GLASS)
        assertEquals(NovaAppearanceStyle.CLASSIC_GLASS, holder.settings.value.appearanceStyle)
        assertTrue(holder.settings.value.isDarkTheme)
        assertEquals(AppLanguage.EN, holder.settings.value.language)
        holder.setThemeMode("system")
        assertEquals(NovaAppearanceStyle.CLASSIC_GLASS, holder.settings.value.appearanceStyle)
        holder.setAppearanceStyle(NovaAppearanceStyle.LIVING_WATER)
        assertTrue(holder.settings.value.followSystemTheme)
    }

    @Test
    fun appearanceStyleIdsHaveSafeFallback() {
        NovaAppearanceStyle.entries.forEach { style ->
            assertEquals(style, NovaAppearanceStyle.fromId(style.id))
        }
        assertEquals(NovaAppearanceStyle.LIVING_WATER, NovaAppearanceStyle.fromId(null))
        assertEquals(NovaAppearanceStyle.LIVING_WATER, NovaAppearanceStyle.fromId("unknown"))
    }

    @Test
    fun memoryCrudWorksCleanly() {
        val holder = NovaStateHolder()
        val initialSize = holder.memories.value.size
        holder.addMemory(MemoryScope.LONG_TERM, "API Policy", "No hardcoded keys")
        assertEquals(initialSize + 1, holder.memories.value.size)

        val added = holder.memories.value.first()
        holder.updateMemory(added.id, "API Policy v2", "Use secure backend proxy")
        assertEquals("API Policy v2", holder.memories.value.first().title)

        holder.deleteMemory(added.id)
        assertEquals(initialSize, holder.memories.value.size)
    }

    @Test
    fun clearHistorySwitchesToEmptyState() {
        val holder = NovaStateHolder()
        holder.clearAllHistory()
        assertTrue(holder.history.value.isEmpty())
        assertEquals(HistoryLoadState.EMPTY, holder.historyLoadState.value)
        assertFalse(holder.settings.value.apiConfigured)
    }
}
