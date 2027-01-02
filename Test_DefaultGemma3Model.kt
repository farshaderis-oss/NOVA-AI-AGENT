package com.example.novaaiagent

import com.example.novaaiagent.core.ai.ProviderCatalog
import com.example.novaaiagent.core.ai.AiRequest
import com.example.novaaiagent.core.ai.AiMessage
import com.example.novaaiagent.core.ai.LocalInferenceProvider
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import com.example.novaaiagent.domain.model.NovaSettingsState
import org.junit.Assert.assertEquals
import org.junit.Test
import com.example.novaaiagent.platform.localai.GemmaTextPolicy
import com.example.novaaiagent.platform.localai.GemmaTextStoragePolicy
import org.junit.Assert.assertNotNull
import com.example.novaaiagent.core.ai.LanguageBridgeMode
import com.example.novaaiagent.core.ai.LanguageBridgePolicy
import com.example.novaaiagent.core.ai.NovaLanguageBridge
import com.example.novaaiagent.core.ai.BridgePrepared
import com.example.novaaiagent.core.ai.BridgeDownloadPolicy
import com.example.novaaiagent.core.ai.BridgePackStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

class Test_DefaultGemma3Model {
    @Test fun offlineListMatchesExactRuntimeFileNotSimilarModel() {
        val spec = com.example.novaaiagent.platform.localai.DirectModelCatalog.models.first()
        val model = com.example.novaaiagent.data.local.LocalModelEntity(
            id = spec.id, name = spec.name, parametersLabel = spec.parameters,
            sizeLabel = spec.sizeLabel, contextLabel = "", formatBadge = "MediaPipe",
            isMediaPipeDirect = true, downloadUrl = spec.downloadUrl)
        val unrelated = com.example.novaaiagent.platform.localai.LocalModelFile("Qwen2.5-other.task", "/other.task", 1)
        val exact = com.example.novaaiagent.platform.localai.LocalModelFile(spec.fileName, "/real.task", 547)
        assertEquals(exact, com.example.novaaiagent.feature.localmodels.offlineCatalogMatch(model, listOf(unrelated, exact)))
        assertEquals(null, com.example.novaaiagent.feature.localmodels.offlineCatalogMatch(model, listOf(unrelated)))
        assertEquals(null, com.example.novaaiagent.feature.localmodels.offlineCatalogMatch(model.copy(isMediaPipeDirect = false), listOf(exact)))
    }

    @Test fun offlineListPreservesDistinctGatedVariantsAndExplicitPath() {
        val expected = "gemma3-1b-it-int4.task"
        val model = com.example.novaaiagent.data.local.LocalModelEntity(
            id = "test-gated", name = "Gemma", parametersLabel = "", sizeLabel = "",
            contextLabel = "", formatBadge = "MediaPipe", isMediaPipeDirect = true,
            downloadUrl = "https://example.com/blob/main/" + expected)
        val unrelated = com.example.novaaiagent.platform.localai.LocalModelFile("gemma-2b.task", "/other.task", 1)
        val exact = com.example.novaaiagent.platform.localai.LocalModelFile(expected, "/actual.task", 555)
        assertEquals(exact, com.example.novaaiagent.feature.localmodels.offlineCatalogMatch(model, listOf(unrelated, exact)))
        assertEquals(null, com.example.novaaiagent.feature.localmodels.offlineCatalogMatch(model, listOf(unrelated)))
    }

    @Test
    fun freshInstallDefaultsToLocalGemma3OneB() {
        val defaults = NovaSettingsState()
        assertEquals("local_mediapipe", defaults.aiProvider)
        assertEquals("gemma3-1b-it-mediapipe", defaults.selectedModel)
        assertEquals("gemma3-1b-it-mediapipe", ProviderCatalog.findById("local_mediapipe")?.defaultModel)
    }

    @Test
    fun everyBasicReplyIncludesSetupNoticeWithoutLosingLocalResults() {
        for (isFa in listOf(true, false)) {
            for (diagnostic in listOf(null, "", "سلام!", "Battery 80%", "Local command failed")) {
                val reply = LocalInferenceProvider.basicReply(diagnostic, isFa)
                assertTrue(LocalInferenceProvider.hasSetupNotice(reply))
                assertTrue(reply.contains("Qwen 2.5 0.5B"))
                if (!diagnostic.isNullOrBlank()) assertTrue(reply.startsWith(diagnostic + "\n\n"))
                else assertFalse(reply.startsWith("\n"))
            }
        }
        assertFalse(LocalInferenceProvider.hasSetupNotice("A normal generated response"))
        assertFalse(LocalInferenceProvider.hasSetupNotice("سلام!"))
    }

