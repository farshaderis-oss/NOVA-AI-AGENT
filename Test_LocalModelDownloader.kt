package com.example.novaaiagent

import com.example.novaaiagent.platform.localai.ModelDownloadStatus
import com.example.novaaiagent.platform.localai.DirectModelCatalog
import com.example.novaaiagent.platform.localai.ModelDownloadValidator
import com.example.novaaiagent.platform.localai.LocalModelDownloader
import com.example.novaaiagent.platform.localai.ModelContentRange
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.concurrent.TimeUnit
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection

class Test_LocalModelDownloader {

    @Test
    fun sharedStorageRecognizesModelsWithoutPromotingEveryFileToMediaPipe() {
        val policy = com.example.novaaiagent.platform.localai.SharedModelPolicy
        assertTrue(policy.isCandidate("model.GGUF"))
        assertTrue(policy.isCandidate("model.onnx"))
        assertFalse(policy.isMediaPipeCandidate("model.gguf"))
        assertTrue(policy.isMediaPipeCandidate("model.task"))
        assertFalse(policy.isCandidate("agent.apk"))
        assertFalse(policy.isCandidate("model.task.part"))
        assertEquals("model_name.task", policy.safeName("model name.task"))
        assertEquals(null, policy.safeName("../model.task"))
        assertEquals(null, policy.safeName("model.apk"))
    }

    @Test
    fun directCatalogUsesPinnedDigestsAndRealMediaPipeBundles() {
        val recommended = requireNotNull(DirectModelCatalog.find(DirectModelCatalog.RECOMMENDED_ID))
        assertEquals(546660344L, recommended.sizeBytes)
        assertEquals("e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2", recommended.sha256)
        assertEquals(2, DirectModelCatalog.models.map { it.id }.distinct().size)
        for (spec in DirectModelCatalog.models) {
            assertTrue(spec.downloadUrl.startsWith("https://huggingface.co/litert-community/"))
            assertTrue(spec.downloadUrl.endsWith("/resolve/main/" + spec.fileName))
            assertTrue(spec.fileName.endsWith(".task"))
            assertTrue(spec.sha256.matches(Regex("[a-f0-9]{64}")))
            assertTrue(spec.sizeBytes > 0)
        }
        assertEquals(null, DirectModelCatalog.find("gemma3-1b-it-mediapipe"))
    }

    @Test
    fun isValidDownloadUrl_acceptsHttpsOnly() {
        val httpsScheme = "https:" + "//"
        val httpScheme = "http:" + "//"
        val fileScheme = "file:" + "///"
        val hfHost = "huggingface" + ".co"
        val exHost = "example" + ".com"
        val httpsUrl = httpsScheme + hfHost + "/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task"
        val httpUrl = httpScheme + exHost + "/model.task"
        assertTrue(ModelDownloadValidator.isValidDownloadUrl(httpsUrl))
        assertFalse(ModelDownloadValidator.isValidDownloadUrl(httpUrl))
        assertFalse(ModelDownloadValidator.isValidDownloadUrl(fileScheme + "sdcard/model.task"))
        assertFalse(ModelDownloadValidator.isValidDownloadUrl(""))
        assertFalse(ModelDownloadValidator.isValidDownloadUrl(httpsScheme))
    }

    @Test
    fun toDirectResolveUrl_convertsHuggingFaceBlobToResolve() {
        val httpsScheme = "https:" + "//"
        val hfHost = "huggingface" + ".co"
        val blob = httpsScheme + hfHost + "/litert-community/Gemma3-1B-IT/blob/main/gemma3-1b-it-int4.task"
        val expected = httpsScheme + hfHost + "/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task"
        assertEquals(expected, ModelDownloadValidator.toDirectResolveUrl(blob))
    }

    @Test
    fun hasSufficientStorage_checksRequiredPlusHeadroom() {
        val fiveFiftyFiveMb = 555L * 1024L * 1024L
        val headroom = ModelDownloadValidator.MIN_HEADROOM_BYTES
        assertTrue(ModelDownloadValidator.hasSufficientStorage(fiveFiftyFiveMb + headroom, fiveFiftyFiveMb))
        assertFalse(ModelDownloadValidator.hasSufficientStorage(fiveFiftyFiveMb + headroom - 1L, fiveFiftyFiveMb))
        assertFalse(ModelDownloadValidator.hasSufficientStorage(0L, fiveFiftyFiveMb))
        assertFalse(ModelDownloadValidator.hasSufficientStorage(-100L, 0L))
    }

