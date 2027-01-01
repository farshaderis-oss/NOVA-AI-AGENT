package com.example.novaaiagent.feature.voice

import com.example.novaaiagent.ui.components.novaWaterPanel
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import com.example.novaaiagent.ui.components.NovaGlassButton as Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import com.example.novaaiagent.ui.components.NovaGlassOutlinedButton as OutlinedButton
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.platform.NovaPermissions
import com.example.novaaiagent.ui.components.StatusPill
import com.example.novaaiagent.ui.theme.NovaAmber
import com.example.novaaiagent.ui.theme.NovaBlue
import com.example.novaaiagent.ui.theme.NovaRed
import com.example.novaaiagent.ui.theme.NovaTeal
import com.example.novaaiagent.ui.theme.NovaViolet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveVoiceScreen(
    stateHolder: NovaStateHolder,
    language: AppLanguage,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val voice by stateHolder.voiceState.collectAsStateWithLifecycle()
    val settings by stateHolder.settings.collectAsStateWithLifecycle()
    val availability by stateHolder.voiceAvailability.collectAsStateWithLifecycle()
    val localStatus by stateHolder.localEngineStatus.collectAsStateWithLifecycle()
    val liveAvailable = stateHolder.chatCapabilities(settings, localStatus.loadedModelName != null, availability).liveVoice
    val isFa = language == AppLanguage.FA
    LaunchedEffect(liveAvailable) {
        if (!liveAvailable) {
            stateHolder.stopVoiceSession()
            onBack()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        stateHolder.setVoicePermission(granted)
        stateHolder.refreshVoiceDiagnostics()
    }

    LaunchedEffect(language) {
        stateHolder.setVoicePermission(
            NovaPermissions.isGranted(context, Manifest.permission.RECORD_AUDIO)
        )
        while (true) {
            stateHolder.refreshVoiceDiagnostics()
            kotlinx.coroutines.delay(2000)
        }
    }

    BackHandler {
        if (voice.isSpeaking) {
            stateHolder.stopVoiceSpeaking()
        } else {
            onBack()
        }
    }

    val transition = rememberInfiniteTransition(label = "voice_idle_pulse")
    val idlePulse by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.55f,
        animationSpec = infiniteRepeatable(
            animation = tween(850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idlePulse"
    )

    val liveAmp = if (voice.isListening) {
        (0.28f + voice.rmsLevel * 0.72f).coerceIn(0.28f, 1.0f)
    } else if (voice.isSpeaking) {
        0.45f + idlePulse * 0.5f
    } else {
        idlePulse * 0.45f
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text(if (isFa) "مکالمه صوتی زنده" else "Live Voice") },
                actions = {
                    StatusPill(
                        text = if (voice.permissionGranted) {
                            if (isFa) "میکروفون مجاز" else "Mic Allowed"
                        } else {
                            if (isFa) "نیازمند مجوز" else "Permission Needed"
                        },
                        containerColor = if (voice.permissionGranted) NovaTeal.copy(alpha = 0.16f) else NovaAmber.copy(alpha = 0.18f),
                        contentColor = if (voice.permissionGranted) NovaTeal else NovaAmber
                    )
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = voice.selectedLanguage == AppLanguage.FA,
                        onClick = {
                            stateHolder.setLanguage(AppLanguage.FA)
                            stateHolder.refreshVoiceDiagnostics()
                        },
                        label = { Text("فارسی (FA)") }
                    )
                    FilterChip(
                        selected = voice.selectedLanguage == AppLanguage.EN,
                        onClick = {
                            stateHolder.setLanguage(AppLanguage.EN)
                            stateHolder.refreshVoiceDiagnostics()
                        },
                        label = { Text("English (EN)") }
                    )
                }

                val diagnostic = if (isFa) voice.diagnosticMessageFa else voice.diagnosticMessageEn
                if (diagnostic.isNotBlank()) {
                    Surface(
                        color = NovaAmber.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = diagnostic,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaAmber,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(76.dp)
                ) {
                    val factors = listOf(0.55f, 0.9f, 0.7f, 1.0f, 0.65f, 0.85f, 0.5f)
                    factors.forEach { base ->
                        val heightDp = (14f + 58f * base * liveAmp).coerceIn(12f, 74f)
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height(heightDp.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(
                                    Brush.verticalGradient(
                                        if (voice.isSpeaking) listOf(NovaTeal, NovaBlue) else listOf(NovaBlue, NovaViolet)
                                    )
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = when {
                        voice.isSpeaking -> if (isFa) "دستیار در حال پاسخ صوتی…" else "Assistant speaking…"
                        else -> if (isFa) voice.statusFa else voice.statusEn
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 23)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isFa) "گفتار تشخیص‌داده‌شده:" else "Recognized speech:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = voice.transcript.ifEmpty {
                                if (isFa) "برای شروع صحبت، دکمه میکروفون پایین را لمس کنید." else "Tap the microphone below and speak."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (voice.lastReply.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isFa) "آخرین پاسخ NOVA:" else "Last NOVA reply:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = voice.lastReply,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (voice.isSpeaking) {
                    OutlinedButton(
                        onClick = { stateHolder.stopVoiceSpeaking() },
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isFa) "قطع فوری صدا (Barge-in)" else "Stop Speaking (Barge-in)")
                    }
                }
                if (!voice.permissionGranted) {
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Text(if (isFa) "درخواست مجوز میکروفون" else "Grant Microphone Permission")
                    }
                }
                Surface(
                    onClick = {
                        if (!voice.permissionGranted) {
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            stateHolder.toggleVoiceListening()
                        }
                    },
                    shape = CircleShape,
                    color = if (voice.isListening) NovaRed else NovaBlue,
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (voice.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = "Toggle Voice",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }
        }
    }
}
