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
import kotlinx.coroutines.withContext
import java.io.File

data class LocalModelFile(
    val name: String,
    val path: String,
    val sizeMb: Long,
    val isMediaPipeCompatible: Boolean = name.endsWith(".task") || name.endsWith(".bin")
)

data class LocalEngineStatus(
    val isArm64Supported: Boolean = false,
    val loadedModelPath: String? = null,
    val loadedModelName: String? = null,
    val isBusy: Boolean = false,
    val availableRamMb: Long = 0L,
    val totalRamMb: Long = 0L,
    val messageFa: String = "هیچ مدل آفلاینی در حافظه RAM بارگذاری نشده است.",
    val messageEn: String = "No offline model loaded in RAM."
)

class LocalInferenceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "local_models").apply { mkdirs() }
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
                "آماده اسکن و بارگذاری فایل‌های .task یا .bin"
            } else {
                "این دستگاه/شبیه‌ساز arm64-v8a نیست؛ اجرای آفلاین MediaPipe در حالت ایمن غیرفعال است."
            },
            messageEn = if (arm64) {
                "Ready to scan and load .task or .bin models."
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
                        if (file.isFile && isSupportedExtension(file.name) && existingPaths.add(file.absolutePath)) {
                            found.add(
                                LocalModelFile(
                                    name = file.name,
                                    path = file.absolutePath,
                                    sizeMb = file.length() / (1024L * 1024L),
                                    isMediaPipeCompatible = file.name.endsWith(".task") || file.name.endsWith(".bin")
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
                LocalModelFile(
                    name = it.name,
                    path = it.absolutePath,
                    sizeMb = it.length() / (1024L * 1024L),
                    isMediaPipeCompatible = it.name.endsWith(".task") || it.name.endsWith(".bin")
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
        val file = File(modelPath)
        if (!file.exists()) {
            _status.value = _status.value.copy(
                messageFa = "فایل مدل یافت نشد.",
                messageEn = "Model file not found."
            )
            return@withContext false
        }
        val lower = file.name.lowercase()
        if (!lower.endsWith(".task") && !lower.endsWith(".bin")) {
            _status.value = _status.value.copy(
                messageFa = "این فایل (${file.extension}) برای موتور MediaPipe مستقیم نیست؛ برای Ollama/llama.cpp مناسب است.",
                messageEn = "File (.${file.extension}) is not directly supported by MediaPipe; use .task or .bin."
            )
            return@withContext false
        }
        if (!isArm64Device()) {
            _status.value = _status.value.copy(
                messageFa = "بارگذاری روی پردازنده غیر arm64-v8a پشتیبانی نمی‌شود.",
                messageEn = "Offline MediaPipe requires arm64-v8a."
            )
            return@withContext false
        }
        unloadModel()
        _status.value = _status.value.copy(isBusy = true)
        return@withContext runCatching {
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
                messageFa = "مدل ${file.name} در RAM بارگذاری شد.",
                messageEn = "Loaded ${file.name} into RAM."
            )
            true
        }.getOrElse { err ->
            _status.value = _status.value.copy(
                isBusy = false,
                messageFa = "خطا در بارگذاری مدل آفلاین: ${err.message ?: "نامشخص"}",
                messageEn = "Failed to load offline model: ${err.message ?: "unknown"}"
            )
            false
        }
    }

    fun unloadModel() {
        runCatching { llmInference?.close() }
        llmInference = null
        refreshStatusRam()
        _status.value = _status.value.copy(
            loadedModelPath = null,
            loadedModelName = null,
            isBusy = false,
            messageFa = "مدل از حافظه RAM تخلیه شد.",
            messageEn = "Model unloaded from RAM."
        )
    }

    fun killAndUnload(): Long {
        val (beforeAvailMb, _) = getMemorySnapshotMb()
        runCatching { llmInference?.close() }
        llmInference = null
        Runtime.getRuntime().gc()
        System.runFinalization()
        val (afterAvailMb, totalMb) = getMemorySnapshotMb()
        val freedMb = (afterAvailMb - beforeAvailMb).coerceAtLeast(0L)
        _status.value = _status.value.copy(
            loadedModelPath = null,
            loadedModelName = null,
            isBusy = false,
            availableRamMb = afterAvailMb,
            totalRamMb = totalMb,
            messageFa = if (freedMb > 0L) {
                "مدل تخلیه و حدود ${freedMb}MB از RAM آزاد شد."
            } else {
                "مدل تخلیه شد و حافظه آزادسازی گردید."
            },
            messageEn = if (freedMb > 0L) {
                "Model unloaded; freed ~${freedMb}MB RAM."
            } else {
                "Model unloaded and memory cleanup requested."
            }
        )
        return freedMb
    }

    fun deleteModel(modelPath: String) {
        if (_status.value.loadedModelPath == modelPath) unloadModel()
        runCatching { File(modelPath).delete() }
        refresh()
    }

    suspend fun generate(prompt: String): Result<String> = withContext(Dispatchers.IO) {
        val engine = llmInference ?: return@withContext Result.failure(
            IllegalStateException("No offline model loaded in RAM.")
        )
        runCatching { engine.generateResponse(prompt).trim() }
    }
}