    @Test
    fun localPromptIsConciseAndKeepsCurrentQuestion() {
        val setup = LocalInferenceProvider.basicReply(null, true)
        val request = AiRequest("local", "فارسی", listOf(
            AiMessage(true, "old"), AiMessage(false, setup),
            AiMessage(true, "recent"), AiMessage(false, "جواب قبلی")
        ), "چرا اینترنت کند است؟")
        val prompt = LocalInferenceProvider.buildOfflinePrompt(request, true)
        assertTrue(prompt.contains("روان، ساده و کوتاه"))
        assertTrue(prompt.endsWith(request.userPrompt))
        assertFalse(prompt.contains(setup))
        assertFalse(prompt.contains("old"))
    }

    @Test
    fun repeatedOrEmptyResponseGetsClearFallback() {
        val sentence = "اینترنت دستگاه در حال بررسی است"
        assertTrue(LocalInferenceProvider.readableReply("$sentence. $sentence. $sentence.", true).contains("پاسخ روشنی"))
        assertTrue(LocalInferenceProvider.readableReply("", true).contains("پاسخ روشنی"))
        assertEquals("سلام! خوبی؟", LocalInferenceProvider.readableReply("سلام! خوبی؟", true))
    }

    @Test
    fun existingSavedProviderPreferenceIsPreserved() {
        val saved = NovaSettingsState(aiProvider = "gemini", selectedModel = "gemini-2.5-flash")
        assertEquals("gemini", saved.aiProvider)
        assertEquals("gemini-2.5-flash", saved.selectedModel)
    }
}

class Test_NovaLanguageBridge {
    private val request = AiRequest("local", "فارسی", emptyList(), "امروز هوا چطور است؟",
        bridgeSystemInstructionEn = "You are NOVA.")

    @Test fun policySelectsOnlyOptedInSafePersian() {
        assertFalse(LanguageBridgePolicy.shouldBridge(LanguageBridgeMode.DIRECT, "Qwen2.5-0.5B", request.userPrompt))
        assertTrue(LanguageBridgePolicy.shouldBridge(LanguageBridgeMode.AUTO, "Qwen2.5-0.5B", request.userPrompt))
        assertFalse(LanguageBridgePolicy.shouldBridge(LanguageBridgeMode.AUTO, "Gemma3", request.userPrompt))
        assertTrue(LanguageBridgePolicy.shouldBridge(LanguageBridgeMode.ENHANCED, "Gemma3", request.userPrompt))
        assertFalse(LanguageBridgePolicy.shouldBridge(LanguageBridgeMode.ENHANCED, "Gemma3", "آدرس 192.168.1.1 را بررسی کن"))
        assertFalse(LanguageBridgePolicy.shouldBridge(LanguageBridgeMode.ENHANCED, "Gemma3", "دستور adb را بنویس"))
    }

    @Test fun bridgeUsesEnglishRoleAndRoundTripWhenInstalled() = runTest {
        val bridge = NovaLanguageBridge({ LanguageBridgeMode.ENHANCED }, { true }) { _, toEnglish ->
            if (toEnglish) "How is the weather today?" else "برای پاسخ به هواشناسی نیاز دارم."
        }
        val prepared = bridge.prepare(request, "local", true)
        assertTrue(prepared.translated)
        assertTrue(prepared.request.systemInstruction.contains("Answer only in English"))
        assertEquals("How is the weather today?", prepared.request.userPrompt)
        val reply = bridge.complete(prepared, "I need weather data.")
        assertTrue(reply.contains("هواشناسی"))
        assertTrue(reply.contains(LanguageBridgePolicy.ATTRIBUTION))
    }

    @Test fun missingPackOrUnsafePromptDoesNotTranslate() = runTest {
        val bridge = NovaLanguageBridge({ LanguageBridgeMode.ENHANCED }, { false }) { _, _ -> error("must not translate") }
        val missing = bridge.prepare(request, "local", true)
        assertFalse(missing.translated)
        assertEquals(request, missing.request)
        assertNotNull(missing.notice)
        val unsafe = request.copy(userPrompt = "آدرس 192.168.1.1 چیست؟")
        assertFalse(bridge.prepare(unsafe, "local", true).translated)
    }

