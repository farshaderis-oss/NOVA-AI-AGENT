package com.example.novaaiagent.platform.localai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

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

    fun refresh() {
        _models.value = scanModels()
        val base = buildBaseStatus()
        _status.value = _status.value.copy(
            isArm64Supported = base.isArm64Supported,
            availableRamMb = base.availableRamMb,
            totalRamMb = base.totalRamMb
        )
    }

    fun scanDeviceForModels(): List<LocalModelFile> {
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
        return sorted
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
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetName = if (isSupportedExtension(safeName)) safeName else "$safeName.task"
        val dest = File(modelsDir, targetName)
        val ok = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext null
            refresh()
            true
        }.getOrDefault(false)
        if (ok) dest.absolutePath else null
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
            if (!lower.endsWith(".task") && !lower.endsWith(".bin")) {
                _status.value = _status.value.copy(
                    messageFa = "فرمت .${file.extension} توسط MediaPipe Tasks GenAI 0.10.22 اجرا نمی‌شود؛ فقط فایل‌های .task یا .bin پشتیبانی می‌شوند.",
                    messageEn = "Format .${file.extension} is not runnable by MediaPipe Tasks GenAI 0.10.22; import a .task or .bin bundle."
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
            _status.value = _status.value.copy(isBusy = true)
            return@withLock try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(file.absolutePath)
                    .setMaxTokens(1024)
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

    fun unloadModel() {
        unloadModelLocked()
        _status.value = _status.value.copy(
            loadedModelPath = null,
            loadedModelName = null,
            isBusy = false,
            messageFa = "حافظه مدل آزاد شد.",
            messageEn = "Model memory released."
        )
    }

    fun releaseModelMemory(): Long {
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
        return freedMb
    }

    fun killAndUnload(): Long = releaseModelMemory()

    fun deleteModel(modelPath: String) {
        if (_status.value.loadedModelPath == modelPath) unloadModel()
        runCatching { File(modelPath).delete() }
        refresh()
    }

    suspend fun generate(prompt: String): Result<String> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val engine = llmInference ?: return@withLock Result.failure(
                IllegalStateException("No offline model loaded in memory.")
            )
            runCatching { engine.generateResponse(prompt).trim() }
        }
    }
}
