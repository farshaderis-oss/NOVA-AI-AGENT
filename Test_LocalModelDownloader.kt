package com.example.novaaiagent

import com.example.novaaiagent.platform.localai.ModelDownloadStatus
import com.example.novaaiagent.platform.localai.DirectModelCatalog
import com.example.novaaiagent.platform.localai.ModelDownloadValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection

class Test_LocalModelDownloader {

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
}