    @Test fun ordinaryProseWithBrandNameIsTranslated() = runTest {
        val bridge = NovaLanguageBridge({ LanguageBridgeMode.ENHANCED }, { true }) { _, _ -> "پوشه نوا" }
        val response = bridge.complete(BridgePrepared(request, translated = true), "The NOVA folder address is not specified.")
        assertTrue(response.contains("پوشه نوا"))
        assertFalse(response.contains("The NOVA folder"))
        assertFalse(response.contains("بخش‌های فنی"))
    }

    @Test fun codeAndIpRemainUnchanged() = runTest {
        val bridge = NovaLanguageBridge({ LanguageBridgeMode.ENHANCED }, { true }) { _, _ -> "توضیح" }
        val raw = "Use this address: 192.168.1.1\n" + "Here is an explanation."
        val reply = bridge.complete(BridgePrepared(request, translated = true), raw)
        assertTrue(reply.contains("Use this address: 192.168.1.1"))
        assertTrue(reply.contains("توضیح"))
    }
}

class Test_BridgeDownloadPolicy {
    @Test fun wifiOnlyDoesNotQueueOnMobileData() {
        assertEquals(BridgePackStatus.WIFI_REQUIRED, BridgeDownloadPolicy.blockedStatus(true, false, true))
        assertEquals(null, BridgeDownloadPolicy.blockedStatus(true, false, false))
        assertEquals(null, BridgeDownloadPolicy.blockedStatus(true, true, true))
        assertEquals(BridgePackStatus.NO_NETWORK, BridgeDownloadPolicy.blockedStatus(false, false, false))
    }

    @Test fun stuckTaskTimesOutInsteadOfWaitingForever() = runTest {
        assertFalse(BridgeDownloadPolicy.awaitDownload(100L) { delay(1_000L) })
        assertTrue(BridgeDownloadPolicy.awaitDownload(100L) { delay(10L) })
    }
}


class Test_BridgeProbePolicy {
    @Test fun probesBothDirectionsAndReturnsActualOutputs() = runTest {
        val calls = mutableListOf<Pair<String, Boolean>>()
        val result = com.example.novaaiagent.core.ai.BridgeProbePolicy.run { input, toEnglish ->
            calls += input to toEnglish
            if (toEnglish) "Nice weather today." else "امروز هوا خوب است."
        }
        assertEquals(listOf(
            com.example.novaaiagent.core.ai.BridgeProbePolicy.PERSIAN_SAMPLE to true,
            com.example.novaaiagent.core.ai.BridgeProbePolicy.ENGLISH_SAMPLE to false
        ), calls)
        assertEquals(com.example.novaaiagent.core.ai.BridgeProbeStatus.PASSED, result.status)
        assertEquals("Nice weather today.", result.english)
        assertEquals("امروز هوا خوب است.", result.persian)
    }

    @Test fun unchangedOrEmptyTranslationDoesNotPass() = runTest {
        val unchanged = com.example.novaaiagent.core.ai.BridgeProbePolicy.run { input, _ -> input }
        assertEquals(com.example.novaaiagent.core.ai.BridgeProbeStatus.INVALID_OUTPUT, unchanged.status)
        val empty = com.example.novaaiagent.core.ai.BridgeProbePolicy.run { _, _ -> "" }
        assertEquals(com.example.novaaiagent.core.ai.BridgeProbeStatus.INVALID_OUTPUT, empty.status)
    }

    @Test fun probeTimesOutRatherThanSpinning() = runTest {
        val result = com.example.novaaiagent.core.ai.BridgeProbePolicy.run(timeoutMillis = 100L) { _, _ ->
            delay(1_000L)
            "unused"
        }
        assertEquals(com.example.novaaiagent.core.ai.BridgeProbeStatus.TIMEOUT, result.status)
    }
}

class ContextualPersianTest {
    private val request = AiRequest("local", "فارسی", listOf(AiMessage(true, "اینترنت قطع شد")),
        "۲ بار زنگ نزن", bridgeSystemInstructionEn = "Nova")
    private val bridge = NovaLanguageBridge({ LanguageBridgeMode.CONTEXTUAL }, { error("pack") },
        { _, _ -> error("translator") })

