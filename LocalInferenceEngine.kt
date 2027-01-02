package com.example.novaaiagent.platform.localai

import android.app.ActivityManager
import com.example.novaaiagent.core.ai.BridgePackStatus
import com.example.novaaiagent.core.ai.BridgeDownloadPolicy
import com.example.novaaiagent.core.ai.BridgeProbeEngine
import com.example.novaaiagent.core.ai.BridgeProbePolicy
import com.example.novaaiagent.core.ai.BridgeProbeResult
import com.example.novaaiagent.core.ai.BridgeProbeStatus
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
import java.io.InputStream
import java.io.OutputStream

/** Stable diagnostics; only the constant operation and category are recorded, never paths, content or exception messages. */
internal enum class LocalFailureKind { ACCESS, IO, INVALID_INPUT, MEMORY, NATIVE, RUNTIME }
internal object LocalFailurePolicy {
    fun kind(error: Throwable): LocalFailureKind = when (error) {
        is SecurityException -> LocalFailureKind.ACCESS
        is java.io.IOException -> LocalFailureKind.IO
        is IllegalArgumentException -> LocalFailureKind.INVALID_INPUT
        is OutOfMemoryError -> LocalFailureKind.MEMORY
        is LinkageError -> LocalFailureKind.NATIVE
        else -> LocalFailureKind.RUNTIME
    }
    fun report(operation: String, error: Throwable): LocalFailureKind {
        if (error is CancellationException) throw error
        val kind = kind(error)
        android.util.Log.w("NovaLocalEngine", "$operation: ${kind.name}")
        return kind
    }
}

/** Shared storage may only contain model files reached through their approved root. */
internal object ModelFileAccessPolicy {
    fun allowedFile(root: File, candidate: File, recursive: Boolean): File? {
        val candidatePath = candidate.absoluteFile.toPath().normalize()
        val canonicalRoot = root.canonicalFile
        val rootPath = listOf(root.absoluteFile.toPath().normalize(), canonicalRoot.toPath())
            .firstOrNull { candidatePath.startsWith(it) && candidatePath != it } ?: return null
        val relative = rootPath.relativize(candidatePath)
        if (!recursive && relative.nameCount != 1) return null
        val expected = File(canonicalRoot, relative.toString())
        return candidate.canonicalFile.takeIf { it == expected && it.isFile && it.canRead() }
    }
}

/** Direct shared storage is opt-in. All access stays within this exact NOVA directory. */
object NovaDownloadFolder {
    const val NAME = "NOVA AGENT DOWNLOAD"
    const val AGENTS = "Agents"
    const val TRANSLATION = "Translation"
    fun hasAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) Environment.isExternalStorageManager()
        else androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED &&
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    fun root(): File = File(Environment.getExternalStorageDirectory(), NAME)
    fun uri(): Uri = Uri.fromFile(root())
    fun isDefault(uri: Uri): Boolean = uri.scheme == "file" &&
        runCatching { File(requireNotNull(uri.path)).absoluteFile == root().absoluteFile }.getOrDefault(false)

    fun contained(root: File, child: File): Boolean = runCatching {
        child.canonicalPath.startsWith(root.canonicalPath + File.separator)
    }.getOrDefault(false)

    fun approvedRoot(context: Context): File? {
        if (!hasAccess(context)) return null
        val root = root()
        val approved = File(Environment.getExternalStorageDirectory().canonicalFile, NAME)
        return root.takeIf { root.canonicalFile == approved && root.isDirectory && root.canRead() }
    }

    fun prepare(context: Context): File {
        check(hasAccess(context)) { "Storage permission required" }
        val root = root()
        require(root.canonicalFile == File(Environment.getExternalStorageDirectory().canonicalFile, NAME))
        require((root.isDirectory || root.mkdirs()) && root.canRead() && root.canWrite())
        for (name in listOf(AGENTS, TRANSLATION)) {
            val folder = File(root, name)
            require(contained(root, folder) && folder.canonicalFile == File(root.canonicalFile, name) &&
                (folder.isDirectory || folder.mkdirs()) && folder.canRead() && folder.canWrite())
        }
        return root
    }

    suspend fun scan(context: Context): SharedModelScan = withContext(Dispatchers.IO) {
        val root = prepare(context)
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(root to 0)
        val found = mutableListOf<SharedModelCandidate>()
        val visited = mutableSetOf<String>()
        var entries = 0
        var truncated = false
        while (queue.isNotEmpty() && entries < 4000) {
            currentCoroutineContext().ensureActive()
            val (parent, depth) = queue.removeFirst()
            if (!visited.add(parent.canonicalPath)) continue
            val children = parent.listFiles() ?: throw java.io.IOException("NOVA folder unavailable")
            for (child in children) {
                currentCoroutineContext().ensureActive()
                if (++entries > 4000) { truncated = true; break }
                if (!contained(root, child) || child.canonicalFile.parentFile != parent.canonicalFile) continue
                if (child.isDirectory) {
                    if (depth < 12) queue.add(child to depth + 1) else truncated = true
                } else if (child.isFile && child.length() > 0 && SharedModelPolicy.isCandidate(child.name)) {
                    found.add(SharedModelCandidate(Uri.fromFile(child), child.name, child.length()))
                }
            }
        }
        SharedModelScan(found.distinctBy { it.uri }.sortedBy { it.name.lowercase() }, truncated || queue.isNotEmpty())
    }

    private suspend fun digest(file: File, output: OutputStream? = null): String {
        val hash = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) { hash.update(buffer, 0, count); output?.write(buffer, 0, count) }
            }
        }
        output?.flush()
        return hash.digest().joinToString("") { "%02x".format(it) }
    }

    /** No overwrite, no deletion of user files. Stage then atomically publish a verified copy. */
    suspend fun save(context: Context, source: File, category: String, expectedHash: String): ModelBackupResult =
        withContext(Dispatchers.IO) {
            var staging: File? = null
            try {
                val root = prepare(context)
                require(category == AGENTS || category == TRANSLATION)
                require(source.isFile && SharedModelPolicy.safeName(source.name) == source.name)
                val destination = File(File(root, category), source.name)
                val destinationParent = destination.parentFile ?: return@withContext ModelBackupResult.FAILED
                require(contained(root, destination) && destination.canonicalFile == File(destinationParent.canonicalFile, source.name))
                if (destination.isFile) return@withContext if (digest(destination) == expectedHash)
                    ModelBackupResult.SAVED else ModelBackupResult.FAILED
                if (category == TRANSLATION) {
                    val scan = scan(context)
                    for (candidate in scan.files.filter { it.name == source.name && it.sizeBytes == source.length() }) {
                        val existing = File(requireNotNull(candidate.uri.path))
                        if (digest(existing) == expectedHash) return@withContext ModelBackupResult.SAVED
                    }
                    if (scan.truncated) return@withContext ModelBackupResult.FAILED
                }
                if (destinationParent.usableSpace < source.length()) return@withContext ModelBackupResult.FAILED
                val temp = File.createTempFile("nova-", ".saving", destinationParent)
                staging = temp
                val copied = temp.outputStream().use { digest(source, it) }
                if (copied != expectedHash || digest(temp) != expectedHash) return@withContext ModelBackupResult.FAILED
                java.nio.file.Files.move(temp.toPath(), destination.toPath())
                ModelBackupResult.SAVED
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { LocalFailurePolicy.report("save", error); ModelBackupResult.FAILED }
            finally { staging?.delete() }
        }
}

data class LocalModelFile(
    val name: String,
    val path: String,
    val sizeMb: Long,
    val isMediaPipeCompatible: Boolean = SharedModelPolicy.isMediaPipeCandidate(name),
    val isManaged: Boolean = true
)

/** File extensions identify candidates, not proof of runtime compatibility. */
enum class LocalModelFormat { MEDIAPIPE_CANDIDATE, DEDICATED_TRANSLATOR, EXTERNAL_RUNTIME, UNKNOWN }

object SharedModelPolicy {
    fun format(name: String): LocalModelFormat = when (name.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)) {
        "task", "bin" -> LocalModelFormat.MEDIAPIPE_CANDIDATE
        "litertlm" -> if (GemmaTextStoragePolicy.matches(name)) LocalModelFormat.DEDICATED_TRANSLATOR else LocalModelFormat.EXTERNAL_RUNTIME
        "gguf", "onnx", "safetensors" -> LocalModelFormat.EXTERNAL_RUNTIME
        else -> LocalModelFormat.UNKNOWN
    }
    fun isCandidate(name: String): Boolean = format(name) != LocalModelFormat.UNKNOWN
    fun isMediaPipeCandidate(name: String): Boolean = format(name) == LocalModelFormat.MEDIAPIPE_CANDIDATE
    fun formatLabel(name: String, isFa: Boolean): String = when (format(name)) {
        LocalModelFormat.MEDIAPIPE_CANDIDATE -> if (isFa) "قابل آزمایش در MediaPipe؛ سازگاری تأیید نشده" else "MediaPipe candidate; compatibility unverified"
        LocalModelFormat.DEDICATED_TRANSLATOR -> if (isFa) "فقط مترجم مستقل؛ نیازمند تأیید هش" else "Dedicated translator only; hash verification required"
        LocalModelFormat.EXTERNAL_RUNTIME -> if (isFa) "نیازمند موتور دیگر؛ قابل اجرا نیست" else "External runtime required; not runnable"
        LocalModelFormat.UNKNOWN -> if (isFa) "فرمت ناشناخته" else "Unknown format"
    }
    fun safeName(name: String): String? {
        if (!isCandidate(name) || name.contains('/') || name.contains('\\')) return null
        return name.replace(Regex("[^A-Za-z0-9._-]"), "_").trim('.', '_').takeIf { it.isNotBlank() && isCandidate(it) }
    }
}

