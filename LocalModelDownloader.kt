package com.example.novaaiagent.platform.localai

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.app.Service
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.novaaiagent.NovaApp
import com.example.novaaiagent.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
    private val persistentDirectory: () -> File? = { null },
    private val openConnection: (String) -> HttpURLConnection = {
        URL(it).openConnection() as HttpURLConnection
    }
) {
    constructor(context: Context) : this(
        File(context.applicationContext.filesDir, "local_models").apply { mkdirs() },
        { StatFs(File(context.applicationContext.filesDir, "local_models").absolutePath).availableBytes },
        persistentDirectory = {
            if (NovaDownloadFolder.hasAccess(context.applicationContext))
                kotlin.runCatching { File(NovaDownloadFolder.prepare(context.applicationContext), NovaDownloadFolder.AGENTS) }.getOrNull()
            else null
        }
    )

    private val _state = MutableStateFlow(ModelDownloadState())
    val state: StateFlow<ModelDownloadState> = _state.asStateFlow()

    // Only sizes of incomplete, checksum-protected catalog files are restored.
    // The file itself is the durable source of truth, so process death needs no callback.
    private val _partialDownloads = MutableStateFlow(readPartialDownloads())
    val partialDownloads: StateFlow<Map<String, Long>> = _partialDownloads.asStateFlow()

    private fun readPartialDownloads(): Map<String, Long> =
        DirectModelCatalog.models.mapNotNull { spec ->
            val directory = downloadDirectory(spec.fileName, persistentDirectory())
            val part = File(directory, "${spec.fileName}.part")
            val bytes = part.length()
            if (!File(directory, spec.fileName).exists() && bytes in 1L..spec.sizeBytes)
                spec.id to bytes
            else null
        }.toMap()

    // Existing partials stay where they were created; new downloads use Agents.
    internal fun downloadDirectory(fileName: String, preferred: File?): File {
        if (preferred == null) return modelsDir
        val oldPart = File(modelsDir, "$fileName.part")
        val newPart = File(preferred, "$fileName.part")
        return if (!newPart.exists() && oldPart.isFile) modelsDir else preferred
    }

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
        destinationDirectory: File? = null,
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
        val directory = downloadDirectory(safeName, destinationDirectory)
        val targetFile = File(directory, safeName)
        val partFile = File(directory, "$safeName.part")
        // Resuming without a pinned size AND SHA-256 could combine two versions of a file.
        val resumable = expectedSizeBytes > 0L && expectedSha256.orEmpty().trim().matches(Regex("[a-fA-F0-9]{64}"))
        var total = expectedSizeBytes.takeIf { it > 0L } ?: -1L
        var downloaded = 0L
        var connection: HttpURLConnection? = null
        var disconnectJob: Job? = null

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
            if ((!directory.exists() && !directory.mkdirs()) || !directory.isDirectory ||
                targetFile.canonicalFile != File(directory.canonicalFile, targetFile.name) ||
                partFile.canonicalFile != File(directory.canonicalFile, partFile.name))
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
                if (!ModelDownloadValidator.hasSufficientStorage(if (directory == modelsDir) availableStorageBytes() else directory.usableSpace, (expectedSizeBytes - offset).coerceAtLeast(0L)))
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
                coroutineContext.ensureActive()
                disconnectJob = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) {
                    try { kotlinx.coroutines.awaitCancellation() }
                    finally { runCatching { response.disconnect() } }
                }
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
        } catch (error: Exception) {
            downloaded = partFile.length()
            if (coroutineContext[Job]?.isCancelled == true) {
                publish(ModelDownloadStatus.CANCELLED, "دانلود متوقف شد؛ بخش دریافت‌شده برای ادامه محفوظ است.")
                coroutineContext.ensureActive()
            }
            fail("دانلود قطع شد؛ بخش دریافت‌شده برای ادامه حفظ شد.", "IO_ERROR")
        } finally {
            disconnectJob?.cancel() ?: runCatching { connection?.disconnect() }
            _partialDownloads.value = readPartialDownloads()
            activeJob = null
            downloadMutex.unlock()
        }
    }
}


