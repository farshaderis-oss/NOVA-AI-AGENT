package com.example.novaaiagent.platform.localai

import android.content.Context
import android.os.StatFs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

// Public, versioned-by-SHA MediaPipe bundles from the LiteRT Community publisher.
// Sizes and SHA-256 values are taken from the publisher's LFS pointers.
data class DirectModelSpec(
    val id: String,
    val name: String,
    val parameters: String,
    val sizeLabel: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val sha256: String
)

object DirectModelCatalog {
    private const val HOST = "https://huggingface.co/litert-community/"
    const val RECOMMENDED_ID = "qwen25-05b-mediapipe"
    val models = listOf(
        DirectModelSpec(
            RECOMMENDED_ID, "Qwen 2.5 0.5B Instruct", "0.5B", "547 MB",
            "Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            HOST + "Qwen2.5-0.5B-Instruct/resolve/main/Qwen2.5-0.5B-Instruct_multi-prefill-seq_q8_ekv1280.task",
            546660344L, "e608953f169aeb1bd7b9155fec2559825e08453fc209b84eda3a781ed0452fd2"
        ),
        DirectModelSpec(
            "qwen25-15b-mediapipe", "Qwen 2.5 1.5B Instruct (MediaPipe)", "1.5B", "1.57 GB",
            "Qwen2.5-1.5B-Instruct_seq128_q8_ekv1280.task",
            HOST + "Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_seq128_q8_ekv1280.task",
            1567364648L, "8771564e61c908c2199bcaa28b0ff9c5f55afb2ae73fbe263142a067113968df"
        )
    )
    fun find(id: String): DirectModelSpec? = models.firstOrNull { it.id == id }
}

enum class ModelDownloadStatus {
    IDLE,
    DOWNLOADING,
    VERIFYING,
    READY,
    FAILED,
    AUTH_REQUIRED,
    CANCELLED
}

data class ModelDownloadState(
    val modelId: String = "",
    val status: ModelDownloadStatus = ModelDownloadStatus.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val progressPercent: Int = 0,
    val filePath: String? = null,
    val messageFa: String? = null,
    val errorCode: String? = null
)

object ModelDownloadValidator {
    const val MIN_HEADROOM_BYTES: Long = 128L * 1024L * 1024L
    const val DEFAULT_GEMMA3_MODEL_ID: String = "gemma3-1b-it-mediapipe"
    const val DEFAULT_GEMMA3_FILENAME: String = "gemma3-1b-it-int4.task"
    private const val HTTPS_SCHEME: String = "https:" + "//"

    fun isValidDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith(HTTPS_SCHEME, ignoreCase = true)) return false
        if (trimmed.any { it.isWhitespace() || it.code < 32 }) return false
        val afterScheme = trimmed.substring(HTTPS_SCHEME.length)
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return host.isNotBlank() && host.contains('.')
    }

    fun toDirectResolveUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.contains("huggingface.co/") && trimmed.contains("/blob/main/")) {
            trimmed.replace("/blob/main/", "/resolve/main/")
        } else {
            trimmed
        }
    }

    fun hasSufficientStorage(
        availableBytes: Long,
        requiredBytes: Long,
        headroomBytes: Long = MIN_HEADROOM_BYTES
    ): Boolean {
        if (availableBytes <= 0L) return false
        val safeRequired = requiredBytes.coerceAtLeast(0L)
        val safeHeadroom = headroomBytes.coerceAtLeast(0L)
        return availableBytes >= safeRequired + safeHeadroom
    }

    fun computePercent(downloadedBytes: Long, totalBytes: Long): Int {
        if (totalBytes <= 0L || downloadedBytes <= 0L) return 0
        val pct = ((downloadedBytes.toDouble() / totalBytes.toDouble()) * 100.0).toInt()
        return pct.coerceIn(0, 100)
    }

    fun classifyHttpStatus(httpCode: Int): ModelDownloadStatus {
        return when (httpCode) {
            HttpURLConnection.HTTP_OK,
            HttpURLConnection.HTTP_PARTIAL -> ModelDownloadStatus.DOWNLOADING
            HttpURLConnection.HTTP_UNAUTHORIZED,
            HttpURLConnection.HTTP_FORBIDDEN -> ModelDownloadStatus.AUTH_REQUIRED
            else -> ModelDownloadStatus.FAILED
        }
    }

    fun sanitizeFileName(rawName: String, fallback: String = DEFAULT_GEMMA3_FILENAME): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\')
            .replace("..", "")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
        return if (base.isBlank()) fallback else base
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { String.format(Locale.US, "%02x", it) }
    }

    fun sha256File(file: File, checkCancelled: () -> Unit = {}): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                checkCancelled()
                val read = input.read(buffer)
                if (read <= 0) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
    }
}