data class SharedModelCandidate(val uri: Uri, val name: String, val sizeBytes: Long) {
    val isMediaPipeCandidate get() = SharedModelPolicy.isMediaPipeCandidate(name)
}
data class SharedModelScan(val files: List<SharedModelCandidate>, val truncated: Boolean)
enum class ModelRestoreResult { NOT_FOUND, RESTORED, INVALID_OR_UNAVAILABLE }
enum class ModelBackupResult { NOT_CONFIGURED, SAVED, FAILED }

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

class LocalInferenceEngine(context: Context, private val isEnabled: () -> Boolean = { true }) {
    private val appContext = context.applicationContext
    private val modelsDir = File(appContext.filesDir, "local_models").apply { mkdirs() }
    private val storagePrefs = appContext.getSharedPreferences("nova_model_storage", Context.MODE_PRIVATE)
    private val _backupFolder = MutableStateFlow(storagePrefs.getString("tree_uri", null))
    val backupFolder: StateFlow<String?> = _backupFolder.asStateFlow()
    private val _backupResult = MutableStateFlow<ModelBackupResult?>(null)
    val backupResult: StateFlow<ModelBackupResult?> = _backupResult.asStateFlow()
    private val resourceGovernor = ResourceGovernor(appContext)
    private val mutex = Mutex()
    private var llmInference: LlmInference? = null

    private val _status = MutableStateFlow(buildBaseStatus())
    val status: StateFlow<LocalEngineStatus> = _status.asStateFlow()

