package com.example.novaaiagent.feature.history

import com.example.novaaiagent.ui.components.novaWaterPanel
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.novaaiagent.data.NovaStateHolder
import com.example.novaaiagent.domain.model.AppLanguage
import com.example.novaaiagent.domain.model.HistoryLoadState
import com.example.novaaiagent.domain.model.HistoryType
import com.example.novaaiagent.ui.components.AgentStateBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    stateHolder: NovaStateHolder,
    language: AppLanguage,
    onBack: () -> Unit
) {
    val items by stateHolder.history.collectAsStateWithLifecycle()
    val loadState by stateHolder.historyLoadState.collectAsStateWithLifecycle()
    val isFa = language == AppLanguage.FA
    var filterType by remember { mutableStateOf<HistoryType?>(null) }
    var query by remember { mutableStateOf("") }

    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(if (isFa) "همهٔ گفتگوها و گزارش‌ها حذف شوند؟" else "Delete all chats and reports?") },
            text = { Text(if (isFa) "این کار قابل بازگشت نیست." else "This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; stateHolder.clearAllHistory() }) {
                    Text(if (isFa) "حذف همه" else "Delete all")
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(if (isFa) "لغو" else "Cancel") } }
        )
    }
    val filtered = items.filter { record ->
        (filterType == null || record.type == filterType) && (
            query.isBlank() ||
                record.title.contains(query, ignoreCase = true) ||
                record.summary.contains(query, ignoreCase = true)
            )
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
                title = { Text(if (isFa) "تاریخچه فعالیت‌ها" else "Activity History") },
                actions = {
                    TextButton(onClick = { confirmClear = true }) {
                        Text(if (isFa) "پاک‌سازی" else "Clear")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            com.example.novaaiagent.ui.components.NovaPageIntro(
                title = if (isFa) "ردپای فعالیت‌ها" else "Your activity timeline",
                description = if (isFa) "گفتگوها و اجرای Agent را جستجو و مرور کن." else "Search and review chats and Agent runs.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (isFa) "جستجو در تاریخچه…" else "Search history…") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(18.dp),
                singleLine = true
            )
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterType == null,
                    onClick = { filterType = null },
                    label = { Text(if (isFa) "همه" else "All") }
                )
                FilterChip(
                    selected = filterType == HistoryType.CHAT,
                    onClick = { filterType = HistoryType.CHAT },
                    label = { Text(if (isFa) "مکالمه" else "Chat") }
                )
                FilterChip(
                    selected = filterType == HistoryType.AGENT,
                    onClick = { filterType = HistoryType.AGENT },
                    label = { Text(if (isFa) "ایجنت" else "Agent") }
                )
            }

            when {
                loadState == HistoryLoadState.LOADING -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                loadState == HistoryLoadState.ERROR -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (isFa) "خطا در بارگذاری تاریخچه" else "Failed to load history",
                                color = MaterialTheme.colorScheme.error
                            )
                            TextButton(onClick = { stateHolder.reloadHistory() }) {
                                Text(if (isFa) "تلاش مجدد" else "Retry")
                            }
                        }
                    }
                }
                filtered.isEmpty() || loadState == HistoryLoadState.EMPTY -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isFa) "هیچ سابقه فعالی یافت نشد." else "No activity records found.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filtered, key = { it.id }) { record ->
                            Surface(
                                color = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth().novaWaterPanel(seed = 23)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(record.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { stateHolder.deleteHistoryItem(record.id) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete record")
                                        }
                                    }
                                    Text(
                                        text = record.summary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AgentStateBadge(state = record.status, language = language)
                                        Text(
                                            text = record.timestamp,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