// A range response must identify the exact requested offset and the pinned model size.
internal data class ModelContentRange(val start: Long, val end: Long, val total: Long) {
    val length: Long get() = end - start + 1L

    companion object {
        fun parse(header: String?, offset: Long, expectedSize: Long): ModelContentRange? {
            val match = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)")
                .matchEntire(header.orEmpty().trim()) ?: return null
            val start = match.groupValues[1].toLongOrNull() ?: return null
            val end = match.groupValues[2].toLongOrNull() ?: return null
            val total = match.groupValues[3].toLongOrNull() ?: return null
            if (start != offset || start <= 0L || end < start || end >= total ||
                total != expectedSize) return null
            return ModelContentRange(start, end, total)
        }
    }
}

class LocalModelDownloader internal constructor(
    val modelsDir: File,
    private val storageBytes: () -> Long,
    private val openConnection: (String) -> HttpURLConnection = {
        URL(it).openConnection() as HttpURLConnection
    }
) {
    constructor(context: Context) : this(
        File(context.applicationContext.filesDir, "local_models").apply { mkdirs() },
        { StatFs(File(context.applicationContext.filesDir, "local_models").absolutePath).availableBytes }
    )

    private val _state = MutableStateFlow(ModelDownloadState())
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    // Only sizes of incomplete, checksum-protected catalog files are restored.
    // The file itself is the durable source of truth, so process death needs no callback.
    private val _partialDownloads = MutableStateFlow(readPartialDownloads())
    val partialDownloads: StateFlow<Map<String, Long>> = _partialDownloads.asStateFlow()

    private fun readPartialDownloads(): Map<String, Long> =
        DirectModelCatalog.models.mapNotNull { spec ->
            val part = File(modelsDir, "${spec.fileName}.part")
            val bytes = part.length()
            if (!File(modelsDir, spec.fileName).exists() && bytes in 1L..spec.sizeBytes)
                spec.id to bytes
            else null
        }.toMap()

    private val downloadMutex = Mutex()
    @Volatile
    private var activeJob: Job? = null

    fun availableStorageBytes(): Long =
        runCatching { storageBytes() }.getOrDefault(0L)

    // Cancelling pauses the transfer; it must never delete downloaded bytes.
    fun cancel() { activeJob?.cancel() }

    suspend fun downloadModel(
        modelId: String,
        downloadUrl: String,
        fileName: String,
        expectedSizeBytes: Long = 0L,
        expectedSha256: String? = null,
        authToken: String? = null,
        onCompleted: (suspend (File) -> Unit)? = null
    ): ModelDownloadState = withContext(Dispatchers.IO) {
        if (!downloadMutex.tryLock()) return@withContext ModelDownloadState(
            modelId = modelId, status = ModelDownloadStatus.FAILED,
            messageFa = "دانلود دیگری در حال اجرا است.", errorCode = "DOWNLOAD_BUSY"
        )
        activeJob = currentCoroutineContext()[Job]
        val coroutineContext = currentCoroutineContext()
        val directUrl = ModelDownloadValidator.toDirectResolveUrl(downloadUrl)
        val safeName = ModelDownloadValidator.sanitizeFileName(fileName)
        val targetFile = File(modelsDir, safeName)
        val partFile = File(modelsDir, "$safeName.part")
        // Resuming without a pinned size AND SHA-256 could combine two versions of a file.
        val resumable = expectedSizeBytes > 0L && expectedSha256.orEmpty().trim().matches(Regex("[a-fA-F0-9]{64}"))
        var total = expectedSizeBytes.takeIf { it > 0L } ?: -1L
        var downloaded = 0L
        var connection: HttpURLConnection? = null

        fun publish(status: ModelDownloadStatus, message: String, error: String? = null,
                    filePath: String? = null): ModelDownloadState =
            ModelDownloadState(
                modelId = modelId, status = status, downloadedBytes = downloaded,
                totalBytes = total, progressPercent = ModelDownloadValidator.computePercent(downloaded, total),
                filePath = filePath, messageFa = message, errorCode = error
            ).also { _state.value = it }

        fun fail(message: String, code: String): ModelDownloadState =
            publish(ModelDownloadStatus.FAILED, message, code)

        try {
            if (!ModelDownloadValidator.isValidDownloadUrl(directUrl)) {
                return@withContext fail("نشانی دانلود مدل معتبر نیست (فقط HTTPS پشتیبانی می‌شود).", "INVALID_URL")
            }
            if (!modelsDir.exists() && !modelsDir.mkdirs())
                return@withContext fail("ساخت پوشهٔ مدل‌ها ناموفق بود.", "STORAGE_ERROR")
            if (targetFile.exists())
                return@withContext fail("فایل مدل از قبل وجود دارد.", "MODEL_EXISTS")

            downloaded = partFile.length()
            if (downloaded > 0L && (!resumable || downloaded > expectedSizeBytes)) {
                if (!partFile.delete())
                    return@withContext fail("پاک‌سازی فایل موقت نامعتبر ناموفق بود.", "STORAGE_ERROR")
                downloaded = 0L
            }
            val offset = downloaded
            publish(ModelDownloadStatus.DOWNLOADING, if (offset > 0L) "در حال ادامهٔ دانلود مدل..." else "در حال اتصال و دانلود مدل...")

            // A fully written part may survive a stop during verification; verify it without fetching again.
            if (!(resumable && offset == expectedSizeBytes)) {
                if (!ModelDownloadValidator.hasSufficientStorage(availableStorageBytes(), (expectedSizeBytes - offset).coerceAtLeast(0L)))
                    return@withContext fail("فضای ذخیره‌سازی گوشی برای ادامهٔ دانلود کافی نیست.", "INSUFFICIENT_STORAGE")

                val response = openConnection(directUrl).apply {
                    // In production the validated source is always HTTPS.
                    requestMethod = "GET"
                    connectTimeout = 20_000
                    readTimeout = 30_000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/octet-stream,*/*")
                    setRequestProperty("Accept-Encoding", "identity")
                    if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
                    if (!authToken.isNullOrBlank()) {
                        setRequestProperty("Authorization", "Bearer ${authToken.trim()}")
                    }
                }
                connection = response
                val responseCode = response.responseCode
                coroutineContext.ensureActive()
                val httpStatus = ModelDownloadValidator.classifyHttpStatus(responseCode)
                if (httpStatus == ModelDownloadStatus.AUTH_REQUIRED)
                    return@withContext publish(httpStatus, "این مدل در Hugging Face نیازمند توکن دسترسی است (HTTP $responseCode).", "HTTP_$responseCode")
                if (httpStatus != ModelDownloadStatus.DOWNLOADING)
                    return@withContext fail("دانلود ناموفق بود (HTTP $responseCode). بخش دریافت‌شده حفظ شد.", "HTTP_$responseCode")
                val encoding = response.contentEncoding
                if (!encoding.isNullOrBlank() && !encoding.equals("identity", ignoreCase = true))
                    return@withContext fail("نوع فشرده‌سازی پاسخ برای ادامهٔ دانلود معتبر نیست.", "INVALID_ENCODING")

                val contentLength = response.contentLengthLong
                val append: Boolean
                val responseBytes: Long
                if (responseCode == HttpURLConnection.HTTP_PARTIAL) {
                    val range = ModelContentRange.parse(response.getHeaderField("Content-Range"), offset, expectedSizeBytes)
                        ?: return@withContext fail("بازهٔ دریافتی با ادامهٔ دانلود تطابق ندارد. بخش ذخیره‌شده حفظ شد.", "INVALID_RANGE")
                    if (!resumable || (contentLength >= 0L && contentLength != range.length))
                        return@withContext fail("حجم بازهٔ دریافتی نامعتبر است.", "INVALID_RANGE")
                    append = true
                    total = range.total
                    responseBytes = range.length
                } else {
                    if (expectedSizeBytes > 0L && contentLength >= 0L && contentLength != expectedSizeBytes)
                        return@withContext fail("حجم اعلام‌شدهٔ فایل با مدل تطابق ندارد.", "SIZE_MISMATCH")
                    // HTTP 200 on a Range request means the server ignored Range.
                    // Never overwrite our saved bytes in this situation or append a full file.
                    if (offset > 0L)
                        return@withContext fail("سرور ادامهٔ دانلود را نپذیرفت؛ بخش ذخیره‌شده حفظ شد. دوباره تلاش کنید.", "RESUME_NOT_SUPPORTED")
                    append = false
                    total = expectedSizeBytes.takeIf { it > 0L } ?: contentLength
                    responseBytes = total
                }

                var received = 0L
                var lastEmitTime = 0L
                val buffer = ByteArray(64 * 1024)
                response.inputStream.use { input ->
                    FileOutputStream(partFile, append).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            coroutineContext.ensureActive()
                            if (responseBytes >= 0L && read.toLong() > responseBytes - received)
                                throw java.io.IOException("Response exceeded declared size")
                            output.write(buffer, 0, read)
                            received += read
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 250L) {
                                lastEmitTime = now
                                publish(ModelDownloadStatus.DOWNLOADING, "در حال دانلود مدل...")
                            }
                        }
                        output.flush()
                    }
                }
                coroutineContext.ensureActive()
                if (received <= 0L || (responseBytes >= 0L && received != responseBytes) ||
                    (total > 0L && downloaded != total))
                    return@withContext fail("دانلود ناقص ماند؛ بخش دریافت‌شده برای ادامه حفظ شد.", "INCOMPLETE_DOWNLOAD")
            }

            coroutineContext.ensureActive()
            if (downloaded <= 0L || partFile.length() != downloaded ||
                (expectedSizeBytes > 0L && downloaded != expectedSizeBytes))
                return@withContext fail("حجم فایل دریافت‌شده نامعتبر است.", "SIZE_MISMATCH")

            if (!expectedSha256.isNullOrBlank()) {
                publish(ModelDownloadStatus.VERIFYING, "در حال بررسی سلامت فایل مدل...")
                val actualHash = ModelDownloadValidator.sha256File(partFile) { coroutineContext.ensureActive() }
                if (!actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                    // This is the one case where the complete file cannot be reused.
                    if (!partFile.delete())
                        return@withContext fail("فایل نامعتبر قابل حذف نیست.", "STORAGE_ERROR")
                    downloaded = 0L
                    return@withContext fail("عدم تطابق SHA-256؛ فایل نامعتبر حذف شد و باید دوباره دانلود شود.", "CHECKSUM_MISMATCH")
                }
            }

            coroutineContext.ensureActive()
            if (targetFile.exists() || !partFile.renameTo(targetFile))
                throw java.io.IOException("Model already exists or could not be finalized")
            onCompleted?.invoke(targetFile)
            total = downloaded
            publish(ModelDownloadStatus.READY, "مدل دانلود و برای استفادهٔ آفلاین ثبت شد.", filePath = targetFile.absolutePath)
        } catch (ce: CancellationException) {
            downloaded = partFile.length()
            publish(ModelDownloadStatus.CANCELLED, "دانلود متوقف شد؛ بخش دریافت‌شده برای ادامه محفوظ است.")
            throw ce
        } catch (_: Exception) {
            downloaded = partFile.length()
            fail("دانلود قطع شد؛ بخش دریافت‌شده برای ادامه حفظ شد.", "IO_ERROR")
        } finally {
            runCatching { connection?.disconnect() }
            _partialDownloads.value = readPartialDownloads()
            activeJob = null
            downloadMutex.unlock()
        }
    }
}