    // Only rescan shared storage on demand; keep discovered entries across runtime refreshes.
    @Volatile private var discoveredModels: List<LocalModelFile> = emptyList()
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
        _models.value = (scanModels() + discoveredModels.filter {
            NovaDownloadFolder.hasAccess(appContext) && File(it.path).isFile
        }).distinctBy { it.path }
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
        // Broad OS permission is used only for NOVA; other folders are imported with SAF.
        if (NovaDownloadFolder.hasAccess(appContext)) {
            val candidates = try { NovaDownloadFolder.scan(appContext).files } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) { val kind = LocalFailurePolicy.report("shared_scan", error); _status.value = _status.value.copy(messageFa = "اسکن پوشه نوا کامل نشد (${kind.name}).", messageEn = "NOVA folder scan incomplete (${kind.name})."); emptyList() }
            candidates.forEach { candidate ->
                val path = requireNotNull(candidate.uri.path)
                if (existingPaths.add(path)) found.add(LocalModelFile(candidate.name, path,
                    candidate.sizeBytes / (1024L * 1024L), candidate.isMediaPipeCandidate, false))
            }
        }
        val sorted = found.sortedBy { it.name.lowercase() }
        discoveredModels = sorted.filterNot { it.isManaged }
        _models.value = sorted
        refreshStatusRam()
        sorted
    }

    private fun refreshStatusRam() {
        val (availMb, totalMb) = getMemorySnapshotMb()
        _status.value = _status.value.copy(availableRamMb = availMb, totalRamMb = totalMb)
    }

    private fun isSupportedExtension(name: String): Boolean = SharedModelPolicy.isCandidate(name)

    private fun scanModels(): List<LocalModelFile> {
        return modelsDir.listFiles()
            ?.filter { it.isFile && isSupportedExtension(it.name) }
            ?.sortedBy { it.name.lowercase() }
            ?.map {
                LocalModelFile(
                    name = it.name,
                    path = it.absolutePath,
                    sizeMb = it.length() / (1024L * 1024L),
                    isMediaPipeCompatible = SharedModelPolicy.isMediaPipeCandidate(it.name)
                )
            }
            .orEmpty()
    }

    /** Traverse only the NOVA folder or a separately user-selected tree. */
    suspend fun scanSharedFolder(tree: Uri): SharedModelScan = withContext(Dispatchers.IO) {
        if (NovaDownloadFolder.isDefault(tree)) return@withContext NovaDownloadFolder.scan(appContext)
        require(DocumentsContract.isTreeUri(tree))
        val resolver = appContext.contentResolver
        val root = DocumentsContract.getTreeDocumentId(tree)
        val pending = ArrayDeque<Pair<String, Int>>()
        pending.add(root to 0)
        val visited = mutableSetOf<String>()
        val files = mutableListOf<SharedModelCandidate>()
        var count = 0
        var truncated = false
        while (pending.isNotEmpty() && count < 4000) {
            currentCoroutineContext().ensureActive()
            val (parent, depth) = pending.removeFirst()
            if (!visited.add(parent)) continue
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE)
            resolver.query(children, columns, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    if (++count > 4000) { truncated = true; break }
                    val id = cursor.getString(0) ?: continue
                    val name = cursor.getString(1) ?: continue
                    if (cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (depth < 12) pending.add(id to depth + 1) else truncated = true
                    } else if (SharedModelPolicy.isCandidate(name)) {
                        val bytes = if (cursor.isNull(3)) -1L else cursor.getLong(3)
                        if (bytes != 0L) files.add(SharedModelCandidate(
                            DocumentsContract.buildDocumentUriUsingTree(tree, id), name, bytes))
                    }
                }
            } ?: throw java.io.IOException("Folder unavailable")
        }
        SharedModelScan(files.distinctBy { it.uri }.sortedBy { it.name.lowercase() },
            truncated || pending.isNotEmpty())
    }

    suspend fun configureDefaultBackupFolder(syncTranslation: Boolean = true): Boolean = withContext(Dispatchers.IO) {
        try {
            NovaDownloadFolder.prepare(appContext)
            val defaultUri = NovaDownloadFolder.uri().toString()
            val previous = _backupFolder.value
            storagePrefs.edit().putString("tree_uri", defaultUri).apply()
            _backupFolder.value = defaultUri
            if (previous != defaultUri) _backupResult.value = null
            if (syncTranslation) GemmaTextPack.syncIfNeeded(appContext, defaultUri)
            true
        } catch (error: Exception) { LocalFailurePolicy.report("configureDefaultBackupFolder", error); false }
    }

    /** Persist access for future downloads; the user must select again after uninstall. */
    suspend fun configureBackupFolder(tree: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            // Restrict automatic backup to local external storage, never a cloud document provider.
            if (tree.authority != "com.android.externalstorage.documents" ||
                !DocumentsContract.isTreeUri(tree)) return@withContext false
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            appContext.contentResolver.takePersistableUriPermission(tree, flags)
            val previous = _backupFolder.value
            _backupResult.value = null
            storagePrefs.edit().putString("tree_uri", tree.toString()).apply()
            _backupFolder.value = tree.toString()
            GemmaTextPack.syncIfNeeded(appContext, tree.toString())
            if (previous != null && previous != tree.toString() && Uri.parse(previous).scheme == "content") {
                runCatching { appContext.contentResolver.releasePersistableUriPermission(Uri.parse(previous), flags) }.onFailure { LocalFailurePolicy.report("release_old_folder", it) }
            }
            true
        } catch (error: Exception) { LocalFailurePolicy.report("configureBackupFolder", error); false }
    }

    /** Read the exact selected storage document; do not infer a filesystem path. */
    suspend fun describeBackupFolder(isFa: Boolean): String = withContext(Dispatchers.IO) {
        val tree = _backupFolder.value?.let(Uri::parse)
        if (tree == null) return@withContext if (isFa)
            "هنوز پوشه ماندگار مدل‌های نوا انتخاب نشده است. در بخش مدل‌های آفلاین، دسترسی پوشه NOVA AGENT DOWNLOAD را فعال کن."
            else "No persistent model folder selected. Enable access to NOVA AGENT DOWNLOAD in Offline Models."
        if (NovaDownloadFolder.isDefault(tree)) return@withContext try {
            val path = NovaDownloadFolder.prepare(appContext).absolutePath
            if (isFa) "پوشه ماندگار نوا: $path" else "NOVA persistent folder: $path"
        } catch (error: Exception) { LocalFailurePolicy.report("describeBackupFolder", error); if (isFa) "دسترسی به پوشه نوا برقرار نیست." else "NOVA folder access is unavailable." }
        val resolver = appContext.contentResolver
        try {
            val granted = resolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission && it.isWritePermission }
            val id = DocumentsContract.getTreeDocumentId(tree)
            val root = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            val exists = granted && resolver.query(root, arrayOf(DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)
                ?.use { it.moveToFirst() && it.getString(0) == DocumentsContract.Document.MIME_TYPE_DIR } == true
            if (!exists) return@withContext if (isFa) "پوشه انتخاب شده دیگر در دسترس نیست؛ دوباره آن را در مدل‌های آفلاین انتخاب کن."
                else "Selected folder is not accessible; select it again in Offline Models."
            val label = if (id.startsWith("primary:")) id.removePrefix("primary:") else id
            if (isFa) "پوشه ماندگار انتخاب‌شده: $label\nشناسه واقعی اندروید: $id"
            else "Selected persistent folder: $label\nAndroid document ID: $id"
        } catch (error: Exception) { LocalFailurePolicy.report("describeBackupFolder", error);
            if (isFa) "خواندن مسیر پوشه ممکن نبود؛ دسترسی را دوباره بررسی کن."
            else "Could not read the selected folder; check its permission."
        }
    }

    suspend fun forgetBackupFolder() = withContext(Dispatchers.IO) {
        val old = _backupFolder.value
        storagePrefs.edit().remove("tree_uri").apply()
        GemmaTextPack.prefs(appContext).edit().remove("saved_folder").apply()
        _backupFolder.value = null
        _backupResult.value = null
        if (old != null && Uri.parse(old).scheme == "content") runCatching {
            appContext.contentResolver.releasePersistableUriPermission(Uri.parse(old),
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }.onFailure { LocalFailurePolicy.report("forget_folder", it) }
        Unit
    }

    private suspend fun copyWithCancellation(input: InputStream, output: OutputStream, maximumBytes: Long = Long.MAX_VALUE): Long {
        val buffer = ByteArray(256 * 1024)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            if (read.toLong() > maximumBytes - total) throw java.io.IOException("Model exceeds expected size")
            output.write(buffer, 0, read)
            total += read
        }
        output.flush()
        return total
    }

    private fun documentSize(uri: Uri): Long = runCatching {
        if (uri.scheme == "file") return@runCatching File(requireNotNull(uri.path)).length()
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else -1L
        } ?: -1L
    }.onFailure { LocalFailurePolicy.report("document_size", it) }.getOrDefault(-1L)

    /** Import never overwrites an existing model and does not rename arbitrary files to .task. */
    suspend fun importModel(uri: Uri, displayName: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val targetName = SharedModelPolicy.safeName(displayName) ?: return@withLock null
            if (!SharedModelPolicy.isMediaPipeCandidate(targetName)) return@withLock null
            val dest = File(modelsDir, targetName)
            var temp: File? = null
            try {
                if (uri.scheme == "file") {
                    val root = NovaDownloadFolder.approvedRoot(appContext) ?: return@withLock null
                    val path = uri.path ?: return@withLock null
                    if (ModelFileAccessPolicy.allowedFile(root, File(path), recursive = true) == null) return@withLock null
                } else if (uri.scheme != "content") return@withLock null
                val expected = documentSize(uri)
                val catalog = DirectModelCatalog.models.firstOrNull { it.fileName == targetName }
                if (dest.exists()) {
                    // Verify a known catalog model before treating an existing file as usable.
                    if (catalog != null && dest.length() == catalog.sizeBytes &&
                        sha256(dest).equals(catalog.sha256, true)) return@withLock dest.absolutePath
                    return@withLock null
                }
                val required = catalog?.sizeBytes ?: expected
                if (required == 0L || (required > 0L && required > modelsDir.usableSpace)) return@withLock null
                val staging = File.createTempFile("nova-model-", ".importing", modelsDir)
                temp = staging
                val bytes = appContext.contentResolver.openInputStream(uri)?.use { input ->
                    staging.outputStream().use { output -> copyWithCancellation(input, output, required.takeIf { it > 0L } ?: modelsDir.usableSpace) }
                } ?: return@withLock null
                if (bytes <= 0L || (expected >= 0L && bytes != expected) ||
                    (catalog != null && (bytes != catalog.sizeBytes || !sha256(staging).equals(catalog.sha256, true)))) {
                    return@withLock null
                }
                if (dest.exists() || !staging.renameTo(dest)) return@withLock null
                try { writeModelManifest(dest) } catch (error: Exception) {
                    // Only remove the new private copy; never the source. Cancellation still propagates.
                    dest.delete()
                    manifestFile(dest).delete()
                    LocalFailurePolicy.report("import_manifest", error)
                    return@withLock null
                }
                refresh()
                dest.absolutePath
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { LocalFailurePolicy.report("importModel", error); null }
            finally { temp?.delete() }
        }
    }

    fun hasDefaultStorageAccess(): Boolean = NovaDownloadFolder.hasAccess(appContext)

    /** Scan once, prefer the Agents directory, and load only catalog-verified bundles.
     * Legacy root/private copies remain untouched; invalid or unavailable files never cause
     * an automatic replacement download. */
    suspend fun restoreBeforeDownload(spec: DirectModelSpec, allowOtherCatalog: Boolean = false): ModelRestoreResult = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext ModelRestoreResult.INVALID_OR_UNAVAILABLE
        try {
            val root = if (hasDefaultStorageAccess()) NovaDownloadFolder.prepare(appContext) else null
            val shared = if (root != null) NovaDownloadFolder.scan(appContext) else SharedModelScan(emptyList(), false)
            discoveredModels = shared.files.filter { it.isMediaPipeCandidate }.map {
                LocalModelFile(it.name, requireNotNull(it.uri.path), it.sizeBytes / (1024L * 1024L), true, false)
            }
            refresh()
            val specs = if (allowOtherCatalog) listOf(spec) + DirectModelCatalog.models.filter { it.id != spec.id } else listOf(spec)
            var found = false
            for (candidateSpec in specs) {
                val candidates = _models.value.filter { it.name == candidateSpec.fileName }
                    .sortedBy { entry ->
                        if (!entry.isManaged && root != null &&
                            NovaDownloadFolder.contained(File(root, NovaDownloadFolder.AGENTS), File(entry.path))) 0
                        else if (entry.isManaged) 1 else 2
                    }
                for (entry in candidates) {
                    currentCoroutineContext().ensureActive()
                    found = true
                    val candidate = File(entry.path)
                    val file = if (entry.isManaged) ModelFileAccessPolicy.allowedFile(modelsDir, candidate, recursive = false)
                        else root?.let { ModelFileAccessPolicy.allowedFile(it, candidate, recursive = true) }
                    if (file == null || file.length() != candidateSpec.sizeBytes) continue
                    val cancellation = currentCoroutineContext()
                    if (!ModelDownloadValidator.sha256File(file) { cancellation.ensureActive() }.equals(candidateSpec.sha256, true)) continue
                    // A legacy copy can be safely restored to Agents, without deleting the original.
                    val destination = root?.let { File(File(it, NovaDownloadFolder.AGENTS), file.name) }
                    val loadFile = if (destination != null && file.canonicalFile != destination.canonicalFile &&
                        NovaDownloadFolder.save(appContext, file, NovaDownloadFolder.AGENTS, candidateSpec.sha256) == ModelBackupResult.SAVED)
                        destination else file
                    if (!entry.isManaged || loadFile != file) {
                        discoveredModels = (discoveredModels + LocalModelFile(loadFile.name, loadFile.absolutePath,
                            loadFile.length() / (1024L * 1024L), true, false)).distinctBy { it.path }
                    }
                    if (loadModel(loadFile.absolutePath)) return@withContext ModelRestoreResult.RESTORED
                }
            }
            if (found || shared.truncated || root == null) ModelRestoreResult.INVALID_OR_UNAVAILABLE else ModelRestoreResult.NOT_FOUND
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { LocalFailurePolicy.report("restoreBeforeDownload", error); ModelRestoreResult.INVALID_OR_UNAVAILABLE }
    }

    private suspend fun sha256Document(uri: Uri): String? {
        val digest = MessageDigest.getInstance("SHA-256")
        return appContext.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    /** Copies a managed model to a persistent local folder without deleting or overwriting sources. */
    suspend fun backupLocalModel(modelPath: String): ModelBackupResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val tree = _backupFolder.value?.let(Uri::parse) ?: return@withLock ModelBackupResult.NOT_CONFIGURED
            val resolver = appContext.contentResolver
            var created: Uri? = null
            var result = ModelBackupResult.FAILED
            try {
                val source = File(modelPath).canonicalFile
                if (source.parentFile != modelsDir.canonicalFile || !source.isFile ||
                    !SharedModelPolicy.isCandidate(source.name)) return@withLock ModelBackupResult.FAILED
                val digest = sha256(source)
                if (NovaDownloadFolder.isDefault(tree)) {
                    result = NovaDownloadFolder.save(appContext, source, NovaDownloadFolder.AGENTS, digest)
                    return@withLock result
                }
                val scan = scanSharedFolder(tree)
                val matching = scan.files.filter { it.name == source.name }
                if (matching.isNotEmpty()) {
                    result = if (matching.any { it.sizeBytes == source.length() && sha256Document(it.uri) == digest })
                        ModelBackupResult.SAVED else ModelBackupResult.FAILED
                    return@withLock result
                }
                if (scan.truncated) return@withLock ModelBackupResult.FAILED
                val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                val target = DocumentsContract.createDocument(resolver, root, "application/octet-stream", source.name)
                    ?: return@withLock ModelBackupResult.FAILED
                created = target
                val bytes = resolver.openOutputStream(target, "w")?.use { out ->
                    source.inputStream().use { input -> copyWithCancellation(input, out, source.length()) }
                } ?: return@withLock ModelBackupResult.FAILED
                if (bytes == source.length() && sha256Document(target) == digest) {
                    result = ModelBackupResult.SAVED
                }
                result
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { LocalFailurePolicy.report("backupLocalModel", error); ModelBackupResult.FAILED }
            finally {
                if (result != ModelBackupResult.SAVED) created?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
                _backupResult.value = result
            }
        }
    }

    private suspend fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun manifestFile(model: File) = File(model.parentFile, model.name + ".nova-manifest")

    private suspend fun writeModelManifest(model: File) {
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

    private suspend fun validateOrCreateManifest(model: File): Boolean {
        val manifest = manifestFile(model)
        if (manifest.canonicalFile != File(model.canonicalFile.parentFile, manifest.name)) return false
        if (!manifest.exists()) {
            // Legacy model: establish a local integrity baseline. This verifies future tampering,
            // not vendor authenticity or runtime compatibility.
            if (model.canonicalPath.startsWith(modelsDir.canonicalPath + File.separator)) {
                writeModelManifest(model)
            }
            return true
        }
        if (!manifest.isFile || manifest.length() > 4096L) return false
        return runCatching {
            val values = manifest.readLines().mapNotNull { line ->
                val index = line.indexOf('=')
                if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
            }.toMap()
            if (values["schema"] != "1" || values["runtime"] != "mediapipe-tasks-genai-0.10.22") return@runCatching false
            if (values["format"] != model.extension.lowercase() || values["size"] != model.length().toString()) return@runCatching false
            val expected = values["sha256"] ?: return@runCatching false
            expected.equals(sha256(model), ignoreCase = true)
        }.onFailure { LocalFailurePolicy.report("verify_manifest", it) }.getOrDefault(false)
    }

    suspend fun loadModel(modelPath: String): Boolean = loadModelInternal(modelPath, false)

    /** A background worker can restore only the exact already-authorized local model.
     * It never replaces a different loaded model, scans unrelated files, or downloads.
     */
    suspend fun resumeBackgroundModel(modelName: String, modelPath: String): Boolean = withContext(Dispatchers.IO) {
        if (!isEnabled()) return@withContext false
        if (modelName.length !in 1..200 || modelPath.length !in 1..600) return@withContext false
        val current = _status.value
        if (current.loadedModelName != null) return@withContext current.loadedModelName == modelName &&
            current.loadedModelPath == modelPath
        if (current.isBusy) return@withContext false
        val file = File(modelPath)
        val canonical = file.canonicalFile
        if (canonical.name != modelName || !canonical.isFile || !SharedModelPolicy.isMediaPipeCandidate(modelName)) return@withContext false
        val managed = canonical.parentFile == modelsDir.canonicalFile && manifestFile(canonical).isFile
        val knownShared = NovaDownloadFolder.hasAccess(appContext) &&
            canonical.parentFile == File(NovaDownloadFolder.root(), NovaDownloadFolder.AGENTS).canonicalFile &&
            DirectModelCatalog.models.any { it.fileName == modelName }
        if (!managed && !knownShared) return@withContext false
        loadModelInternal(modelPath, true)
    }

    private suspend fun loadModelInternal(modelPath: String, onlyWhenUnloaded: Boolean): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!isEnabled()) return@withLock false
            if (onlyWhenUnloaded && (llmInference != null || _status.value.isBusy)) return@withLock false
            val requested = File(modelPath)
            if (!SharedModelPolicy.isMediaPipeCandidate(requested.name)) {
                _status.value = _status.value.copy(messageFa = SharedModelPolicy.formatLabel(requested.name, true), messageEn = SharedModelPolicy.formatLabel(requested.name, false))
                return@withLock false
            }
            val file = try {
                ModelFileAccessPolicy.allowedFile(modelsDir, requested, recursive = false)
                    ?: NovaDownloadFolder.approvedRoot(appContext)?.let { ModelFileAccessPolicy.allowedFile(it, requested, recursive = true) }
            } catch (error: Exception) {
                LocalFailurePolicy.report("load_path", error)
                null
            }
            if (file == null) {
                _status.value = _status.value.copy(messageFa = "فایل مدل پیدا نشد یا خارج از پوشه مجاز نواست.", messageEn = "Model file missing or outside approved NOVA storage.")
                return@withLock false
            }
            try {
                val catalogSpec = DirectModelCatalog.models.firstOrNull { it.fileName == file.name }
                if (catalogSpec != null && (file.length() != catalogSpec.sizeBytes || !sha256(file).equals(catalogSpec.sha256, true))) {
                    _status.value = _status.value.copy(messageFa = "فایل مدل با هش رسمی تطبیق ندارد.", messageEn = "Model failed catalog integrity check.")
                    return@withLock false
                }
                if (!validateOrCreateManifest(file)) {
                    _status.value = _status.value.copy(messageFa = "اعتبارسنجی SHA-256 مدل ناموفق بود.", messageEn = "Model SHA-256 integrity validation failed.")
                    return@withLock false
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                val category = LocalFailurePolicy.report("load_verify", error)
                _status.value = _status.value.copy(messageFa = "بررسی فایل مدل ممکن نبود (${category.name}).", messageEn = "Model verification failed (${category.name}).")
                return@withLock false
            }
            val resourceSnapshot = resourceGovernor.snapshot()
val resourceBudget = AdaptiveResourcePolicy.evaluate(resourceSnapshot)
            val modelSizeMb = file.length() / (1024L * 1024L)
            if (onlyWhenUnloaded) {
                val memory = ActivityManager.MemoryInfo()
                (appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
                val power = appContext.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                if (resourceSnapshot.availableRamMb < modelSizeMb + 1024L ||
                    !SupplementalInferencePolicy.allowed(resourceSnapshot, memory.lowMemory, power.isPowerSaveMode)) return@withLock false
            }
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
                if (!isEnabled()) {
                    unloadModelLocked()
                    _status.value = _status.value.copy(isBusy = false, loadedModelName = null, loadedModelPath = null,
                        messageFa = "ایجنت آفلاین غیرفعال است.", messageEn = "Offline agent is disabled.")
                    return@withLock false
                }
                refresh()
                _status.value = _status.value.copy(
                    loadedModelPath = requested.absolutePath,
                    loadedModelName = file.name,
                    isBusy = false,
                    messageFa = "مدل ${file.name} بارگذاری شد.",
                    messageEn = "Loaded ${file.name} into memory."
                )
                true
            } catch (error: OutOfMemoryError) { LocalFailurePolicy.report("loadModel", error);
                unloadModelLocked()
                _status.value = _status.value.copy(
                    isBusy = false,
                    messageFa = "حافظه رم برای بارگذاری این مدل کافی نیست (OutOfMemory).",
                    messageEn = "Insufficient memory to load this model (OutOfMemory)."
                )
                false
            } catch (cancelled: CancellationException) {
                unloadModelLocked()
                _status.value = _status.value.copy(isBusy = false, messageFa = "بارگذاری متوقف شد.", messageEn = "Model load cancelled.")
                throw cancelled
            } catch (error: Exception) {
                val kind = LocalFailurePolicy.report("load_model", error)
                unloadModelLocked()
                _status.value = _status.value.copy(isBusy = false, messageFa = "خطا در بارگذاری مدل آفلاین (${kind.name}).", messageEn = "Failed to load offline model (${kind.name}).")
                false
            } catch (error: LinkageError) {
                LocalFailurePolicy.report("load_model", error)
                unloadModelLocked()
                _status.value = _status.value.copy(isBusy = false, messageFa = "موتور بومی مدل در دسترس نیست.", messageEn = "Native model runtime unavailable.")
                false
            }
        }
    }

    private fun unloadModelLocked() {
        runCatching { llmInference?.close() }.onFailure { LocalFailurePolicy.report("close_model", it) }
        llmInference = null
        refreshStatusRam()
    }

    suspend fun unloadModel(onlyIfDisabled: Boolean = false) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (onlyIfDisabled && isEnabled()) return@withLock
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
            if (!isEnabled()) return@withLock Result.failure(IllegalStateException("Offline agent is disabled."))
            val engine = llmInference ?: return@withLock Result.failure(
                IllegalStateException("No offline model loaded in memory.")
            )
            runSession(engine, prompt)
        }
    }

    /** Only a loaded model, no tool calls, no implicit download or queued native sessions. */
    suspend fun generateSupplemental(expectedModel: String, prompt: String, expectedPath: String? = null): Result<String> = withContext(Dispatchers.IO) {
        if (!isEnabled() || prompt.length !in 1..5000 || !mutex.tryLock()) return@withContext Result.failure(
            IllegalStateException("Supplemental inference unavailable.")
        )
        try {
            val engine = llmInference
            val memory = ActivityManager.MemoryInfo()
            (appContext.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
            val resource = resourceGovernor.snapshot()
            val power = appContext.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            if (!isEnabled() || engine == null || _status.value.loadedModelName != expectedModel || _status.value.isBusy ||
                (expectedPath != null && _status.value.loadedModelPath != expectedPath) ||
                !SupplementalInferencePolicy.allowed(resource, memory.lowMemory, power.isPowerSaveMode)) {
                return@withContext Result.failure(IllegalStateException("Supplemental inference deferred."))
            }
            currentCoroutineContext().ensureActive()
            val result = runSession(engine, prompt)
            currentCoroutineContext().ensureActive()
            result
        } finally {
            mutex.unlock()
        }
    }

    private suspend fun runSession(engine: LlmInference, prompt: String): Result<String> = try {
        val options = LlmInferenceSession.LlmInferenceSessionOptions.builder()
            .setTemperature(0.25f)
            .setTopK(20)
            .setTopP(0.85f)
            .build()
        val session = LlmInferenceSession.createFromOptions(engine, options)
        try {
            session.addQueryChunk(prompt)
            currentCoroutineContext().ensureActive()
            val response = session.generateResponse().trim()
            currentCoroutineContext().ensureActive()
            Result.success(response)
        } finally {
            session.close()
        }
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (error: Exception) {
        val kind = LocalFailurePolicy.report("generate_model", error)
        Result.failure(IllegalStateException("Local inference failed (${kind.name})"))
    } catch (error: OutOfMemoryError) {
        LocalFailurePolicy.report("generate_model", error)
        unloadModelLocked()
        _status.value = _status.value.copy(loadedModelName = null, loadedModelPath = null, isBusy = false,
            messageFa = "حافظه کافی نبود؛ مدل آزاد شد.", messageEn = "Insufficient memory; model unloaded.")
        Result.failure(IllegalStateException("Local inference failed (MEMORY)"))
    } catch (error: LinkageError) {
        LocalFailurePolicy.report("generate_model", error)
        unloadModelLocked()
        _status.value = _status.value.copy(loadedModelName = null, loadedModelPath = null, isBusy = false,
            messageFa = "موتور بومی در دسترس نیست.", messageEn = "Native model runtime unavailable.")
        Result.failure(IllegalStateException("Local inference failed (NATIVE)"))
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

    fun translationEnabled() = GemmaTextPack.available.value ||
        GemmaTextPack.prefs(appContext).contains("mode") || _status.value == BridgePackStatus.READY

    // Ordinary chat never queues a download or waits behind an ongoing one.
    suspend fun ready(): Boolean {
        if (GemmaTextPack.selectedAndVerified(appContext)) return true
        if (!TranslatorChoice.allowLight(GemmaTextPack.mode(appContext))) return false
        val before = _status.value
        if (before == BridgePackStatus.DOWNLOADING || before == BridgePackStatus.CHECKING) return false
        return try {
            val result = installed()
            if (result == true) {
                _status.compareAndSet(before, BridgePackStatus.READY)
            } else if (before == BridgePackStatus.READY) {
                _status.compareAndSet(before, if (result == false) BridgePackStatus.MISSING else BridgePackStatus.TIMEOUT)
            }
            result == true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) { LocalFailurePolicy.report("ready", error);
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

    fun translationBudgetMillis() =
        if (GemmaTextPack.mode(appContext) == "fast") 20_000L else 120_000L

    /** The independent test uses only the chosen engine and never downloads. */
    suspend fun probe(fa: Boolean, onEngine: (BridgeProbeEngine) -> Unit): BridgeProbeResult {
        val mode = GemmaTextPack.mode(appContext)
        val engine = BridgeProbePolicy.selectedEngine(mode, GemmaTextPack.available.value)
        onEngine(engine)
        val result = try {
            BridgeProbePolicy.runSelected(engine, advanced = { GemmaTextRuntime.probe(appContext) },
                lightweight = {
                    when (installed()) {
                        true -> BridgeProbePolicy.run(translate = ::translateMlKit)
                        false -> BridgeProbeResult(BridgeProbeStatus.ERROR, diagnosticCode = "PACK_MISSING")
                        null -> BridgeProbeResult(BridgeProbeStatus.ERROR, diagnosticCode = "PACK_CHECK_TIMEOUT")
                    }
                })
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            BridgeProbeResult(BridgeProbeStatus.ERROR, engine = engine,
                errorCode = (error as? MlKitException)?.errorCode, diagnosticCode = "RUNTIME_ERROR")
        }
        // Use a scoped Android message for the explicit test; no storage permission is needed.
        val feedback = BridgeProbePolicy.feedback(result, fa)
        GemmaTextPack.activity.value = feedback
        try {
            withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(appContext, feedback, android.widget.Toast.LENGTH_LONG).show()
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { LocalFailurePolicy.report("translator_probe_feedback", error) }
        return result
    }

    private suspend fun fallbackInstalled(): Boolean =
        try { installed() == true } catch (cancelled: CancellationException) { throw cancelled } catch (error: Exception) { LocalFailurePolicy.report("translation_pack_check", error); false }

    suspend fun translate(text: String, toEnglish: Boolean): String {
        val mode = GemmaTextPack.mode(appContext)
        val autoFallbackReady = mode == "auto" && fallbackInstalled()
        val advanced = GemmaTextRuntime.run(appContext, text, toEnglish, forceAdvanced = mode == "auto" && !autoFallbackReady)
        val usage = currentCoroutineContext()[com.example.novaaiagent.core.ai.TranslationUsage]
        if (advanced is GemmaTextAttempt.Translated) {
            usage?.gemma = true
            GemmaTextPack.activity.value = "آخرین ترجمه با TranslateGemma"
            return advanced.text
        }
        val reason = (advanced as GemmaTextAttempt.Unavailable).reason
        if (!TranslatorChoice.allowLight(mode)) {
            GemmaTextPack.activity.value = reason.descriptionFa
            error("TranslateGemma unavailable: ${reason.name}")
        }
        val fallbackReady = if (mode == "auto") autoFallbackReady else fallbackInstalled()
        GemmaTextPack.activity.value = reason.status(fallbackReady)
        check(fallbackReady) { "Translation unavailable: ${reason.name}; ML Kit fallback not installed" }
        return translateMlKit(text, toEnglish).also { usage?.mlKit = true }
    }

    private suspend fun translateMlKit(text: String, toEnglish: Boolean): String {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(if (toEnglish) TranslateLanguage.PERSIAN else TranslateLanguage.ENGLISH)
            .setTargetLanguage(if (toEnglish) TranslateLanguage.ENGLISH else TranslateLanguage.PERSIAN)
            .build()
        val client = Translation.getClient(options)
        try {
            return client.translate(text).await()
        } catch (cancelled: CancellationException) {
            GemmaTextPack.activity.value = "ترجمه متوقف شد"
            throw cancelled
        } catch (error: Exception) {
            GemmaTextPack.activity.value = "خطا در ML Kit؛ ترجمه انجام نشد"
            throw error
        } finally {
            client.close()
        }
    }
}

internal object TranslatorChoice {
    fun resolve(saved: String?, verified: Boolean): String = when (saved) {
        "fast", "auto", "pro" -> saved
        else -> if (verified) "pro" else "fast"
    }

    fun ready(mode: String, light: Boolean, advanced: Boolean) = when (mode) {
        "fast" -> light
        "pro" -> advanced
        "auto" -> light || advanced
        else -> false
    }

    fun allowLight(mode: String) = mode == "auto" || mode == "fast"
}

internal object GemmaTextPack {
    const val WORK = "nova-translate-int4-v1"
    const val URL = "https://huggingface.co/barakplasma/translategemma-4b-it-android-task-quantized/resolve/1365f2d15509c5585317b4fa97df6864a7b6debe/artifacts/int4-generic/translategemma-4b-it-int4-generic.litertlm"
    const val SHA = "94d2edceddeefe94aeb81fa3446f0b392c91e62f187392e049d4f74b2bb2315b"
    fun legacyFile(context: Context) = File(context.noBackupFilesDir, GemmaTextStoragePolicy.FILE_NAME)

    /** The external model file is accepted only at the exact NOVA translator path. */
    fun persistentFile(context: Context, create: Boolean = false): File? {
        if (!NovaDownloadFolder.hasAccess(context)) return null
        return runCatching {
            val root = if (create) NovaDownloadFolder.prepare(context) else NovaDownloadFolder.root()
            val translation = File(root, NovaDownloadFolder.TRANSLATION)
            val target = GemmaTextStoragePolicy.targetAt(root)
            val directory = requireNotNull(target.parentFile)
            require(root.canonicalFile == File(android.os.Environment.getExternalStorageDirectory().canonicalFile, NovaDownloadFolder.NAME))
            require(translation.canonicalFile == File(root.canonicalFile, NovaDownloadFolder.TRANSLATION))
            require(directory.canonicalFile == File(translation.canonicalFile, GemmaTextStoragePolicy.DIRECTORY))
            if (create) require((directory.isDirectory || directory.mkdirs()) && directory.canRead() && directory.canWrite())
            require(target.canonicalFile == File(directory.canonicalFile, target.name))
            target
        }.getOrNull()
    }

    fun file(context: Context): File {
        val persistent = persistentFile(context)
        return if (persistent != null && persistent.exists()) persistent else legacyFile(context)
    }
    fun prefs(context: Context) = context.getSharedPreferences(WORK, Context.MODE_PRIVATE)
    val activity = MutableStateFlow("")
    val available = MutableStateFlow(false)
    val selected = MutableStateFlow("fast")
    private val verifyLock = Mutex()
    fun supported() = Build.VERSION.SDK_INT >= 29 && "arm64-v8a" in Build.SUPPORTED_ABIS
    @Volatile private var verifiedInProcess: String? = null
    private fun fingerprint(file: File) = listOf(SHA, file.absolutePath, file.length(), file.lastModified()).joinToString(":")
    fun markVerified(context: Context) {
        val fingerprint = fingerprint(file(context))
        verifiedInProcess = fingerprint
        prefs(context).edit().putString("verified", fingerprint).apply()
        available.value = supported()
        refreshMode(context)
    }
    suspend fun verifyLocal(context: Context): Boolean = withContext(Dispatchers.IO) {
        verifyLock.withLock {
            val target = file(context)
            val ok = try {
                target.isFile && target.length() in 1L..GemmaTextStoragePolicy.MAX_BYTES &&
                    (verifiedInProcess == fingerprint(target) ||
                        (target == legacyFile(context) && prefs(context).getString("verified", null) == fingerprint(target)) ||
                        target.inputStream().use { GemmaTextStorage.digest(it) } == SHA)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { LocalFailurePolicy.report("verifyLocal", error); false }
            if (ok) markVerified(context) else {
                verifiedInProcess = null
                prefs(context).edit().remove("verified").apply()
                available.value = false
                refreshMode(context)
            }
            ok
        }
    }
    fun mode(context: Context) = TranslatorChoice.resolve(prefs(context).getString("mode", null), available.value)

    @Synchronized fun refreshMode(context: Context) {
        selected.value = mode(context)
    }

    suspend fun selectedAndVerified(context: Context): Boolean {
        if (!supported() || prefs(context).getString("mode", null) == "fast") return false
        return verifyLocal(context) && mode(context) != "fast"
    }

    @Synchronized fun setMode(context: Context, mode: String) {
        require(mode in setOf("fast", "pro", "auto"))
        prefs(context).edit().putString("mode", mode).apply()
        selected.value = mode
    }
    fun syncIfNeeded(context: Context, folder: String?) {
        refreshMode(context)
        if (!supported()) return
        val persistent = persistentFile(context)
        // Startup/permission checks never initiate a multi-GB network transfer.
        // Re-check the installed file once per process; local discovery is unique work.
        if (persistent != null && persistent.isFile && verifiedInProcess == fingerprint(persistent)) return
        if (persistent != null || folder != null || legacyFile(context).isFile)
            enqueue(context, allowNetwork = false)
    }
    fun enqueue(context: Context, allowNetwork: Boolean = true) {
        val request = androidx.work.OneTimeWorkRequest.Builder(GemmaTextWorker::class.java)
            .setInputData(androidx.work.workDataOf("allow_network" to allowNetwork))
            .setConstraints(androidx.work.Constraints.Builder()
                .setRequiresStorageNotLow(true).build()).build()
        androidx.work.WorkManager.getInstance(context).enqueueUniqueWork(
            WORK, if (allowNetwork) androidx.work.ExistingWorkPolicy.APPEND_OR_REPLACE
            else androidx.work.ExistingWorkPolicy.KEEP, request)
    }
}

class GemmaTextWorker(context: Context, params: androidx.work.WorkerParameters) :
    androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        downloadOrRestore()
    } catch (cancelled: CancellationException) {
        GemmaTextPack.activity.value = "دانلود یا بازیابی مترجم متوقف شد؛ فایل موقت محفوظ است"
        throw cancelled
    } catch (error: SecurityException) { LocalFailurePolicy.report("doWork", error);
        downloadFailure("دسترسی پوشه مترجم برقرار نیست")
    } catch (error: java.io.IOException) { LocalFailurePolicy.report("doWork", error);
        downloadFailure("خطای خواندن، نوشتن یا ارتباط دانلود مترجم؛ فایل موقت محفوظ است", retryable = true)
    } catch (error: IllegalArgumentException) { LocalFailurePolicy.report("doWork", error);
        downloadFailure("مسیر یا اطلاعات فایل مترجم نامعتبر است")
    }

    private fun downloadFailure(message: String, retryable: Boolean = false): Result {
        GemmaTextPack.activity.value = message
        return if (retryable && runAttemptCount < 3) Result.retry()
        else Result.failure(androidx.work.workDataOf("error" to message))
    }

    private suspend fun downloadOrRestore(): Result = withContext(Dispatchers.IO) {
        val canDownload = inputData.getBoolean("allow_network", false)
        val app = applicationContext as com.example.novaaiagent.NovaApp
        if (NovaDownloadFolder.hasAccess(applicationContext))
            app.localInferenceEngine.configureDefaultBackupFolder(syncTranslation = false)
        val persistent = GemmaTextPack.persistentFile(applicationContext, create = true)
        val target = persistent ?: GemmaTextPack.legacyFile(applicationContext)
        GemmaTextPack.activity.value = "در حال بررسی فایل مترجم"
        if (target.isFile && GemmaTextPack.verifyLocal(applicationContext)) return@withContext finishInstalled(target)
        if (target.exists()) return@withContext Result.failure(androidx.work.workDataOf(
            "storage" to "INVALID_OR_UNAVAILABLE", "error" to "فایل هم‌نام قابل تأیید نیست؛ فایل حذف نشد"))
        val restored = GemmaTextStorage.restore(applicationContext, target)
        if (restored == ModelRestoreResult.RESTORED) {
            GemmaTextPack.markVerified(applicationContext)
            return@withContext finishInstalled(target)
        }
        if (!GemmaTextStoragePolicy.shouldDownload(canDownload, localVerified = false, restore = restored)) {
            GemmaTextPack.activity.value = if (restored == ModelRestoreResult.INVALID_OR_UNAVAILABLE)
                "فایل محلی معتبر یا قابل خواندن نبود؛ دانلود شروع نشد"
            else "مترجم نصب نیست"
            return@withContext Result.success(androidx.work.workDataOf("storage" to restored.name))
        }
        if (persistent == null) return@withContext Result.failure(androidx.work.workDataOf(
            "storage" to "PERMISSION_REQUIRED", "error" to "دسترسی پوشه مترجم لازم است"))
        val targetParent = target.parentFile ?: return@withContext downloadFailure("مسیر پوشه مترجم معتبر نیست")
        val part = File(target.path + ".part")
        if (part.canonicalFile != File(targetParent.canonicalFile, part.name))
            return@withContext Result.failure(androidx.work.workDataOf("storage" to "INVALID_OR_UNAVAILABLE"))
        val legacyPart = File(GemmaTextPack.legacyFile(applicationContext).path + ".part")
        if (!part.exists() && !File(part.path + ".rejected").exists() && legacyPart.isFile) {
            // Preserve the old partial until the new copy is completely staged.
            if (targetParent.usableSpace < legacyPart.length()) return@withContext Result.failure(
                androidx.work.workDataOf("error" to "فضای ذخیره‌سازی کافی نیست"))
            val staging = File.createTempFile("nova-translate-", ".resuming", targetParent)
            try {
                legacyPart.inputStream().use { input -> staging.outputStream().use { output -> GemmaTextStorage.digest(input, output) } }
                if (staging.length() != legacyPart.length() || part.exists()) return@withContext Result.failure()
                java.nio.file.Files.move(staging.toPath(), part.toPath())
            } finally { staging.delete() }
        }
        // A transfer interrupted just before final verification can be published entirely offline.
        if (part.isFile && part.length() in 1L..GemmaTextStoragePolicy.MAX_BYTES &&
            part.inputStream().use { GemmaTextStorage.digest(it) } == GemmaTextPack.SHA) {
            if (target.exists()) return@withContext Result.failure()
            java.nio.file.Files.move(part.toPath(), target.toPath())
            GemmaTextPack.markVerified(applicationContext)
            return@withContext finishInstalled(target)
        }
        if (part.length() > GemmaTextStoragePolicy.MAX_BYTES)
            return@withContext rejectPart(part)
        if (targetParent.usableSpace + part.length() < 2_250_000_000L)
            return@withContext Result.failure(androidx.work.workDataOf("error" to "فضای ذخیره‌سازی کافی نیست"))
        GemmaTextPack.activity.value = "در حال دانلود مترجم"
        val client = okhttp3.OkHttpClient.Builder().followSslRedirects(false)
            .readTimeout(90, java.util.concurrent.TimeUnit.SECONDS).build()
        try {
            val offset = part.length()
            val request = okhttp3.Request.Builder().url(GemmaTextPack.URL)
                .header("Accept-Encoding", "identity").apply {
                    if (offset > 0) header("Range", "bytes=$offset-")
                }.build()
            val call = client.newCall(request)
            val cancellation = launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                try { kotlinx.coroutines.awaitCancellation() } finally { call.cancel() }
            }
            try {
                call.execute().use { response ->
                    if (offset > 0 && response.code == 416) return@withContext rejectPart(part)
                    if (!response.isSuccessful) throw java.io.IOException("HTTP ${response.code}")
                    val append = response.code == 206
                    if (offset > 0 && response.code == 200) return@withContext rejectPart(part)
                    if (!append && response.code != 200) throw java.io.IOException("Unexpected download response")
                    if (append && response.header("Content-Range")?.startsWith("bytes $offset-") != true)
                        throw java.io.IOException("Range")
                    GemmaTextStoragePolicy.requireDownloadBody(response.body).byteStream().use { input ->
                        java.io.FileOutputStream(part, append).use { output ->
                            val buffer = ByteArray(128 * 1024)
                            var total = if (append) offset else 0L
                            var last = -1L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                if (total > 2_100_000_000L) {
                                     return@withContext rejectPart(part)
                                 }
                                output.write(buffer, 0, n)
                                if (total / 8_000_000 > last) {
                                    last = total / 8_000_000
                                    setProgress(androidx.work.workDataOf("mb" to total / 1_000_000))
                                }
                            }
                        }
                    }
                }
            } finally { cancellation.cancel() }
            val hash = java.security.MessageDigest.getInstance("SHA-256")
            part.inputStream().use { stream ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = stream.read(buffer)
                    if (n < 0) break
                    hash.update(buffer, 0, n)
                }
            }
            if (hash.digest().joinToString("") { "%02x".format(it) } != GemmaTextPack.SHA) {
                return@withContext rejectPart(part)
            }
            if (target.exists()) return@withContext Result.failure(androidx.work.workDataOf("storage" to "INVALID_OR_UNAVAILABLE"))
            java.nio.file.Files.move(part.toPath(), target.toPath())
            GemmaTextPack.markVerified(applicationContext)
            finishInstalled(target)
        } catch (error: java.io.IOException) { LocalFailurePolicy.report("downloadOrRestore", error);
            downloadFailure("دانلود مترجم کامل نشد؛ فایل موقت محفوظ است", retryable = true)
        }
    }

    private fun rejectPart(part: File): Result {
        GemmaTextStoragePolicy.quarantine(part)
        return downloadFailure("فایل قبلی جداگانه حفظ شد. برای دریافت از ابتدا دوباره دانلود را بزنید.")
    }

    private suspend fun finishInstalled(target: File): Result {
        val backup = GemmaTextStorage.backup(applicationContext, target)
        GemmaTextPack.activity.value = when (backup) {
            ModelBackupResult.SAVED -> "مترجم نصب است و نسخه ماندگار آن در پوشه گوشی ذخیره شد"
            ModelBackupResult.NOT_CONFIGURED -> "مترجم نصب است؛ برای حفظ پس از حذف برنامه، پوشه ماندگار انتخاب کن"
            ModelBackupResult.FAILED -> "مترجم نصب است؛ ذخیره نسخه ماندگار ناموفق بود. پوشه یا فضای آزاد را بررسی کن"
        }
        return Result.success(androidx.work.workDataOf("storage" to backup.name))
    }
}


internal object GemmaTextStoragePolicy {
    const val DIRECTORY = "TranslateGemma"
    const val FILE_NAME = "translate-4b-int4-v1.litertlm"
    const val ORIGINAL_NAME = "translategemma-4b-it-int4-generic.litertlm"
    fun targetAt(root: File) = File(File(File(root, NovaDownloadFolder.TRANSLATION), DIRECTORY), FILE_NAME)
    const val MAX_BYTES = 2_100_000_000L
    fun quarantine(part: File): File {
        require(part.isFile && part.name.endsWith(".part") && part.canonicalFile == File(part.parentFile!!.canonicalFile, part.name))
        val rejected = File(part.path + ".rejected")
        val destination = if (rejected.exists()) File(part.path + "." + java.util.UUID.randomUUID() + ".rejected") else rejected
        java.nio.file.Files.move(part.toPath(), destination.toPath())
        return destination
    }

    fun matches(name: String) = name == FILE_NAME || name == ORIGINAL_NAME

    /** Reject missing or known-empty responses before opening the partial destination. */
    fun requireDownloadBody(body: okhttp3.ResponseBody?): okhttp3.ResponseBody =
        body?.takeIf { it.contentLength() != 0L }
            ?: throw java.io.IOException("Missing or empty translation download body")
    fun shouldSync(folder: String?, installed: Boolean, savedFolder: String?) =
        folder != null && (!installed || folder != savedFolder)
    fun shouldDownload(allowNetwork: Boolean, localVerified: Boolean, restore: ModelRestoreResult = ModelRestoreResult.NOT_FOUND) =
        allowNetwork && !localVerified && restore == ModelRestoreResult.NOT_FOUND
}

private object GemmaTextStorage {
    private val columns = arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
    suspend fun digest(input: InputStream, output: OutputStream? = null): String {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(256 * 1024)
        var total = 0L
        while (true) {
            currentCoroutineContext().ensureActive()
            val n = input.read(buffer)
            if (n < 0) break
            if (n == 0) continue
            total += n
            if (total > GemmaTextStoragePolicy.MAX_BYTES) throw java.io.IOException("Invalid translation pack size")
            hash.update(buffer, 0, n)
            output?.write(buffer, 0, n)
        }
        output?.flush()
        return hash.digest().joinToString("") { "%02x".format(it) }
    }

    private fun engine(context: Context) = (context.applicationContext as com.example.novaaiagent.NovaApp).localInferenceEngine
    private fun tree(context: Context): Uri? {
        val uri = engine(context).backupFolder.value?.let(Uri::parse) ?: return null
        if (NovaDownloadFolder.isDefault(uri)) {
            check(NovaDownloadFolder.hasAccess(context))
            return uri
        }
        require(uri.authority == "com.android.externalstorage.documents" && DocumentsContract.isTreeUri(uri))
        require(context.contentResolver.persistedUriPermissions.any { p -> p.uri == uri && p.isReadPermission && p.isWritePermission })
        return uri
    }

    private suspend fun copyVerified(source: InputStream, target: File): Boolean {
        if (target.exists()) return false
        val targetParent = target.parentFile ?: return false
        val staging = File.createTempFile("nova-translate-", ".restoring", targetParent)
        try {
            val actual = staging.outputStream().use { digest(source, it) }
            if (actual != GemmaTextPack.SHA || target.exists()) return false
            java.nio.file.Files.move(staging.toPath(), target.toPath())
            return true
        } finally { staging.delete() }
    }

    suspend fun restore(context: Context, target: File): ModelRestoreResult {
        val targetParent = target.parentFile ?: return ModelRestoreResult.INVALID_OR_UNAVAILABLE
        val legacy = GemmaTextPack.legacyFile(context)
        var legacyFound = false
        if (legacy != target && legacy.isFile) {
            legacyFound = true
            if (targetParent.usableSpace < legacy.length()) return ModelRestoreResult.INVALID_OR_UNAVAILABLE
            try {
                if (legacy.inputStream().use { copyVerified(it, target) }) return ModelRestoreResult.RESTORED
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { LocalFailurePolicy.report("restore", error); return ModelRestoreResult.INVALID_OR_UNAVAILABLE }
        }
        val folder = try { tree(context) } catch (error: Exception) { LocalFailurePolicy.report("restore", error); return ModelRestoreResult.INVALID_OR_UNAVAILABLE }
            ?: return if (legacyFound) ModelRestoreResult.INVALID_OR_UNAVAILABLE else ModelRestoreResult.NOT_FOUND
        val resolver = context.contentResolver
        return try {
            val scan = engine(context).scanSharedFolder(folder)
            val candidates = scan.files.filter { GemmaTextStoragePolicy.matches(it.name) }
            if (candidates.isEmpty()) return if (scan.truncated || legacyFound) ModelRestoreResult.INVALID_OR_UNAVAILABLE else ModelRestoreResult.NOT_FOUND
            for (candidate in candidates) {
                if (candidate.sizeBytes > GemmaTextStoragePolicy.MAX_BYTES || candidate.sizeBytes == 0L) continue
                if (targetParent.usableSpace < 2_100_000_000L) return ModelRestoreResult.INVALID_OR_UNAVAILABLE
                GemmaTextPack.activity.value = "در حال بازیابی مترجم از پوشه گوشی"
                if (resolver.openInputStream(candidate.uri)?.use { copyVerified(it, target) } == true) {
                    GemmaTextPack.activity.value = "مترجم از پوشه گوشی بازیابی شد؛ دانلود لازم نیست"
                    return ModelRestoreResult.RESTORED
                }
            }
            ModelRestoreResult.INVALID_OR_UNAVAILABLE
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { LocalFailurePolicy.report("restore", error); ModelRestoreResult.INVALID_OR_UNAVAILABLE }
    }

    suspend fun backup(context: Context, source: File): ModelBackupResult {
        val folder = try { tree(context) } catch (error: Exception) { LocalFailurePolicy.report("backup", error); return ModelBackupResult.FAILED }
            ?: return ModelBackupResult.NOT_CONFIGURED
        val resolver = context.contentResolver
        var created: Uri? = null
        var saved = false
        try {
            if (NovaDownloadFolder.isDefault(folder)) {
                val target = GemmaTextPack.persistentFile(context, create = true) ?: return ModelBackupResult.FAILED
                saved = if (target.isFile) {
                    if (target.canonicalFile == source.canonicalFile) GemmaTextPack.verifyLocal(context)
                    else target.inputStream().use { digest(it) } == GemmaTextPack.SHA
                } else source.inputStream().use { copyVerified(it, target) }
                return if (saved) ModelBackupResult.SAVED else ModelBackupResult.FAILED
            }
            val scan = engine(context).scanSharedFolder(folder)
            val matches = scan.files.filter { GemmaTextStoragePolicy.matches(it.name) }
            for (candidate in matches) {
                if (candidate.sizeBytes >= 0 && candidate.sizeBytes != source.length()) continue
                if (resolver.openInputStream(candidate.uri)?.use { digest(it) } == GemmaTextPack.SHA) {
                    saved = true
                    return ModelBackupResult.SAVED
                }
            }
            // Never overwrite an existing file with the same name, even if it is corrupt.
            if (scan.truncated || matches.any { it.name == GemmaTextStoragePolicy.FILE_NAME })
                return ModelBackupResult.FAILED
            if (source.inputStream().use { digest(it) } != GemmaTextPack.SHA)
                return ModelBackupResult.FAILED
            GemmaTextPack.activity.value = "در حال ذخیره نسخه ماندگار مترجم در پوشه گوشی"
            val root = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
            val uri = DocumentsContract.createDocument(resolver, root, "application/octet-stream", GemmaTextStoragePolicy.FILE_NAME)
                ?: return ModelBackupResult.FAILED
            created = uri
            // Some providers append a suffix for conflicts. Do not adopt that file as the backup.
            val name = resolver.query(uri, columns, null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
            if (name != GemmaTextStoragePolicy.FILE_NAME) return ModelBackupResult.FAILED
            val copied = resolver.openOutputStream(uri, "w")?.use { out -> source.inputStream().use { digest(it, out) } }
            if (copied != GemmaTextPack.SHA || resolver.openInputStream(uri)?.use { digest(it) } != GemmaTextPack.SHA)
                return ModelBackupResult.FAILED
            saved = true
            return ModelBackupResult.SAVED
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { LocalFailurePolicy.report("backup", error); return ModelBackupResult.FAILED }
        finally {
            if (saved) GemmaTextPack.prefs(context).edit().putString("saved_folder", folder.toString()).apply()
            else {
                GemmaTextPack.prefs(context).edit().remove("saved_folder").apply()
                created?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
            }
        }
    }
}


internal enum class GemmaTextUnavailable(val descriptionFa: String) {
    FAST_MODE("حالت سبک انتخاب شده"),
    BUSY("مترجم حرفه‌ای در حال انجام درخواست دیگری است"),
    UNSUPPORTED("مترجم حرفه‌ای روی این دستگاه پشتیبانی نمی‌شود"),
    MODEL_MISSING("فایل مترجم حرفه‌ای نصب نیست"),
    MODEL_NOT_READY("فایل مترجم حرفه‌ای معتبر یا آماده نیست"),
    INITIALIZATION_ERROR("راه‌اندازی مترجم حرفه‌ای ناموفق بود"),
    LOW_MEMORY("حافظه آزاد برای مترجم حرفه‌ای کافی نیست"),
    TEXT_POLICY("متن برای اجرای مترجم حرفه‌ای مناسب نیست"),
    INVALID_OUTPUT("خروجی مترجم حرفه‌ای معتبر نبود"),
    RUNTIME_ERROR("خطای اجرای مترجم حرفه‌ای"),
    NATIVE_ERROR("موتور بومی مترجم حرفه‌ای در دسترس نیست");

    fun status(fallbackReady: Boolean): String =
        if (fallbackReady) "$descriptionFa؛ استفاده از ML Kit" else "$descriptionFa؛ جایگزین آفلاین آماده نیست"
}

private sealed interface GemmaTextAttempt {
    data class Translated(val text: String) : GemmaTextAttempt
    data class Unavailable(val reason: GemmaTextUnavailable) : GemmaTextAttempt
}

internal object GemmaTextPolicy {
    const val MIN_AVAILABLE_BYTES = 6_000_000_000L
    fun rejection(mode: String, text: String, available: Long, lowMemory: Boolean = false): GemmaTextUnavailable? = when {
        mode == "fast" -> GemmaTextUnavailable.FAST_MODE
        lowMemory || available < MIN_AVAILABLE_BYTES -> GemmaTextUnavailable.LOW_MEMORY
        !(mode == "pro" || (mode == "auto" && text.trim().length >= 36)) ||
            text.isBlank() || text.length > 700 || '<' in text || '>' in text -> GemmaTextUnavailable.TEXT_POLICY
        else -> null
    }

    fun eligible(mode: String, text: String, available: Long): Boolean =
        rejection(mode, text, available) == null

    fun prompt(text: String, english: Boolean): String {
        require('<' !in text && '>' !in text)
        val pair = if (english) "fa" to "en" else "en" to "fa"
        return "<src>${pair.first}</src><dst>${pair.second}</dst><text>$text</text>"
    }

    fun valid(source: String, value: String, english: Boolean): Boolean {
        fun digits(s: String) = Regex("[0-9۰-۹٠-٩]+").findAll(s)
            .map { it.value.map(Char::digitToInt) }.toList()
        val fa = value.any { it.isLetter() && it in '\u0600'..'\u06ff' }
        return value.isNotBlank() && value.length <= source.length * 5 + 100 &&
            '<' !in value && '>' !in value && digits(source) == digits(value) &&
            (if (english) !fa && value.any { it in 'a'..'z' || it in 'A'..'Z' } else fa)
    }
}

private class GemmaRuntimeFailure(val reason: GemmaTextUnavailable, val availableMemoryMb: Long? = null) :
    IllegalStateException(reason.name)

private object GemmaTextRuntime {
    private val lock = Mutex()
    private const val PROBE_TIMEOUT_MS = 120_000L

    suspend fun run(context: Context, text: String, english: Boolean, forceAdvanced: Boolean = false): GemmaTextAttempt {
        val mode = GemmaTextPack.mode(context)
        if (mode == "fast") return GemmaTextAttempt.Unavailable(GemmaTextUnavailable.FAST_MODE)
        val effectiveMode = if (forceAdvanced) "pro" else mode
        // Reject ineligible text before loading a multi-GB model.
        GemmaTextPolicy.rejection(effectiveMode, text, Long.MAX_VALUE)?.let { return GemmaTextAttempt.Unavailable(it) }
        return try {
            GemmaTextAttempt.Translated(withEngine(context) { engine -> translate(engine, text, english) })
        } catch (cancelled: CancellationException) {
            GemmaTextPack.activity.value = "ترجمه متوقف شد"
            throw cancelled
        } catch (failure: GemmaRuntimeFailure) {
            GemmaTextAttempt.Unavailable(failure.reason)
        }
    }

    // Both directions use one initialization, but each uses a fresh conversation.
    suspend fun probe(context: Context): BridgeProbeResult = try {
        withTimeoutOrNull(PROBE_TIMEOUT_MS) {
            withEngine(context) { engine ->
                BridgeProbePolicy.run(timeoutMillis = PROBE_TIMEOUT_MS) { text, english ->
                    translate(engine, text, english)
                }
            }
        } ?: BridgeProbeResult(BridgeProbeStatus.TIMEOUT)
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (failure: GemmaRuntimeFailure) {
        BridgeProbeResult(
            if (failure.reason == GemmaTextUnavailable.INVALID_OUTPUT) BridgeProbeStatus.INVALID_OUTPUT else BridgeProbeStatus.ERROR,
            diagnosticCode = failure.reason.name, availableMemoryMb = failure.availableMemoryMb)
    }

    private suspend fun <T> withEngine(context: Context, operation: suspend (com.google.ai.edge.litertlm.Engine) -> T): T {
        if (!lock.tryLock()) throw GemmaRuntimeFailure(GemmaTextUnavailable.BUSY)
        var initialized = false
        var availableMb: Long? = null
        try {
            return withContext(Dispatchers.IO) {
                if (!GemmaTextPack.supported()) throw GemmaRuntimeFailure(GemmaTextUnavailable.UNSUPPORTED)
                if (!GemmaTextPack.file(context).isFile) throw GemmaRuntimeFailure(GemmaTextUnavailable.MODEL_MISSING)
                if (!GemmaTextPack.verifyLocal(context)) throw GemmaRuntimeFailure(GemmaTextUnavailable.MODEL_NOT_READY)
                val manager = context.getSystemService(ActivityManager::class.java)
                    ?: throw GemmaRuntimeFailure(GemmaTextUnavailable.NATIVE_ERROR)
                val info = ActivityManager.MemoryInfo()
                manager.getMemoryInfo(info)
                availableMb = info.availMem / 1_000_000L
                if (info.lowMemory || info.availMem < GemmaTextPolicy.MIN_AVAILABLE_BYTES)
                    throw GemmaRuntimeFailure(GemmaTextUnavailable.LOW_MEMORY, availableMb)
                currentCoroutineContext().ensureActive()
                GemmaTextPack.activity.value = "در حال آماده‌سازی TranslateGemma"
                val config = com.google.ai.edge.litertlm.EngineConfig(modelPath = GemmaTextPack.file(context).absolutePath)
                com.google.ai.edge.litertlm.Engine(config).use { engine ->
                    engine.initialize()
                    initialized = true
                    currentCoroutineContext().ensureActive()
                    GemmaTextPack.activity.value = "در حال ترجمه با TranslateGemma"
                    operation(engine)
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (failure: GemmaRuntimeFailure) { throw failure }
        catch (error: OutOfMemoryError) { LocalFailurePolicy.report("gemma_probe_memory", error); throw GemmaRuntimeFailure(GemmaTextUnavailable.LOW_MEMORY, availableMb) }
        catch (error: LinkageError) { LocalFailurePolicy.report("gemma_probe_native", error); throw GemmaRuntimeFailure(GemmaTextUnavailable.NATIVE_ERROR) }
        catch (error: Exception) {
            LocalFailurePolicy.report("gemma_probe_runtime", error)
            throw GemmaRuntimeFailure(if (initialized) GemmaTextUnavailable.RUNTIME_ERROR else GemmaTextUnavailable.INITIALIZATION_ERROR)
        } finally { lock.unlock() }
    }

    private suspend fun translate(engine: com.google.ai.edge.litertlm.Engine, text: String, english: Boolean): String {
        currentCoroutineContext().ensureActive()
        val result = engine.createConversation().use { chat ->
            chat.sendMessage(GemmaTextPolicy.prompt(text, english)).toString().trim()
        }
        currentCoroutineContext().ensureActive()
        if (!GemmaTextPolicy.valid(text, result, english)) throw GemmaRuntimeFailure(GemmaTextUnavailable.INVALID_OUTPUT)
        return result
    }
}
