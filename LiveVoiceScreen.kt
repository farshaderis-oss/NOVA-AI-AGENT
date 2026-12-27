package com.example.novaaiagent.feature.voice

import androidx.activity.compose.BackHandler
import android.Manifest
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
    val isFa = language == AppLanguage.FA

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        stateHolder.setVoicePermission(granted)
    }

    LaunchedEffect(Unit) {
        stateHolder.setVoicePermission(
            NovaPermissions.isGranted(context, Manifest.permission.RECORD_AUDIO)
        )
    }

    val transition = rememberInfiniteTransition(label = "wave")
    val waveScale by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "waveScale"
    )

    Scaffold(
        topBar = {
            TopAppBar(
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = voice.selectedLanguage == AppLanguage.FA,
                    onClick = { stateHolder.setLanguage(AppLanguage.FA) },
                    label = { Text("فارسی (FA)") }
                )
                FilterChip(
                    selected = voice.selectedLanguage == AppLanguage.EN,
                    onClick = { stateHolder.setLanguage(AppLanguage.EN) },
                    label = { Text("English (EN)") }
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.height(72.dp)
                ) {
                    val factors = listOf(0.55f, 0.9f, 0.7f, 1.0f, 0.6f, 0.85f, 0.5f)
                    factors.forEach { base ->
                        val heightDp = if (voice.isListening) (18 + 46 * base * waveScale) else 14f
                        Box(
                            modifier = Modifier
                                .width(8.dp)
                                .height(heightDp.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(
                                    Brush.verticalGradient(listOf(NovaBlue, NovaViolet))
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (isFa) voice.statusFa else voice.statusEn,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = voice.transcript.ifEmpty {
                            if (isFa) "متن تشخیص‌داده‌شده اینجا نمایش داده می‌شود." else "Recognized transcript will appear here."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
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
                    color = if (voice.isListening) MaterialTheme.colorScheme.error else NovaBlue,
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
