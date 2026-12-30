package com.example.novaaiagent.platform.localai

import android.app.ActivityManager
import com.example.novaaiagent.core.ai.BridgePackStatus
import com.example.novaaiagent.core.ai.BridgeDownloadPolicy
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.mlkit.common.MlKitException
import kotlinx.coroutines.withTimeoutOrNull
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
import android.provider.DocumentsContract as Docs
import android.provider.DocumentsContract.Document as Doc
import kotlinx.coroutines.ensureActive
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

data class LibraryEntry(val name: String, val uri: Uri, val size: Long?)
fun matchesBackup(name: String, bytes: Long?, spec: DirectModelSpec) =
    name == spec.fileName && (bytes == null || bytes == spec.sizeBytes)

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

    private val libraryPrefs = appContext.getSharedPreferences("portable_models", Context.MODE_PRIVATE)
    private val resolver get() = appContext.contentResolver
    private fun tree() = libraryPrefs.getString("tree", null)?.let { Uri.parse(it) }
    val entries = MutableStateFlow<List<LibraryEntry>>(emptyList())
    val libraryNote = MutableStateFlow("")
    val libraryBusy = MutableStateFlow(false)

    private fun scan(root: Uri): List<LibraryEntry> {
        val found = mutableListOf<LibraryEntry>()
        val pending = ArrayDeque<String>()
        val seen = hashSetOf<String>()
        pending.add(Docs.getTreeDocumentId(root))
        var rows = 0
        while (pending.isNotEmpty()) {
            val parent = pending.removeFirst()
            if (!seen.add(parent)) continue
            val children = Docs.buildChildDocumentsUriUsingTree(root, parent)
            val columns = arrayOf(Doc.COLUMN_DOCUMENT_ID, Doc.COLUMN_DISPLAY_NAME, Doc.COLUMN_MIME_TYPE, Doc.COLUMN_SIZE)
            checkNotNull(resolver.query(children, columns, null, null, null)).use {
                while (it.moveToNext()) {
                    check(++rows <= 20000)
                    val id = it.getString(0) ?: continue
                    val name = it.getString(1) ?: continue
                    if (it.getString(2) == Doc.MIME_TYPE_DIR) pending.add(id)
                    else if (isSupportedExtension(name)) found.add(LibraryEntry(name,
                        Docs.buildDocumentUriUsingTree(root, id), if (it.isNull(3)) null else it.getLong(3)))
                }
                check(!it.extras.getBoolean(Docs.EXTRA_LOADING))
            }
        }
        entries.value = found.distinctBy { it.uri }
        return entries.value
    }

    private suspend fun operation(block: suspend () -> String): Boolean = withContext(Dispatchers.IO) {
        if (!libraryBusy.compareAndSet(false, true)) return@withContext false
        libraryNote.value = "در حال بررسی و پردازش فایل‌ها…"
        try {
            libraryNote.value = block()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            libraryNote.value = "عملیات تأیید نشد. پوشه، دسترسی، نام تکراری، سلامت فایل و فضای خالی را بررسی کن."
            false
        } finally {
            libraryBusy.value = false
        }
    }

    suspend fun selectLibrary(uri: Uri) = operation {
        resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val count = scan(uri).size
        libraryPrefs.edit().putString("tree", uri.toString()).apply()
        "$count فایل یافت شد. پوشه برای دانلودهای بعدی ذخیره شد."
    }

    suspend fun restoreBeforeDownload(spec: DirectModelSpec): Boolean {
        val root = tree() ?: return false
        var missing = false
        val success = operation {
            val files = scan(root)
            val match = files.firstOrNull { matchesBackup(it.name, it.size, spec) }
            if (match == null) {
                check(files.none { it.name == spec.fileName })
                missing = true
                "مدل در پوشه نبود. دانلود شروع می‌شود."
            } else {
                check(importModel(match.uri, match.name, spec.sizeBytes, spec.sha256) != null)
                "مدل بدون دانلود بازیابی و صحت آن بررسی شد."
            }
        }
        return !success || !missing
    }

    suspend fun backupModel(file: File) = operation {
        val root = checkNotNull(tree())
        require(file.canonicalFile.parentFile == modelsDir.canonicalFile && file.length() > 0)
        val hash = sha256(file)
        val existing = scan(root).firstOrNull { it.name == file.name }
        val parent = Docs.buildDocumentUriUsingTree(root, Docs.getTreeDocumentId(root))
        val dest = existing?.uri ?: checkNotNull(Docs.createDocument(resolver, parent,
            "application/octet-stream", file.name))
        if (existing == null) {
            checkNotNull(resolver.openOutputStream(dest)).use { out ->
                file.inputStream().use { input -> check(input.copyTo(out, 1048576) == file.length()) }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        checkNotNull(resolver.openInputStream(dest)).use { input ->
            val buffer = ByteArray(1048576)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        check(hash == digest.digest().joinToString("") { "%02x".format(it) })
        check(scan(root).any { it.name == file.name && it.uri == dest })
        "نسخهٔ پشتیبان ذخیره و تأیید شد."
    }

    fun hasLibrary() = tree() != null

    suspend fun copyEntry(entry: LibraryEntry) = operation {
        val spec = DirectModelCatalog.models.find { it.fileName == entry.name }
        check(importModel(entry.uri, entry.name, spec?.sizeBytes ?: entry.size, spec?.sha256) != null)
        "مدل کپی شد. برای اجرا بارگذاری را بزن."
    }

    suspend fun importModel(uri: Uri, displayName: String, bytes: Long? = null, hash: String? = null): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val name = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_')
            if (!isSupportedExtension(name)) return@withLock null
            val dest = File(modelsDir, name)
            if (dest.exists() || (bytes != null && bytes > modelsDir.usableSpace)) return@withLock null
            val temp = File(modelsDir, "$name.importing")
            try {
                checkNotNull(resolver.openInputStream(uri)).use { input ->
                    temp.outputStream().use { output -> input.copyTo(output, 1048576) }
                }
                ensureActive()
                check(temp.length() > 0 && (bytes == null || bytes == temp.length()))
                if (hash != null) check(sha256(temp).equals(hash, true))
                java.nio.file.Files.move(temp.toPath(), dest.toPath())
                writeModelManifest(dest)
                refresh()
                dest.absolutePath
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            } finally {
                temp.delete()
            }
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
class MlKitLanguageBridge(context: Context) {
    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private val _status = MutableStateFlow(BridgePackStatus.UNKNOWN)
    val status = _status.asStateFlow()
    private val _errorCode = MutableStateFlow<Int?>(null)
    val errorCode = _errorCode.asStateFlow()
    private fun model() = TranslateRemoteModel.Builder(TranslateLanguage.PERSIAN).build()
    private suspend fun installed(): Boolean? = withTimeoutOrNull(BridgeDownloadPolicy.CHECK_TIMEOUT_MS) {
        RemoteModelManager.getInstance().isModelDownloaded(model()).await()
    }

    // Ordinary chat never queues a download or waits behind an ongoing one.
    suspend fun ready(): Boolean {
        if (_status.value == BridgePackStatus.DOWNLOADING) return false
        return try {
            val ready = installed() == true
            if (ready && _status.value != BridgePackStatus.DOWNLOADING) _status.value = BridgePackStatus.READY
            ready
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    suspend fun refresh() = mutex.withLock {
        _status.value = BridgePackStatus.CHECKING
        _errorCode.value = null
        try {
            _status.value = when (installed()) {
                true -> BridgePackStatus.READY
                false -> BridgePackStatus.MISSING
                null -> BridgePackStatus.TIMEOUT
            }
        } catch (cancelled: CancellationException) {
            _status.value = BridgePackStatus.WAIT_STOPPED
            throw cancelled
        } catch (error: Exception) {
            _errorCode.value = (error as? MlKitException)?.errorCode
            _status.value = BridgePackStatus.ERROR
        }
    }

    // Only an explicit user choice can initiate a Wi-Fi-only or mobile-data download.
    suspend fun download(wifiOnly: Boolean) = mutex.withLock {
        _errorCode.value = null
        _status.value = BridgePackStatus.CHECKING
        try {
            when (installed()) {
                true -> { _status.value = BridgePackStatus.READY; return@withLock }
                null -> { _status.value = BridgePackStatus.TIMEOUT; return@withLock }
                false -> Unit
            }
            val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            val blocked = BridgeDownloadPolicy.blockedStatus(
                hasInternetRoute = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true,
                hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true,
                wifiOnly = wifiOnly
            )
            if (blocked != null) {
                _status.value = blocked
                return@withLock
            }
            _status.value = BridgePackStatus.DOWNLOADING
            val manager = RemoteModelManager.getInstance()
            val conditions = DownloadConditions.Builder().apply {
                if (wifiOnly) requireWifi()
            }.build()
            val completed = BridgeDownloadPolicy.awaitDownload {
                manager.download(model(), conditions).await()
            }
            // ML Kit may retain a pending SDK download even after this wait expires.
            _status.value = if (!completed) BridgePackStatus.TIMEOUT else when (installed()) {
                true -> BridgePackStatus.READY
                false -> BridgePackStatus.ERROR
                null -> BridgePackStatus.TIMEOUT
            }
        } catch (cancelled: CancellationException) {
            _status.value = BridgePackStatus.WAIT_STOPPED
            throw cancelled
        } catch (error: Exception) {
            _errorCode.value = (error as? MlKitException)?.errorCode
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
