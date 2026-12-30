package com.example.novaaiagent.platform.localai

import android.app.ActivityManager
import com.example.novaaiagent.core.ai.BridgePackStatus
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class LocalModelSpec(
    val id: String,
    val displayName: String,
    val expectedExtension: String,
    val isMediaPipeTasksGenAiCompatible: Boolean,
    val compatibilityNoteEn: String,
    val compatibilityNoteFa: String
)

data class LocalModelFile(
    val name: String,
    val path: String,
    val sizeMb: Long,
    val isMediaPipeCompatible: Boolean = name.lowercase().endsWith(".task") || name.lowercase().endsWith(".bin")
)

data class LocalEngineStatus(
    val isArm64Supported: Boolean = false,
    val loadedModelPath: String? = null,
    val loadedModelName: String? = null,
    val isBusy: Boolean = false,
    val availableRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val messageFa: String = "هیچ مدل آفلاینی در حافظه بارگذاری نشده است.",
    val messageEn: String = "No offline model loaded in memory."
)

class LocalInferenceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "local_models").apply { mkdirs() }
    private val resourceGovernor = ResourceGovernor(appContext)
    private val mutex = Mutex()
    private var llmInference: LlmInference? = null

    private val _status = MutableStateFlow(buildBaseStatus())
    val status: StateFlow<LocalEngineStatus> = _status.asStateFlow()

    private val _models = MutableStateFlow<List<LocalModelFile>>(scanModels())
    val models: StateFlow<List<LocalModelFile>> = _models.asStateFlow()

    private fun isArm64Device(): Boolean {
        return Build.SUPPORTED_ABIS.any { it.equals("arm64-v8a", ignoreCase = true) }
    }

    fun getMemorySnapshotMb(): Pair<Long, Long> {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return (info.availMem / (1024L * 1024L)) to (info.totalMem / (1024L * 1024L))
    }

    private fun buildBaseStatus(): LocalEngineStatus {
        val (availMb, totalMb) = getMemorySnapshotMb()
        val arm64 = isArm64Device()
        return LocalEngineStatus(
            isArm64Supported = arm64,
            availableRamMb = availMb,
            totalRamMb = totalMb,
            messageFa = if (arm64) {
                "آماده اسکن و بارگذاری فایل‌های MediaPipe (.task یا .bin)"
            } else {
                "این دستگاه/شبیه‌ساز arm64-v8a نیست؛ اجرای آفلاین MediaPipe در حالت ایمن غیرفعال است."
            },
            messageEn = if (arm64) {
                "Ready to scan and load MediaPipe .task or .bin bundles."
            } else {
                "Non-arm64-v8a device/emulator; MediaPipe offline engine safely disabled."
            }
        )
    }
    fun currentResourceBudget(): ResourceBudget = AdaptiveResourcePolicy.evaluate(resourceGovernor.snapshot())


    fun refresh() {
        _models.value = scanModels()
        val base = buildBaseStatus()
        _status.value = _status.value.copy(
            isArm64Supported = base.isArm64Supported,
            availableRamMb = base.availableRamMb,
            totalRamMb = base.totalRamMb
        )
    }

    suspend fun scanDeviceForModels(): List<LocalModelFile> = withContext(Dispatchers.IO) {
        val found = scanModels().toMutableList()
        val existingPaths = found.map { it.path }.toMutableSet()
        val candidateDirs = listOfNotNull(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        )
        candidateDirs.forEach { dir ->
            runCatching {
                if (dir.exists() && dir.canRead()) {
                    dir.listFiles()?.forEach { file ->
                        val lower = file.name.lowercase()
                        if (file.isFile && isSupportedExtension(lower) && existingPaths.add(file.absolutePath)) {
                            found.add(
                                LocalModelFile(
                                    name = file.name,
                                    path = file.absolutePath,
                                    sizeMb = file.length() / (1024L * 1024L),
                                    isMediaPipeCompatible = lower.endsWith(".task") || lower.endsWith(".bin")
                                )
                            )
                        }
                    }
                }
            }
        }
        val sorted = found.sortedBy { it.name.lowercase() }
        _models.value = sorted
        refreshStatusRam()
        sorted
    }

    private fun refreshStatusRam() {
        val (availMb, totalMb) = getMemorySnapshotMb()
        _status.value = _status.value.copy(availableRamMb = availMb, totalRamMb = totalMb)
    }

    private fun isSupportedExtension(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".task") ||
            lower.endsWith(".bin") ||
            lower.endsWith(".gguf") ||
            lower.endsWith(".litertlm")
    }

    private fun scanModels(): List<LocalModelFile> {
        return modelsDir.listFiles()
            ?.filter { it.isFile && isSupportedExtension(it.name) }
            ?.sortedBy { it.name.lowercase() }
            ?.map {
                val lower = it.name.lowercase()
                LocalModelFile(
                    name = it.name,
                    path = it.absolutePath,
                    sizeMb = it.length() / (1024L * 1024L),
                    isMediaPipeCompatible = lower.endsWith(".task") || lower.endsWith(".bin")
                )
            }
            .orEmpty()
    }

    suspend fun importModel(uri: Uri, displayName: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val cleanedName = displayName
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .trim('.', '_')
                .ifBlank { "imported_model" }
            val targetName = if (isSupportedExtension(cleanedName)) cleanedName else "$cleanedName.task"
            val dest = File(modelsDir, targetName)
            val temp = File(modelsDir, "$targetName.importing")
            val backup = File(modelsDir, "$targetName.previous")

            runCatching {
                if (_status.value.loadedModelPath == dest.absolutePath) {
                    unloadModelLocked()
                    _status.value = _status.value.copy(loadedModelPath = null, loadedModelName = null)
                }
                temp.delete()
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    temp.outputStream().use { output -> input.copyTo(output) }
                } ?: return@withLock null

                if (!temp.isFile || temp.length() == 0L) {
                    temp.delete()
                    return@withLock null
                }

                backup.delete()
                if (dest.exists() && !dest.renameTo(backup)) {
                    temp.delete()
                    return@withLock null
                }
                if (!temp.renameTo(dest)) {
                    backup.renameTo(dest)
                    temp.delete()
                    return@withLock null
                }
                backup.delete()
                writeModelManifest(dest)
                refresh()
                dest.absolutePath
            }.getOrNull()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count <= 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun manifestFile(model: File) = File(model.parentFile, model.name + ".nova-manifest")

    private fun writeModelManifest(model: File) {
        val manifest = manifestFile(model)
        manifest.writeText(
            listOf(
                "schema=1",
                "runtime=mediapipe-tasks-genai-0.10.22",
                "format=${model.extension.lowercase()}",
                "size=${model.length()}",
                "sha256=${sha256(model)}",
                "abi=arm64-v8a"
            ).joinToString("\n")
        )
    }

    private fun validateOrCreateManifest(model: File): Boolean {
        val manifest = manifestFile(model)
        if (!manifest.exists()) {
            // Legacy model: establish a local integrity baseline. This verifies future tampering,
            // not vendor authenticity or runtime compatibility.
            if (model.canonicalPath.startsWith(modelsDir.canonicalPath + File.separator)) {
                writeModelManifest(model)
            }
            return true
        }
        return runCatching {
            val values = manifest.readLines().mapNotNull { line ->
                val index = line.indexOf('=')
                if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
            }.toMap()
            if (values["schema"] != "1" || values["runtime"] != "mediapipe-tasks-genai-0.10.22") return@runCatching false
            if (values["format"] != model.extension.lowercase() || values["size"] != model.length().toString()) return@runCatching false
            val expected = values["sha256"] ?: return@runCatching false
            expected.equals(sha256(model), ignoreCase = true)
        }.getOrDefault(false)
    }

    suspend fun loadModel(modelPath: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = File(modelPath)
            if (!file.exists()) {
                _status.value = _status.value.copy(
                    messageFa = "فایل مدل یافت نشد.",
                    messageEn = "Model file not found."
                )
                return@withLock false
            }
            val lower = file.name.lowercase()
            if (!validateOrCreateManifest(file)) {
                _status.value = _status.value.copy(
                    messageFa = "اعتبارسنجی SHA-256 مدل ناموفق بود؛ فایل یا manifest تغییر کرده است.",
                    messageEn = "Model SHA-256 integrity validation failed; file or manifest changed."
                )
                return@withLock false
            }
            if (!lower.endsWith(".task") && !lower.endsWith(".bin")) {
                _status.value = _status.value.copy(
                    messageFa = "فرمت .${file.extension} توسط MediaPipe Tasks GenAI 0.10.22 اجرا نمی‌شود؛ فقط فایل‌های .task یا .bin پشتیبانی می‌شوند.",
                    messageEn = "Format .${file.extension} is not runnable by MediaPipe Tasks GenAI 0.10.22; import a .task or .bin bundle."
                )
                return@withLock false
            }
            val resourceSnapshot = resourceGovernor.snapshot()
val resourceBudget = AdaptiveResourcePolicy.evaluate(resourceSnapshot)
            val modelSizeMb = file.length() / (1024L * 1024L)
            if (modelSizeMb >= 1024L && !resourceBudget.allowHeavyOfflineModel) {
                _status.value = _status.value.copy(
                    availableRamMb = resourceSnapshot.availableRamMb,
                    totalRamMb = resourceSnapshot.totalRamMb,
                    messageFa = "بارگذاری مدل سنگین فعلاً متوقف شد: RAM آزاد ${resourceSnapshot.availableRamMb}MB، باتری ${resourceSnapshot.batteryPercent}%، دما ${resourceSnapshot.thermalStatusLabel}.",
                    messageEn = "Heavy model load deferred: ${resourceSnapshot.availableRamMb}MB free RAM, battery ${resourceSnapshot.batteryPercent}%, thermal ${resourceSnapshot.thermalStatusLabel}."
                )
                return@withLock false
            }
            if (!isArm64Device()) {
                _status.value = _status.value.copy(
                    messageFa = "بارگذاری روی پردازنده غیر arm64-v8a پشتیبانی نمی‌شود.",
                    messageEn = "Offline MediaPipe requires arm64-v8a."
                )
                return@withLock false
            }
            unloadModelLocked()
            _status.value = _status.value.copy(isBusy = true, loadedModelName = null, loadedModelPath = null)
            return@withLock try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(file.absolutePath)
                    .setMaxTokens(resourceBudget.maxOutputTokens)
                    .setPreferredBackend(LlmInference.Backend.CPU)
                    .build()
                llmInference = LlmInference.createFromOptions(appContext, options)
                refresh()
                _status.value = _status.value.copy(
                    loadedModelPath = file.absolutePath,
                    loadedModelName = file.name,
                    isBusy = false,
                    messageFa = "مدل ${file.name} بارگذاری شد.",
                    messageEn = "Loaded ${file.name} into memory."
                )
                true
            } catch (_: OutOfMemoryError) {
                unloadModelLocked()
                _status.value = _status.value.copy(
                    isBusy = false,
                    messageFa = "حافظه رم برای بارگذاری این مدل کافی نیست (OutOfMemory).",
                    messageEn = "Insufficient memory to load this model (OutOfMemory)."
                )
                false
            } catch (err: Exception) {
                unloadModelLocked()
                _status.value = _status.value.copy(
                    isBusy = false,
                    messageFa = "خطا در بارگذاری مدل آفلاین: ${err.message ?: "نامشخص"}",
                    messageEn = "Failed to load offline model: ${err.message ?: "unknown"}"
                )
                false
            }
        }
    }

    private fun unloadModelLocked() {
        runCatching { llmInference?.close() }
        llmInference = null
        refreshStatusRam()
    }

    suspend fun unloadModel() = withContext(Dispatchers.IO) {
        mutex.withLock {
            unloadModelLocked()
            _status.value = _status.value.copy(
                loadedModelPath = null,
                loadedModelName = null,
                isBusy = false,
                messageFa = "حافظه مدل آزاد شد.",
                messageEn = "Model memory released."
            )
        }
    }

    suspend fun releaseModelMemory(): Long = withContext(Dispatchers.IO) {
        mutex.withLock {
            val (beforeAvailMb, _) = getMemorySnapshotMb()
            unloadModelLocked()
            val (afterAvailMb, totalMb) = getMemorySnapshotMb()
            val freedMb = (afterAvailMb - beforeAvailMb).coerceAtLeast(0L)
            _status.value = _status.value.copy(
                loadedModelPath = null,
                loadedModelName = null,
                isBusy = false,
                availableRamMb = afterAvailMb,
                totalRamMb = totalMb,
                messageFa = if (freedMb > 0L) {
                    "حافظه مدل آزاد شد (حدود ${freedMb}MB تغییر مشاهده‌شده)."
                } else {
                    "حافظه مدل آزاد شد و منابع MediaPipe بسته شدند."
                },
                messageEn = if (freedMb > 0L) {
                    "Model memory released (~${freedMb}MB observed delta)."
                } else {
                    "Model memory released and MediaPipe resources closed."
                }
            )
            freedMb
        }
    }

    suspend fun killAndUnload(): Long = releaseModelMemory()

    suspend fun deleteModel(modelPath: String): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val target = runCatching { File(modelPath).canonicalFile }.getOrNull()
                ?: return@withLock false
            val ownedDirectory = runCatching { modelsDir.canonicalFile }.getOrNull()
                ?: return@withLock false
            val ownedPrefix = ownedDirectory.path + File.separator
            // Never delete arbitrary user files discovered in Downloads/Documents.
            if (!target.path.startsWith(ownedPrefix) || !target.isFile) {
                return@withLock false
            }
            if (_status.value.loadedModelPath == target.absolutePath) {
                unloadModelLocked()
                _status.value = _status.value.copy(loadedModelPath = null, loadedModelName = null)
            }
            val deleted = runCatching { target.delete() }.getOrDefault(false)
            if (deleted) manifestFile(target).delete()
            refresh()
            deleted
        }
    }

    suspend fun generate(prompt: String): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val engine = llmInference ?: return@withLock Result.failure(
                IllegalStateException("No offline model loaded in memory.")
            )
            runCatching {
                val options = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                    .setTemperature(0.25f)
                    .setTopK(20)
                    .setTopP(0.85f)
                    .build()
                val session = LlmInferenceSession.createFromOptions(engine, options)
                try {
                    session.addQueryChunk(prompt)
                    session.generateResponse().trim()
                } finally {
                    session.close()
                }
            }
        }
    }
}

