package com.example.novaaiagent

import com.example.novaaiagent.core.ai.NovaCoreEngine
import com.example.novaaiagent.core.ai.NovaCoreEngine.OfflineIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Test_NovaCoreEngine {

    @Test
    fun spokenCommandsStayDistinct() {
        assertTrue(NovaCoreEngine.isStop("استاپ!"))
        assertFalse(NovaCoreEngine.isStop("استاپ یعنی چه؟"))
        assertEquals(OfflineIntent.TODAY, NovaCoreEngine.classify("تاریخ امروز را بگو").intent)
        assertEquals(OfflineIntent.NETWORK, NovaCoreEngine.classify("دسترسی تو به وای فای برقرار هست یا نه؟").intent)
        val history = listOf(
            com.example.novaaiagent.core.ai.AiMessage(false, "۱۰۰ درصد"),
            com.example.novaaiagent.core.ai.AiMessage(true, "درست بود"),
            com.example.novaaiagent.core.ai.AiMessage(false, "باشه، در این گفتگو سبک همین پاسخ را در نظر می‌گیرم.")
        )
        assertNull(NovaCoreEngine.confirmedStyle(history.take(2)))
        assertEquals(" جواب مستقیم را اول بگو.", NovaCoreEngine.confirmedStyle(history)?.first)
    }

    private fun engine(
        battery: suspend (Boolean) -> String = { if (it) "باتری ۸۰٪" else "Battery 80%" },
        device: suspend (Boolean) -> String = { if (it) "رم آزاد ۲GB" else "Free RAM 2GB" },
        network: suspend (Boolean) -> String = { if (it) "وای‌فای" else "Wi-Fi" },
        memory: (suspend (String, Boolean) -> String)? = { q, fa ->
            if (fa) "جستجوی حافظه برای: $q" else "Memory search for: $q"
        }
    ) = NovaCoreEngine(battery, device, network, memory)

    @Test
    fun classifiesSupportedPersianAndEnglishCommands() {
        assertEquals(OfflineIntent.BATTERY, NovaCoreEngine.classify("باتری").intent)
        assertEquals(OfflineIntent.BATTERY, NovaCoreEngine.classify("  Battery Status ").intent)
        assertEquals(OfflineIntent.DEVICE, NovaCoreEngine.classify("رم").intent)
        assertEquals(OfflineIntent.DEVICE, NovaCoreEngine.classify("device info").intent)
        assertEquals(OfflineIntent.NETWORK, NovaCoreEngine.classify("وضعیت شبکه").intent)
        assertEquals(OfflineIntent.NETWORK, NovaCoreEngine.classify("network").intent)
        assertEquals(OfflineIntent.HELP, NovaCoreEngine.classify("راهنما").intent)
        assertEquals(OfflineIntent.HELP, NovaCoreEngine.classify("capabilities").intent)
        assertEquals(OfflineIntent.UNKNOWN, NovaCoreEngine.classify("Write a poem").intent)
    }

    @Test
    fun recognizesNaturalReadOnlyNetworkRequests() = runTest {
        val phrase = "برو به وای‌فای و علت سرعت کم اینترنت را پیدا کن"
        assertEquals(OfflineIntent.NETWORK, NovaCoreEngine.classify(phrase).intent)
        assertEquals("وای‌فای", engine().handle(phrase, isFa = true))
        assertEquals(OfflineIntent.NETWORK, NovaCoreEngine.classify("چرا اینترنت کند است؟").intent)
        assertEquals(OfflineIntent.UNKNOWN, NovaCoreEngine.classify("رمز وای فای را عوض کن").intent)
    }

    @Test
    fun extractsMemoryQueryForPersianAndEnglishPrefixes() {
        val fa = NovaCoreEngine.classify("حافظه پروژه نوا")
        assertEquals(OfflineIntent.MEMORY, fa.intent)
        assertEquals("پروژه نوا", fa.extractedQuery)

        val en = NovaCoreEngine.classify("memory: API notes")
        assertEquals(OfflineIntent.MEMORY, en.intent)
        assertEquals("API notes", en.extractedQuery)

        val bare = NovaCoreEngine.classify("memory")
        assertEquals(OfflineIntent.MEMORY, bare.intent)
        assertEquals("", bare.extractedQuery)
    }

    @Test
    fun routesDiagnosticsAndHelpWithoutExternalCalls() = runTest {
        val core = engine()
        assertEquals("باتری ۸۰٪", core.handle("وضعیت باتری", isFa = true))
        assertEquals("Free RAM 2GB", core.handle("ram", isFa = false))
        assertEquals("Wi-Fi", core.handle("network status", isFa = false))
        assertEquals("جستجوی حافظه برای: کلید", core.handle("حافظه کلید", isFa = true))
        assertNull(core.handle("unknown prompt", isFa = true))

        val helpEn = core.handle("help", isFa = false).orEmpty()
        assertTrue(helpEn.contains("battery"))
        assertTrue(helpEn.contains("no external requests"))

        val noMemoryCore = engine(memory = null)
        assertNull(noMemoryCore.handle("memory test", isFa = false))
        assertFalse(noMemoryCore.handle("help", isFa = false).orEmpty().contains("local memory search"))
    }

    @Test
    fun answersBasicSocialPhrasesWithoutCallingTools() = runTest {
        val core = engine(
            battery = { error("Greeting must not read battery") },
            device = { error("Greeting must not read device") },
            network = { error("Greeting must not read network") },
            memory = { _, _ -> error("Greeting must not access memory") }
        )
        assertEquals(OfflineIntent.GREETING, NovaCoreEngine.classify(" سلام! ").intent)
        assertEquals(OfflineIntent.GREETING, NovaCoreEngine.classify("Hello!").intent)
        assertEquals("سلام! من نوا هستم. چطور می‌توانم کمکت کنم؟", core.handle("سلام", isFa = true))
        assertEquals("Hello! I’m NOVA. How can I help?", core.handle("HELLO!", isFa = false))
        assertTrue(core.handle("خوبی؟", isFa = true).orEmpty().contains("آماده‌ام"))
        assertTrue(core.handle("ممنون", isFa = true).orEmpty().startsWith("خواهش"))
        assertTrue(core.handle("تو کی هستی؟", isFa = true).orEmpty().contains("دستیار آفلاین"))
        assertNull(core.handle("سلام وضعیت باتری را بخوان", isFa = true))
        assertNull(core.handle("Write a poem", isFa = false))
    }

    @Test
    fun isolatesToolFailuresAndRethrowsCancellation() = runTest {
        val failing = engine(battery = { throw IllegalStateException("boom") })
        assertEquals("Local command execution failed.", failing.handle("battery", isFa = false))
        assertEquals("اجرای دستور محلی با خطا مواجه شد.", failing.handle("باتری", isFa = true))

        val cancelling = engine(device = { throw CancellationException("cancelled") })
        var caught = false
        try {
            cancelling.handle("ram", isFa = false)
        } catch (_: CancellationException) {
            caught = true
        }
        assertTrue(caught)
    }
}

class Test_NovaLocalFolderCommands {
    @org.junit.Test fun onlyExplicitLocalFolderCommandsAreMatched() {
        org.junit.Assert.assertTrue(NovaCoreEngine.isModelFolderQuery("آدرس پوشه nova را بده"))
        org.junit.Assert.assertTrue(NovaCoreEngine.isModelFolderQuery("پوشه نوا کجاست؟"))
        org.junit.Assert.assertFalse(NovaCoreEngine.isModelFolderQuery("پوشه نوا را پاک کن"))
        org.junit.Assert.assertFalse(NovaCoreEngine.isModelFolderQuery("آدرس اینترنت را بده"))
        org.junit.Assert.assertTrue(NovaCoreEngine.isTranslatePrevious("کل پیام ترجمه شود"))
    }
}
