package com.example.novaaiagent.feature.tools

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
import com.example.novaaiagent.ui.components.NovaGlassSwitch as Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.novaaiagent.ui.components.novaLiquidGlass
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.platform.NovaPermissions
import com.example.novaaiagent.ui.components.RiskBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    stateHolder: NovaStateHolder,
    language: AppLanguage,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val tools by stateHolder.tools.collectAsStateWithLifecycle()
    val isFa = language == AppLanguage.FA
    var pendingToolId by remember { mutableStateOf<String?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            pendingToolId?.let { stateHolder.toggleTool(it) }
        }
        pendingToolId = null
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
                title = { Text(if (isFa) "مرکز ابزارها (۱۰ دسته)" else "Tools Center (10 Categories)") }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                com.example.novaaiagent.ui.components.NovaPageIntro(
                    title = if (isFa) "ابزارهای NOVA" else "NOVA capabilities",
                    description = if (isFa) "دسترسی‌ها و سطح ریسک هر ابزار را جداگانه مدیریت کن." else "Manage tool permissions and risk settings individually."
                )
            }
            items(tools, key = { it.id }) { tool ->
                Surface(
                    color = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = RoundedCornerShape(25.dp),
                    modifier = Modifier.fillMaxWidth().novaLiquidGlass(25.dp, panel = true)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isFa) tool.nameFa else tool.nameEn,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (isFa) tool.category.labelFa else tool.category.labelEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Switch(
                                checked = tool.isEnabled,
                                onCheckedChange = { wantEnable ->
                                    val perm = tool.runtimePermission
                                    if (wantEnable && perm != null && !NovaPermissions.isGranted(context, perm)) {
                                        pendingToolId = tool.id
                                        permLauncher.launch(perm)
                                    } else {
                                        stateHolder.toggleTool(tool.id)
                                    }
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (isFa) tool.descriptionFa else tool.descriptionEn,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RiskBadge(risk = tool.riskLevel, language = language)
                            TextButton(onClick = { NovaPermissions.openAppSettings(context) }) {
                                Text(
                                    text = if (isFa) "تنظیمات مجوز" else "App Settings",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