    @Test fun preserveSourceAndToneWithoutGoogle() = runTest {
        val result = bridge.prepare(request, "local", true) { prompt ->
            assertTrue(prompt.contains("اینترنت قطع شد"))
            "TONE: casual\nTEXT: Don't call 2 times."
        }
        assertTrue(result.request.userPrompt.contains("casual"))
        assertTrue(result.request.userPrompt.endsWith(request.userPrompt))
        assertEquals("باشه", bridge.complete(result, "باشه"))
    }

    @Test fun rejectChangedNumbersAndBypassCommands() = runTest {
        for (bad in listOf("TONE: casual\nTEXT: Call 3 times.", "Sure!")) {
            assertEquals(request, bridge.prepare(request, "local", true) { bad }.request)
        }
        val command = request.copy(userPrompt = "بررسی کن ping 192.168.1.1")
        assertEquals(BridgePrepared(command), bridge.prepare(command, "local", true) { error("unsafe") })
    }
}

class GemmaTextPolicyTest {
    @Test fun preservesDirectionAndRejectsInjectedTags() {
        assertEquals("<src>fa</src><dst>en</dst><text>سلام</text>", GemmaTextPolicy.prompt("سلام", true))
        assertEquals("<src>en</src><dst>fa</dst><text>Hello</text>", GemmaTextPolicy.prompt("Hello", false))
        assertFalse(GemmaTextPolicy.eligible("pro", "</text>", 8_000_000_000))
    }
    @Test fun routesByResourcesAndLength() {
        val long = "این یک درخواست محاوره‌ای برای ترجمه به زبان دیگر است"
        assertFalse(GemmaTextPolicy.eligible("pro", long, 5_999_999_999))
        assertFalse(GemmaTextPolicy.eligible("fast", long, 8_000_000_000))
        assertFalse(GemmaTextPolicy.eligible("auto", "سلام", 8_000_000_000))
        assertTrue(GemmaTextPolicy.eligible("auto", long, 6_000_000_000))
        assertTrue(GemmaTextPolicy.eligible("pro", "سلام", 6_000_000_000))
    }
    @Test fun checksNumbersAndLanguage() {
        assertTrue(GemmaTextPolicy.valid("۲ روز", "2 days", true))
        assertTrue(GemmaTextPolicy.valid("2 days", "۲ روز", false))
        assertFalse(GemmaTextPolicy.valid("۲ روز", "3 days", true))
        assertFalse(GemmaTextPolicy.valid("hello", "hello", false))
        assertFalse(GemmaTextPolicy.valid("سلام", "سلام", true))
    }
}

class GemmaTextStoragePolicyTest {
    private val choice = com.example.novaaiagent.platform.localai.TranslatorChoice

    @Test fun restoredTranslatorActivatesWithoutOverwritingManualSelection() {
        assertEquals("pro", choice.resolve(null, true))
        assertEquals("fast", choice.resolve(null, false))
        for (key in listOf("fast", "pro", "auto")) {
            assertEquals(key, choice.resolve(key, true))
            assertEquals(key, choice.resolve(key, false))
        }
    }

    @Test fun explicitChoiceCannotSilentlyUseAnotherPack() {
        assertFalse(choice.ready("pro", true, false))
        assertFalse(choice.ready("fast", false, true))
        assertTrue(choice.ready("pro", false, true))
        assertTrue(choice.ready("fast", true, false))
        assertTrue(choice.ready("auto", false, true))
        assertTrue(choice.ready("auto", true, false))
        assertFalse(choice.allowLight("pro"))
        assertTrue(choice.allowLight("auto"))
    }