    @Test
    fun computePercent_clampsAndHandlesUnknownTotal() {
        assertEquals(0, ModelDownloadValidator.computePercent(0L, 100L))
        assertEquals(0, ModelDownloadValidator.computePercent(50L, -1L))
        assertEquals(50, ModelDownloadValidator.computePercent(50L, 100L))
        assertEquals(100, ModelDownloadValidator.computePercent(150L, 100L))
    }

    @Test
    fun classifyHttpStatus_mapsGatedAuthErrorsHonesty() {
        assertEquals(ModelDownloadStatus.DOWNLOADING, ModelDownloadValidator.classifyHttpStatus(HttpURLConnection.HTTP_OK))
        assertEquals(ModelDownloadStatus.DOWNLOADING, ModelDownloadValidator.classifyHttpStatus(HttpURLConnection.HTTP_PARTIAL))
        assertEquals(ModelDownloadStatus.AUTH_REQUIRED, ModelDownloadValidator.classifyHttpStatus(HttpURLConnection.HTTP_UNAUTHORIZED))
        assertEquals(ModelDownloadStatus.AUTH_REQUIRED, ModelDownloadValidator.classifyHttpStatus(HttpURLConnection.HTTP_FORBIDDEN))
        assertEquals(ModelDownloadStatus.FAILED, ModelDownloadValidator.classifyHttpStatus(HttpURLConnection.HTTP_NOT_FOUND))
        assertEquals(ModelDownloadStatus.FAILED, ModelDownloadValidator.classifyHttpStatus(HttpURLConnection.HTTP_INTERNAL_ERROR))
    }

    @Test
    fun sanitizeFileName_removesTraversalAndUnsafeChars() {
        assertEquals("gemma3-1b-it-int4.task", ModelDownloadValidator.sanitizeFileName("../../gemma3-1b-it-int4.task"))
        assertEquals("model_1_.task", ModelDownloadValidator.sanitizeFileName("dir/model(1).task"))
        assertEquals(ModelDownloadValidator.DEFAULT_GEMMA3_FILENAME, ModelDownloadValidator.sanitizeFileName("   "))
    }

    @Test
    fun sha256File_matchesKnownDigest() {
        val temp = File.createTempFile("nova_dl_test", ".task")
        try {
            val payload = "nova-gemma3-integrity-check".toByteArray(Charsets.UTF_8)
            temp.writeBytes(payload)
            assertEquals(
                ModelDownloadValidator.sha256Hex(payload),
                ModelDownloadValidator.sha256File(temp)
            )
        } finally {
            temp.delete()
        }
    }

    private val payload = "0123456789".toByteArray()
    private val digest = ModelDownloadValidator.sha256Hex(payload)
    private val modelUrl = "https://example.com/model.task"

    private fun downloader(dir: File, server: MockWebServer, freeBytes: Long = Long.MAX_VALUE) =
        LocalModelDownloader(dir, { freeBytes }) {
            server.url("/model.task").toUrl().openConnection() as HttpURLConnection
        }

