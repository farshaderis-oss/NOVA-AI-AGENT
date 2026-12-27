package com.example.novaaiagent.feature.localmodels

import androidx.activity.compose.BackHandler
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.platform.localai.LocalEngineStatus
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaTeal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalModelsScreen(
    stateHolder: NovaStateHolder,
    language: AppLanguage,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isFa = language == AppLanguage.FA
    val status by stateHolder.localEngineStatus.collectAsStateWithLifecycle()
    val models by stateHolder.localModels.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        stateHolder.refreshLocalModels()
    }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = resolveDisplayName(context, uri) ?: "model.task"
            stateHolder.importLocalModel(uri, fileName)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(if (isFa) "مدل‌های آفلاین (MediaPipe)" else "Offline Models (MediaPipe)") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                EngineStatusCard(status = status, isFa = isFa)
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { modelPicker.launch(arrayOf("*/*")) },
                        enabled = !status.isBusy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null)
                        Spacer(modifier = Modifier.height(0.dp))
                        Text(if (isFa) " ورود فایل .task / .bin" else " Import .task / .bin")
                    }
                    if (status.loadedModelPath != null) {
                        OutlinedButton(
                            onClick = { stateHolder.unloadLocalModel() },
                            enabled = !status.isBusy
                        ) {
                            Icon(Icons.Rounded.Stop, contentDescription = null)
                            Text(if (isFa) " آزادسازی" else " Unload")
                        }
                    }
                }
            }

            item {
                Text(
                    text = if (isFa) "مدل‌های ذخیره‌شده روی دستگاه" else "Imported On-Device Models",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            if (models.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (isFa) {
                                    "هنوز مدلی وارد نشده است. فایل‌های Gemma 3 1B IT (.task یا .bin) را از حافظه دستگاه انتخاب کنید."
                                } else {
                                    "No models imported yet. Select a compatible .task or .bin model such as Gemma 3 1B IT."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(models, key = { it.path }) { model ->
                    val isLoaded = status.loadedModelPath == model.path
                    Surface(
                        color = if (isLoaded) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(model.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${model.sizeMb} MB" + if (isLoaded) {
                                        if (isFa) " • فعال در RAM" else " • Loaded in RAM"
                                    } else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isLoaded) NovaTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                if (!isLoaded) {
                                    IconButton(
                                        onClick = { stateHolder.loadLocalModel(model.path) },
                                        enabled = !status.isBusy
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Load model")
                                    }
                                }
                                IconButton(
                                    onClick = { stateHolder.deleteLocalModel(model.path) },
                                    enabled = !status.isBusy
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete model")
                                }
                            }
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isFa) "مدل‌های پیشنهادی آفلاین" else "Suggested Offline Models",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "• Gemma 3 1B IT (int4 .task, ~529 MB) — مناسب گوشی‌های ۴GB+ RAM",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• Gemma 2 2B IT (int4 .bin, ~1.3 GB) — نیازمند ۶GB+ RAM",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = if (isFa) {
                                "نکته: اجرای آفلاین نیازمند پردازنده arm64-v8a است. روی شبیه‌سازهای x86_64 می‌توانید از OpenRouter یا سرور محلی Ollama استفاده کنید."
                            } else {
                                "Note: On-device inference requires arm64-v8a hardware. On x86_64 emulators, use OpenRouter or a local Ollama server."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineStatusCard(status: LocalEngineStatus, isFa: Boolean) {
    val usedMb = (status.totalRamMb - status.availableRamMb).coerceAtLeast(0L)
    val ramProgress = if (status.totalRamMb > 0L) (usedMb.toFloat() / status.totalRamMb.toFloat()).coerceIn(0f, 1f) else 0f

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = if (status.isArm64Supported) NovaTeal else NovaAmber
                )
                Text(
                    text = if (status.isArm64Supported) {
                        if (isFa) "معماری arm64-v8a پشتیبانی می‌شود" else "arm64-v8a supported"
                    } else {
                        if (isFa) "هشدار: دستگاه non-arm64 (حالت fallback)" else "Warning: non-arm64 device (fallback mode)"
                    },
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(
                text = if (isFa) status.messageFa else status.messageEn,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (status.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(
                    progress = { ramProgress },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Text(
                text = if (isFa) {
                    "حافظه آزاد RAM: ${status.availableRamMb} MB از ${status.totalRamMb} MB"
                } else {
                    "Available RAM: ${status.availableRamMb} MB / ${status.totalRamMb} MB"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else null
        }
    }.getOrNull()
}