/** Application-scoped download state survives navigation and Activity recreation. */
class NovaDownloadCoordinator(context: Context) {
    private val appContext = context.applicationContext
    internal val mutableModelRunning = MutableStateFlow(false)
    internal val mutableBridgeRunning = MutableStateFlow(false)
    internal val mutableError = MutableStateFlow<String?>(null)
    val modelRunning = mutableModelRunning.asStateFlow()
    val bridgeRunning = mutableBridgeRunning.asStateFlow()
    val error = mutableError.asStateFlow()

    fun startModel(id: String, automatic: Boolean = false) {
        if (!mutableModelRunning.compareAndSet(false, true)) return
        start(NovaDownloadService.ACTION_MODEL, mutableModelRunning) {
            putExtra(NovaDownloadService.EXTRA_MODEL, id)
            putExtra(NovaDownloadService.EXTRA_AUTO_MODEL, automatic)
        }
    }

    fun startBridge(wifiOnly: Boolean) {
        if (!mutableBridgeRunning.compareAndSet(false, true)) return
        start(NovaDownloadService.ACTION_BRIDGE, mutableBridgeRunning) { putExtra(NovaDownloadService.EXTRA_WIFI_ONLY, wifiOnly) }
    }

    private fun start(action: String, running: MutableStateFlow<Boolean>, configure: Intent.() -> Unit) {
        mutableError.value = null
        try {
            val intent = Intent(appContext, NovaDownloadService::class.java).setAction(action).apply(configure)
            ContextCompat.startForegroundService(appContext, intent)
        } catch (_: Exception) {
            running.value = false
            mutableError.value = "SERVICE_START_FAILED"
        }
    }

    fun cancelModel() { if (modelRunning.value) cancel(NovaDownloadService.ACTION_STOP_MODEL) }
    fun cancelBridge() { if (bridgeRunning.value) cancel(NovaDownloadService.ACTION_STOP_BRIDGE) }

    private fun cancel(action: String) {
        try {
            appContext.startService(Intent(appContext, NovaDownloadService::class.java).setAction(action))
        } catch (_: Exception) {
            mutableError.value = "SERVICE_STOP_FAILED"
        }
    }
}

/** Foreground preparation/download after an explicit model request or an inactive offline session.
 * No idle service or boot restart; cancellation and resume remain available. */
class NovaDownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as NovaApp
    private val coordinator get() = app.downloadCoordinator
    private var modelJob: Job? = null
    private var bridgeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val command = intent ?: run { stopSelf(); return START_NOT_STICKY }
        when (command.action) {
            ACTION_STOP_ALL -> { modelJob?.cancel(); bridgeJob?.cancel(); stopWhenIdle(); return START_NOT_STICKY }
            ACTION_STOP_MODEL -> { modelJob?.cancel(); stopWhenIdle(); return START_NOT_STICKY }
            ACTION_STOP_BRIDGE -> { bridgeJob?.cancel(); stopWhenIdle(); return START_NOT_STICKY }
            ACTION_MODEL, ACTION_BRIDGE -> Unit
            else -> { stopSelf(); return START_NOT_STICKY }
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            if (wakeLock?.isHeld != true) {
                val manager = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "NOVA:ActiveDownload").apply {
                    setReferenceCounted(false)
                    acquire(6L * 60L * 60L * 1000L)
                }
            }
        } catch (_: Exception) {
            coordinator.mutableError.value = "SERVICE_START_FAILED"
            stopSelf()
            return START_NOT_STICKY
        }

        when (command.action) {
            ACTION_MODEL -> {
                if (modelJob?.isActive != true) {
                    val spec = DirectModelCatalog.find(command.getStringExtra(EXTRA_MODEL).orEmpty())
                    val engine = app.localInferenceEngine
                    val automatic = command.getBooleanExtra(EXTRA_AUTO_MODEL, false)
                    if (spec == null || !app.agentAvailability.isEnabled("local_mediapipe") || !engine.status.value.isArm64Supported || engine.status.value.isBusy ||
                        (automatic && engine.status.value.loadedModelPath != null)) {
                        coordinator.mutableModelRunning.value = false
                        stopWhenIdle()
                    } else {
                        coordinator.mutableModelRunning.value = true
                        modelJob = scope.launch(start = CoroutineStart.LAZY) {
                            try {
                                val storageReady = engine.configureDefaultBackupFolder(syncTranslation = false)
                                when (engine.restoreBeforeDownload(spec, allowOtherCatalog = automatic)) {
                                    ModelRestoreResult.RESTORED -> Unit
                                    ModelRestoreResult.INVALID_OR_UNAVAILABLE ->
                                        coordinator.mutableError.value = if (storageReady) "BACKUP_INVALID" else "STORAGE_PERMISSION"
                                    ModelRestoreResult.NOT_FOUND -> {
                                        if (!storageReady) {
                                            coordinator.mutableError.value = "STORAGE_PERMISSION"
                                            return@launch
                                        }
                                        val directory = withContext(Dispatchers.IO) {
                                            File(NovaDownloadFolder.prepare(app), NovaDownloadFolder.AGENTS)
                                        }
                                        app.localModelDownloader.downloadModel(
                                            modelId = spec.id, downloadUrl = spec.downloadUrl, fileName = spec.fileName,
                                            expectedSizeBytes = spec.sizeBytes, expectedSha256 = spec.sha256,
                                            destinationDirectory = directory,
                                            onCompleted = {
                                                if (engine.restoreBeforeDownload(spec) != ModelRestoreResult.RESTORED)
                                                    coordinator.mutableError.value = "BACKUP_INVALID"
                                            }
                                        )
                                    }
                                }
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                coordinator.mutableError.value = "DOWNLOAD_FAILED"
                            } finally {
                                coordinator.mutableModelRunning.value = false
                                stopWhenIdle()
                            }
                        }.also { it.start() }
                    }
                }
            }
            ACTION_BRIDGE -> {
                if (bridgeJob?.isActive != true) {
                    coordinator.mutableBridgeRunning.value = true
                    bridgeJob = scope.launch(start = CoroutineStart.LAZY) {
                        try {
                            // ML Kit manages its own package storage; no shared-folder permission is needed.
                            app.languageBridge.download(command.getBooleanExtra(EXTRA_WIFI_ONLY, true))
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            coordinator.mutableError.value = "DOWNLOAD_FAILED"
                        } finally {
                            coordinator.mutableBridgeRunning.value = false
                            stopWhenIdle()
                        }
                    }.also { it.start() }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun stopWhenIdle() {
        if (!coordinator.modelRunning.value && !coordinator.bridgeRunning.value) stopSelf()
    }

    private fun notification(): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "NOVA downloads", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1,
            Intent(this, NovaDownloadService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("NOVA • Downloads")
            .setContentText("دانلود فعال است / Download in progress")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "توقف / Stop", stop)
            .build()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        coordinator.mutableError.value = "SERVICE_TIMEOUT"
        scope.cancel()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        coordinator.mutableModelRunning.value = false
        coordinator.mutableBridgeRunning.value = false
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_MODEL = "com.example.novaaiagent.DOWNLOAD_MODEL"
        const val ACTION_BRIDGE = "com.example.novaaiagent.DOWNLOAD_BRIDGE"
        const val ACTION_STOP_MODEL = "com.example.novaaiagent.STOP_MODEL"
        const val ACTION_STOP_BRIDGE = "com.example.novaaiagent.STOP_BRIDGE"
        const val ACTION_STOP_ALL = "com.example.novaaiagent.STOP_DOWNLOADS"
        const val EXTRA_MODEL = "model_id"
        const val EXTRA_AUTO_MODEL = "automatic_model"
        const val EXTRA_WIFI_ONLY = "wifi_only"
        private const val CHANNEL_ID = "nova_active_downloads"
        private const val NOTIFICATION_ID = 826
    }
}