    @Test
    fun restoresCatalogProgressAfterNewInstance() {
        val dir = Files.createTempDirectory("nova_restore").toFile()
        try {
            val spec = requireNotNull(DirectModelCatalog.find(DirectModelCatalog.RECOMMENDED_ID))
            File(dir, "${spec.fileName}.part").writeBytes(payload)
            val recreated = LocalModelDownloader(dir, { Long.MAX_VALUE })
            assertEquals(payload.size.toLong(), recreated.partialDownloads.value[spec.id])
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun resumeRequestsOnlyRemainingBytesAndVerifiesCombinedFile() = runBlocking {
        val dir = Files.createTempDirectory("nova_resume").toFile()
        val server = MockWebServer()
        try {
            server.start()
            File(dir, "model.task.part").writeBytes(payload.copyOfRange(0, 4))
            server.enqueue(MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes 4-9/10").setBody("456789"))
            // The remaining six bytes fit; the original ten do not.
            val recreated = downloader(dir, server, ModelDownloadValidator.MIN_HEADROOM_BYTES + 6L)
            val result = recreated.downloadModel("test", modelUrl, "model.task", 10L, digest)
            assertEquals(ModelDownloadStatus.READY, result.status)
            assertEquals("bytes=4-", server.takeRequest().getHeader("Range"))
            assertTrue(File(dir, "model.task").readBytes().contentEquals(payload))
            assertFalse(File(dir, "model.task.part").exists())
            assertEquals(100, result.progressPercent)
        } finally { server.shutdown(); dir.deleteRecursively() }
    }

    @Test
    fun interruptedNetworkDownloadPersistsBytesAndResumes() = runBlocking {
        val dir = Files.createTempDirectory("nova_network_stop").toFile()
        val server = MockWebServer()
        try {
            server.start()
            server.enqueue(MockResponse().setBody("0123456789")
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))
            val first = downloader(dir, server).downloadModel("test", modelUrl, "model.task", 10L, digest)
            assertEquals(ModelDownloadStatus.FAILED, first.status)
            val part = File(dir, "model.task.part")
            val offset = part.length().toInt()
            assertTrue(offset in 1..9)
            assertFalse(File(dir, "model.task").exists())
            server.enqueue(MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes $offset-9/10")
                .setBody(String(payload.copyOfRange(offset, 10), Charsets.UTF_8)))
            val resumed = downloader(dir, server).downloadModel("test", modelUrl, "model.task", 10L, digest)
            assertEquals(ModelDownloadStatus.READY, resumed.status)
            assertEquals(null, server.takeRequest().getHeader("Range"))
            assertEquals("bytes=$offset-", server.takeRequest().getHeader("Range"))
            assertTrue(File(dir, "model.task").readBytes().contentEquals(payload))
        } finally { server.shutdown(); dir.deleteRecursively() }
    }

    @Test
    fun manualPausePreservesDiskProgressForNextDownloader() = runBlocking {
        val dir = Files.createTempDirectory("nova_pause").toFile()
        val server = MockWebServer()
        try {
            server.start()
            val body = "0123456789".repeat(8192)
            val bytes = body.toByteArray()
            val expectedHash = ModelDownloadValidator.sha256Hex(bytes)
            server.enqueue(MockResponse().setBody(body).throttleBody(1024, 100, TimeUnit.MILLISECONDS))
            val first = downloader(dir, server)
            val part = File(dir, "model.task.part")
            val job = launch { first.downloadModel("test", modelUrl, "model.task", bytes.size.toLong(), expectedHash) }
            withTimeout(10_000L) {
                while (part.length() == 0L) delay(10L)
            }
            job.cancelAndJoin()
            assertEquals(ModelDownloadStatus.CANCELLED, first.state.value.status)
            val offset = part.length().toInt()
            assertTrue(offset in 1 until bytes.size)
            assertFalse(File(dir, "model.task").exists())
            server.enqueue(MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes $offset-${bytes.size - 1}/${bytes.size}")
                .setBody(body.substring(offset)))
            val resumed = downloader(dir, server).downloadModel("test", modelUrl, "model.task", bytes.size.toLong(), expectedHash)
            assertEquals(ModelDownloadStatus.READY, resumed.status)
            assertEquals(null, server.takeRequest().getHeader("Range"))
            assertEquals("bytes=$offset-", server.takeRequest().getHeader("Range"))
            assertTrue(File(dir, "model.task").readBytes().contentEquals(bytes))
        } finally { server.shutdown(); dir.deleteRecursively() }
    }

    @Test
    fun ignoredOrMismatchedRangeNeverDestroysPartialFile() = runBlocking {
        val dir = Files.createTempDirectory("nova_invalid_range").toFile()
        val server = MockWebServer()
        try {
            server.start()
            val part = File(dir, "model.task.part")
            val prefix = payload.copyOfRange(0, 4)
            part.writeBytes(prefix)
            server.enqueue(MockResponse().setBody("0123456789"))
            val ignored = downloader(dir, server).downloadModel("test", modelUrl, "model.task", 10L, digest)
            assertEquals("RESUME_NOT_SUPPORTED", ignored.errorCode)
            assertTrue(part.readBytes().contentEquals(prefix))
            server.enqueue(MockResponse().setResponseCode(206)
                .setHeader("Content-Range", "bytes 3-9/10").setBody("3456789"))
            val invalid = downloader(dir, server).downloadModel("test", modelUrl, "model.task", 10L, digest)
            assertEquals("INVALID_RANGE", invalid.errorCode)
            assertTrue(part.readBytes().contentEquals(prefix))
            assertFalse(File(dir, "model.task").exists())
        } finally { server.shutdown(); dir.deleteRecursively() }
    }

    @Test
    fun completePartialFileIsVerifiedWithoutNetwork() = runBlocking {
        val dir = Files.createTempDirectory("nova_verify").toFile()
        try {
            File(dir, "model.task.part").writeBytes(payload)
            val recreated = LocalModelDownloader(dir, { 0L }) { error("No network needed") }
            val result = recreated.downloadModel("test", modelUrl, "model.task", 10L, digest)
            assertEquals(ModelDownloadStatus.READY, result.status)
            assertTrue(File(dir, "model.task").readBytes().contentEquals(payload))
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun invalidChecksumCannotBecomeInstalledModel() = runBlocking {
        val dir = Files.createTempDirectory("nova_bad_checksum").toFile()
        try {
            val part = File(dir, "model.task.part")
            part.writeText("abcdefghij")
            val recreated = LocalModelDownloader(dir, { 0L }) { error("No network needed") }
            val result = recreated.downloadModel("test", modelUrl, "model.task", 10L, digest)
            assertEquals("CHECKSUM_MISMATCH", result.errorCode)
            assertFalse(part.exists())
            assertFalse(File(dir, "model.task").exists())
        } finally { dir.deleteRecursively() }
    }

    @Test
    fun newDownloadsUseAgentsAndLegacyPartialsKeepTheirBytes() {
        val root = Files.createTempDirectory("nova_agent_paths").toFile()
        try {
            val privateDir = File(root, "private").apply { mkdirs() }
            val agents = File(root, "Agents").apply { mkdirs() }
            val spec = requireNotNull(DirectModelCatalog.find(DirectModelCatalog.RECOMMENDED_ID))
            val downloader = LocalModelDownloader(privateDir, { Long.MAX_VALUE }, persistentDirectory = { agents })
            assertEquals(agents, downloader.downloadDirectory(spec.fileName, agents))
            val legacy = File(privateDir, "${spec.fileName}.part").apply { writeBytes(payload) }
            assertEquals(privateDir, downloader.downloadDirectory(spec.fileName, agents))
            assertTrue(legacy.readBytes().contentEquals(payload))
            val shared = File(agents, "${spec.fileName}.part").apply { writeBytes(payload.copyOfRange(0, 4)) }
            val recreated = LocalModelDownloader(privateDir, { Long.MAX_VALUE }, persistentDirectory = { agents })
            assertEquals(agents, recreated.downloadDirectory(spec.fileName, agents))
            assertEquals(4L, recreated.partialDownloads.value[spec.id])
            assertTrue(legacy.exists() && shared.exists())
        } finally { root.deleteRecursively() }
    }

    @Test
    fun verifiedPartialPublishesDirectlyInAgentsWithoutNetwork() = runBlocking {
        val root = Files.createTempDirectory("nova_agent_publish").toFile()
        try {
            val privateDir = File(root, "private").apply { mkdirs() }
            val agents = File(root, "Agents").apply { mkdirs() }
            File(agents, "model.task.part").writeBytes(payload)
            val downloader = LocalModelDownloader(privateDir, { 0L }, persistentDirectory = { agents }) { error("No network needed") }
            val result = downloader.downloadModel("test", modelUrl, "model.task", 10L, digest, destinationDirectory = agents)
            assertEquals(ModelDownloadStatus.READY, result.status)
            assertTrue(File(agents, "model.task").readBytes().contentEquals(payload))
            assertFalse(File(privateDir, "model.task").exists())
            assertFalse(File(root, "model.task").exists())
        } finally { root.deleteRecursively() }
    }

    @Test
    fun rangeValidationRejectsUnexpectedOffsetsAndSizes() {
        assertEquals(6L, ModelContentRange.parse("bytes 4-9/10", 4L, 10L)?.length)
        assertEquals(null, ModelContentRange.parse("bytes 0-9/10", 0L, 10L))
        assertEquals(null, ModelContentRange.parse("bytes 3-9/10", 4L, 10L))
        assertEquals(null, ModelContentRange.parse("bytes 4-9/11", 4L, 10L))
        assertEquals(null, ModelContentRange.parse("bytes 4-10/10", 4L, 10L))
        assertEquals(null, ModelContentRange.parse("bytes 4-9/*", 4L, 10L))
    }
    @Test
    fun translatorUsesDedicatedFolderAndOnlyDownloadsAfterConclusiveMiss() {
        val policy = com.example.novaaiagent.platform.localai.GemmaTextStoragePolicy
        val root = File("NOVA AGENT DOWNLOAD")
        assertEquals(File(File(File(root, "Translation"), "TranslateGemma"), policy.FILE_NAME), policy.targetAt(root))
        assertTrue(policy.matches(policy.ORIGINAL_NAME))
        assertTrue(policy.matches(policy.FILE_NAME))
        assertTrue(policy.shouldDownload(true, false, com.example.novaaiagent.platform.localai.ModelRestoreResult.NOT_FOUND))
        assertFalse(policy.shouldDownload(false, false, com.example.novaaiagent.platform.localai.ModelRestoreResult.NOT_FOUND))
        assertFalse(policy.shouldDownload(true, true, com.example.novaaiagent.platform.localai.ModelRestoreResult.NOT_FOUND))
        assertFalse(policy.shouldDownload(true, false, com.example.novaaiagent.platform.localai.ModelRestoreResult.RESTORED))
        assertFalse(policy.shouldDownload(true, false, com.example.novaaiagent.platform.localai.ModelRestoreResult.INVALID_OR_UNAVAILABLE))
    }


    @Test
    fun translatorDownloadRejectsMissingAndEmptyBody() {
        val policy = com.example.novaaiagent.platform.localai.GemmaTextStoragePolicy
        val type = "application/octet-stream".toMediaType()
        for (body in listOf(null, ByteArray(0).toResponseBody(type))) {
            try {
                policy.requireDownloadBody(body)
                org.junit.Assert.fail("Empty or missing body should fail")
            } catch (_: java.io.IOException) {
                // No stream is returned to a writer; the partial file is untouched.
            } finally {
                body?.close()
            }
        }
        byteArrayOf(1, 2, 3).toResponseBody(type).use { body ->
            org.junit.Assert.assertSame(body, policy.requireDownloadBody(body))
        }
    }

    @Test
    fun translatorMemoryAndFallbackStatusAreExplicit() {
        val policy = com.example.novaaiagent.platform.localai.GemmaTextPolicy
        val reason = com.example.novaaiagent.platform.localai.GemmaTextUnavailable.LOW_MEMORY
        assertEquals(reason, policy.rejection("pro", "translate this", 4_000_000_000L))
        assertEquals(reason, policy.rejection("pro", "translate this", 7_000_000_000L, lowMemory = true))
        assertEquals(null, policy.rejection("pro", "translate this", 6_000_000_000L))
        assertTrue(reason.status(true).contains("ML Kit"))
        assertFalse(reason.status(false).contains("استفاده از ML Kit"))
        assertEquals(com.example.novaaiagent.platform.localai.GemmaTextUnavailable.TEXT_POLICY,
            policy.rejection("pro", "<text>", 7_000_000_000L))
    }

    @Test
    fun storageScopeRejectsOutsideFilesAndSymlinkAliases() {
        val policy = com.example.novaaiagent.platform.localai.ModelFileAccessPolicy
        val root = Files.createTempDirectory("nova-scope-test").toFile()
        try {
            val owned = File(root, "owned").apply { mkdir() }
            val shared = File(root, "shared").apply { mkdir() }
            val candidate = File(owned, "model.task").apply { writeText("fixture") }
            val outside = File(root, "outside.task").apply { writeText("outside fixture") }
            val nested = File(File(shared, "Agents").apply { mkdir() }, "local.task").apply { writeText("fixture") }
            assertEquals(candidate.canonicalFile, policy.allowedFile(owned, candidate, false))
            assertEquals(null, policy.allowedFile(owned, outside, true))
            assertEquals(null, policy.allowedFile(shared, nested, false))
            assertEquals(nested.canonicalFile, policy.allowedFile(shared, nested, true))
            val alias = File(owned, "alias.task")
            Files.createSymbolicLink(alias.toPath(), outside.toPath())
            assertEquals(null, policy.allowedFile(owned, alias, true))
            assertEquals(null, policy.allowedFile(owned, File(owned, "../outside.task"), true))
        } finally { root.deleteRecursively() }
    }

    @Test
    fun modelFormatClassificationAndDiagnosticCategoriesNeverClaimUnsupportedRuntime() {
        val p = com.example.novaaiagent.platform.localai.SharedModelPolicy
        assertTrue(p.isMediaPipeCandidate("MODEL.TASK"))
        assertFalse(p.isMediaPipeCandidate("unverified.litertlm"))
        assertEquals(com.example.novaaiagent.platform.localai.LocalModelFormat.DEDICATED_TRANSLATOR,
            p.format(com.example.novaaiagent.platform.localai.GemmaTextStoragePolicy.FILE_NAME))
        assertEquals(com.example.novaaiagent.platform.localai.LocalModelFormat.EXTERNAL_RUNTIME, p.format("unverified.litertlm"))
        val kind = com.example.novaaiagent.platform.localai.LocalFailurePolicy.kind(java.io.IOException("private test data"))
        assertEquals("IO", kind.name)
        assertFalse(kind.name.contains("private test data"))
    }
}
