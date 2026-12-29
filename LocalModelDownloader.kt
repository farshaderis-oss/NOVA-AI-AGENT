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
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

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

    fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
    }
}

class LocalModelDownloader(context: Context) {
    private val appContext = context.applicationContext
    val modelsDir: File = File(appContext.filesDir, "local_models").apply { mkdirs() }

    private val _state = MutableStateFlow(ModelDownloadState())
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var activePartFile: File? = null

    fun availableStorageBytes(): Long {
        return try {
            val stat = StatFs(modelsDir.absolutePath)
            stat.availableBytes
        } catch (_: Throwable) {
            0L
        }
    }

    fun cancel() {
        activeJob?.cancel()
        activePartFile?.let { part ->
            runCatching { if (part.exists()) part.delete() }
        }
        activePartFile = null
        val current = _state.value
        if (current.status == ModelDownloadStatus.DOWNLOADING || current.status == ModelDownloadStatus.VERIFYING) {
            _state.value = current.copy(
                status = ModelDownloadStatus.CANCELLED,
                messageFa = "دانلود مدل لغو شد."
            )
        }
    }

    suspend fun downloadModel(
        modelId: String,
        downloadUrl: String,
        fileName: String,
        expectedSizeBytes: Long = 0L,
        expectedSha256: String? = null,
        authToken: String? = null,
        onCompleted: (suspend (File) -> Unit)? = null
    ): ModelDownloadState = withContext(Dispatchers.IO) {
        val directUrl = ModelDownloadValidator.toDirectResolveUrl(downloadUrl)
        if (!ModelDownloadValidator.isValidDownloadUrl(directUrl)) {
            val failed = ModelDownloadState(
                modelId = modelId,
                status = ModelDownloadStatus.FAILED,
                messageFa = "نشانی دانلود مدل معتبر نیست (فقط HTTPS پشتیبانی می‌شود).",
                errorCode = "INVALID_URL"
            )
            _state.value = failed
            return@withContext failed
        }

        if (!modelsDir.exists()) {
            modelsDir.mkdirs()
        }

        val available = availableStorageBytes()
        if (!ModelDownloadValidator.hasSufficientStorage(available, expectedSizeBytes)) {
            val failed = ModelDownloadState(
                modelId = modelId,
                status = ModelDownloadStatus.FAILED,
                messageFa = "فضای ذخیره‌سازی گوشی برای دانلود این مدل کافی نیست.",
                errorCode = "INSUFFICIENT_STORAGE"
            )
            _state.value = failed
            return@withContext failed
        }

        val safeName = ModelDownloadValidator.sanitizeFileName(fileName)
        val targetFile = File(modelsDir, safeName)
        val partFile = File(modelsDir, "$safeName.part")
        activePartFile = partFile
        activeJob = currentCoroutineContext()[Job]

        var connection: HttpURLConnection? = null
        try {
            if (partFile.exists()) {
                runCatching { partFile.delete() }
            }

            _state.value = ModelDownloadState(
                modelId = modelId,
                status = ModelDownloadStatus.DOWNLOADING,
                downloadedBytes = 0L,
                totalBytes = expectedSizeBytes.takeIf { it > 0L } ?: -1L,
                progressPercent = 0,
                messageFa = "در حال اتصال و دانلود مدل..."
            )

            connection = (URL(directUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/octet-stream,*/*")
                if (!authToken.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${authToken.trim()}")
                }
            }

            val responseCode = connection.responseCode
            val httpStatus = ModelDownloadValidator.classifyHttpStatus(responseCode)
            if (httpStatus == ModelDownloadStatus.AUTH_REQUIRED) {
                val authState = ModelDownloadState(
                    modelId = modelId,
                    status = ModelDownloadStatus.AUTH_REQUIRED,
                    messageFa = "این مدل در Hugging Face نیازمند توکن دسترسی است (HTTP $responseCode). توکن شخصی خود را وارد کنید.",
                    errorCode = "HTTP_$responseCode"
                )
                _state.value = authState
                return@withContext authState
            }
            if (httpStatus != ModelDownloadStatus.DOWNLOADING) {
                val failedState = ModelDownloadState(
                    modelId = modelId,
                    status = ModelDownloadStatus.FAILED,
                    messageFa = "دانلود ناموفق بود (HTTP $responseCode).",
                    errorCode = "HTTP_$responseCode"
                )
                _state.value = failedState
                return@withContext failedState
            }

            val serverTotal = connection.contentLengthLong.takeIf { it > 0L }
                ?: expectedSizeBytes.takeIf { it > 0L }
                ?: -1L

            var downloaded = 0L
            var lastEmitTime = 0L
            val buffer = ByteArray(64 * 1024)

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= 250L) {
                            lastEmitTime = now
                            _state.value = ModelDownloadState(
                                modelId = modelId,
                                status = ModelDownloadStatus.DOWNLOADING,
                                downloadedBytes = downloaded,
                                totalBytes = serverTotal,
                                progressPercent = ModelDownloadValidator.computePercent(downloaded, serverTotal),
                                messageFa = "در حال دانلود مدل..."
                            )
                        }
                    }
                    output.flush()
                }
            }

            currentCoroutineContext().ensureActive()

            if (!expectedSha256.isNullOrBlank()) {
                _state.value = ModelDownloadState(
                    modelId = modelId,
                    status = ModelDownloadStatus.VERIFYING,
                    downloadedBytes = downloaded,
                    totalBytes = serverTotal,
                    progressPercent = 100,
                    messageFa = "در حال بررسی سلامت فایل مدل..."
                )
                val actualHash = ModelDownloadValidator.sha256File(partFile)
                if (!actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                    runCatching { partFile.delete() }
                    val failed = ModelDownloadState(
                        modelId = modelId,
                        status = ModelDownloadStatus.FAILED,
                        downloadedBytes = downloaded,
                        totalBytes = serverTotal,
                        messageFa = "عدم تطابق SHA-256 فایل دانلودشده.",
                        errorCode = "CHECKSUM_MISMATCH"
                    )
                    _state.value = failed
                    return@withContext failed
                }
            }

            if (targetFile.exists()) {
                runCatching { targetFile.delete() }
            }
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                runCatching { partFile.delete() }
            }

            onCompleted?.invoke(targetFile)

            val ready = ModelDownloadState(
                modelId = modelId,
                status = ModelDownloadStatus.READY,
                downloadedBytes = downloaded,
                totalBytes = serverTotal.takeIf { it > 0L } ?: downloaded,
                progressPercent = 100,
                filePath = targetFile.absolutePath,
                messageFa = "مدل دانلود و برای استفادهٔ آفلاین ثبت شد."
            )
            _state.value = ready
            ready
        } catch (ce: CancellationException) {
            runCatching { if (partFile.exists()) partFile.delete() }
            val cancelled = ModelDownloadState(
                modelId = modelId,
                status = ModelDownloadStatus.CANCELLED,
                messageFa = "دانلود مدل لغو شد."
            )
            _state.value = cancelled
            throw ce
        } catch (t: Throwable) {
            runCatching { if (partFile.exists()) partFile.delete() }
            val failed = ModelDownloadState(
                modelId = modelId,
                status = ModelDownloadStatus.FAILED,
                messageFa = "خطا در دانلود مدل: ${t.message ?: "نامشخص"}",
                errorCode = "IO_ERROR"
            )
            _state.value = failed
            failed
        } finally {
            runCatching { connection?.disconnect() }
            activePartFile = null
            activeJob = null
        }
    }
}
