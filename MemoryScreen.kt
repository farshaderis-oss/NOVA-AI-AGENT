package com.example.novaaiagent.feature.memory

import com.example.novaaiagent.ui.components.novaWaterPanel
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import com.example.novaaiagent.ui.components.NovaWaterAlertDialog as AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import com.example.novaaiagent.ui.components.NovaGlassIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.novaaiagent.ui.components.NovaGlassScaffold as Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.example.novaaiagent.domain.model.MemoryEntry
import com.example.novaaiagent.domain.model.MemoryScope

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(
    stateHolder: NovaStateHolder,
    language: AppLanguage,
    onBack: () -> Unit
) {
    val memories by stateHolder.memories.collectAsStateWithLifecycle()
    val isFa = language == AppLanguage.FA
    var selectedScope by remember { mutableStateOf(MemoryScope.LONG_TERM) }
    var query by remember { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<MemoryEntry?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = memories.filter {
        it.scope == selectedScope && (
            query.isBlank() ||
                it.title.contains(query, ignoreCase = true) ||
                it.content.contains(query, ignoreCase = true)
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
                title = { Text(if (isFa) "حافظه NOVA" else "NOVA Memory") }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "Add Memory")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            com.example.novaaiagent.ui.components.NovaPageIntro(
                title = if (isFa) "حافظه شخصی NOVA" else "NOVA personal memory",
                description = if (isFa) "اطلاعات ذخیره‌شده را جستجو، ویرایش یا حذف کن." else "Review, search, edit, or remove saved information.",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
            )
            TabRow(selectedTabIndex = if (selectedScope == MemoryScope.LONG_TERM) 0 else 1) {
                Tab(
                    selected = selectedScope == MemoryScope.LONG_TERM,
                    onClick = { selectedScope = MemoryScope.LONG_TERM },
                    text = { Text(if (isFa) MemoryScope.LONG_TERM.labelFa else MemoryScope.LONG_TERM.labelEn) }
                )
                Tab(
                    selected = selectedScope == MemoryScope.SHORT_TERM,
                    onClick = { selectedScope = MemoryScope.SHORT_TERM },
                    text = { Text(if (isFa) MemoryScope.SHORT_TERM.labelFa else MemoryScope.SHORT_TERM.labelEn) }
                )
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (isFa) "جستجو در حافظه…" else "Search memory…") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(18.dp),
                singleLine = true
            )
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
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
                                Text(item.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Row {
                                    IconButton(onClick = { editingEntry = item }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Edit")
                                    }
                                    IconButton(onClick = { stateHolder.deleteMemory(item.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                                    }
                                }
                            }
                            Text(
                                text = item.content,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.updatedAt,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        MemoryEditorDialog(
            titleLabel = if (isFa) "افزودن حافظه" else "Add Memory",
            initialTitle = "",
            initialContent = "",
            isFa = isFa,
            onDismiss = { showAddDialog = false },
            onSave = { title, content ->
                stateHolder.addMemory(selectedScope, title, content)
                showAddDialog = false
            }
        )
    }

    editingEntry?.let { entry ->
        MemoryEditorDialog(
            titleLabel = if (isFa) "ویرایش حافظه" else "Edit Memory",
            initialTitle = entry.title,
            initialContent = entry.content,
            isFa = isFa,
            onDismiss = { editingEntry = null },
            onSave = { title, content ->
                stateHolder.updateMemory(entry.id, title, content)
                editingEntry = null
            }
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    titleLabel: String,
    initialTitle: String,
    initialContent: String,
    isFa: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var content by remember { mutableStateOf(initialContent) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titleLabel) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isFa) "عنوان" else "Title") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text(if (isFa) "محتوا" else "Content") },
                    maxLines = 4
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, content) }) {
                Text(if (isFa) "ذخیره" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isFa) "انصراف" else "Cancel")
            }
        }
    )
}
