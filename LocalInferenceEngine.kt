package com.example.novaaiagent.platform.localai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.Build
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
    val sizeMb: Long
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

    private fun buildBaseStatus(): LocalEngineStatus {
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val arm64 = isArm64Device()
        return LocalEngineStatus(
            isArm64Supported = arm64,
            availableRamMb = info.availMem / (1024L * 1024L),
            totalRamMb = info.totalMem / (1024L * 1024L),
            messageFa = if (arm64) {
                "آماده وارد کردن و بارگذاری فایل‌های .task یا .bin"
            } else {
                "این دستگاه/شبیه‌ساز arm64-v8a نیست؛ اجرای آفلاین MediaPipe در حالت ایمن غیرفعال است."
            },
            messageEn = if (arm64) {
                "Ready to import and load .task or .bin models."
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

    private fun scanModels(): List<LocalModelFile> {
        return modelsDir.listFiles()
            ?.filter { it.isFile && (it.name.endsWith(".task") || it.name.endsWith(".bin")) }
            ?.sortedBy { it.name }
            ?.map { LocalModelFile(it.name, it.absolutePath, it.length() / (1024L * 1024L)) }
            .orEmpty()
    }

    suspend fun importModel(uri: Uri, displayName: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val targetName = if (safeName.endsWith(".task") || safeName.endsWith(".bin")) safeName else "$safeName.task"
        val dest = File(modelsDir, targetName)
        runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext false
            refresh()
            true
        }.getOrDefault(false)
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
        refresh()
        _status.value = _status.value.copy(
            loadedModelPath = null,
            loadedModelName = null,
            isBusy = false,
            messageFa = "مدل از حافظه RAM تخلیه شد.",
            messageEn = "Model unloaded from RAM."
        )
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