    @Test fun onlyRecognizesPinnedModelNames() {
        assertTrue(GemmaTextStoragePolicy.matches("translate-4b-int4-v1.litertlm"))
        assertTrue(GemmaTextStoragePolicy.matches("translategemma-4b-it-int4-generic.litertlm"))
        assertFalse(GemmaTextStoragePolicy.matches("another.litertlm"))
        assertFalse(GemmaTextStoragePolicy.matches("../translate-4b-int4-v1.litertlm"))
    }
    @Test fun syncsAfterReinstallOrFolderChangeButNotEveryLaunch() {
        assertTrue(GemmaTextStoragePolicy.shouldSync("folder", false, null))
        assertTrue(GemmaTextStoragePolicy.shouldSync("new", true, "old"))
        assertFalse(GemmaTextStoragePolicy.shouldSync("folder", true, "folder"))
        assertFalse(GemmaTextStoragePolicy.shouldSync(null, false, null))
    }
    @Test fun localRestoreNeverStartsAnInternetDownload() {
        assertFalse(GemmaTextStoragePolicy.shouldDownload(false, false))
        assertFalse(GemmaTextStoragePolicy.shouldDownload(true, true))
        assertTrue(GemmaTextStoragePolicy.shouldDownload(true, false))
        assertFalse(GemmaTextStoragePolicy.shouldDownload(true, false, com.example.novaaiagent.platform.localai.ModelRestoreResult.RESTORED))
        assertFalse(GemmaTextStoragePolicy.shouldDownload(true, false, com.example.novaaiagent.platform.localai.ModelRestoreResult.INVALID_OR_UNAVAILABLE))
    }
}

class NovaDownloadFolderTest {
    @Test fun folderNamesAreStableAndPathCheckRejectsSibling() {
        val policy = com.example.novaaiagent.platform.localai.NovaDownloadFolder
        assertEquals("NOVA AGENT DOWNLOAD", policy.NAME)
        assertEquals("Agents", policy.AGENTS)
        assertEquals("Translation", policy.TRANSLATION)
        val root = java.io.File("/storage/emulated/0/NOVA AGENT DOWNLOAD")
        assertTrue(policy.contained(root, java.io.File(root, "Agents/model.task")))
        assertFalse(policy.contained(root, java.io.File(root, "../other/model.task")))
        assertFalse(policy.contained(root, java.io.File(root.path + "-other/model.task")))
    }
}

class IndependentTranslatorProbeTest {
    @Test fun proNeverUsesMlKitOnFailure() = runTest {
        val policy = com.example.novaaiagent.core.ai.BridgeProbePolicy
        val engine = policy.selectedEngine("pro", false)
        assertEquals(com.example.novaaiagent.core.ai.BridgeProbeEngine.TRANSLATE_GEMMA, engine)
        val result = policy.runSelected(engine, advanced = {
            com.example.novaaiagent.core.ai.BridgeProbeResult(
                com.example.novaaiagent.core.ai.BridgeProbeStatus.ERROR, diagnosticCode = "LOW_MEMORY")
        }, lightweight = { error("Must never fall back during an explicit test") })
        assertEquals(engine, result.engine)
        assertEquals("LOW_MEMORY", result.diagnosticCode)
    }
    @Test fun fastNeverLoadsProfessionalAndAutoSelectsVerifiedPack() = runTest {
        val policy = com.example.novaaiagent.core.ai.BridgeProbePolicy
        val fast = policy.selectedEngine("fast", true)
        assertEquals(com.example.novaaiagent.core.ai.BridgeProbeEngine.ML_KIT, fast)
        val result = policy.runSelected(fast, advanced = { error("Must not load professional") },
            lightweight = { com.example.novaaiagent.core.ai.BridgeProbeResult(com.example.novaaiagent.core.ai.BridgeProbeStatus.PASSED) })
        assertEquals(fast, result.engine)
        assertEquals(com.example.novaaiagent.core.ai.BridgeProbeEngine.TRANSLATE_GEMMA, policy.selectedEngine("auto", true))
        assertEquals(com.example.novaaiagent.core.ai.BridgeProbeEngine.ML_KIT, policy.selectedEngine("auto", false))
    }
}

class TranslatorProbeFeedbackTest {
    @Test fun lowMemoryFeedbackNamesActualEngineAndAvailableRam() {
        val result = com.example.novaaiagent.core.ai.BridgeProbeResult(
            com.example.novaaiagent.core.ai.BridgeProbeStatus.ERROR,
            engine = com.example.novaaiagent.core.ai.BridgeProbeEngine.TRANSLATE_GEMMA,
            diagnosticCode = "LOW_MEMORY", availableMemoryMb = 3500)
        val message = com.example.novaaiagent.core.ai.BridgeProbePolicy.feedback(result, true)
        assertTrue(message.contains("TranslateGemma"))
        assertTrue(message.contains("3500 / 6000 MB"))
        assertTrue(message.contains("رم آزاد ناکافی"))
        assertFalse(message.contains("ML Kit"))
    }
}