/** ML Kit uses a downloaded Persian language pack; English is the built-in pivot. */
class MlKitLanguageBridge {
    private val mutex = Mutex()
    private val _status = MutableStateFlow(BridgePackStatus.UNKNOWN)
    val status = _status.asStateFlow()
    private fun model() = TranslateRemoteModel.Builder(TranslateLanguage.PERSIAN).build()
    suspend fun ready(): Boolean = mutex.withLock {
        try {
            val ready = RemoteModelManager.getInstance().isModelDownloaded(model()).await()
            _status.value = if (ready) BridgePackStatus.READY else BridgePackStatus.MISSING
            ready
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            _status.value = BridgePackStatus.ERROR
            false
        }
    }

    // Only called by the explicit download button; normal chat never downloads a model.
    suspend fun download() = mutex.withLock {
        _status.value = BridgePackStatus.DOWNLOADING
        try {
            val manager = RemoteModelManager.getInstance()
            manager.download(model(), DownloadConditions.Builder().requireWifi().build()).await()
            _status.value = if (manager.isModelDownloaded(model()).await()) BridgePackStatus.READY else BridgePackStatus.ERROR
        } catch (cancelled: CancellationException) {
            _status.value = BridgePackStatus.UNKNOWN
            throw cancelled
        } catch (_: Exception) {
            _status.value = BridgePackStatus.ERROR
        }
    }

    suspend fun translate(text: String, toEnglish: Boolean): String {
        check(ready()) { "Translation pack not installed" }
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(if (toEnglish) TranslateLanguage.PERSIAN else TranslateLanguage.ENGLISH)
            .setTargetLanguage(if (toEnglish) TranslateLanguage.ENGLISH else TranslateLanguage.PERSIAN)
            .build()
        val client = Translation.getClient(options)
        try {
            return client.translate(text).await()
        } finally {
            client.close()
        }
    }
}
