package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ConflictResolutionMode
import com.example.model.MemoryConflict
import com.example.model.MemoryEntry
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.CyanTealDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.ConflictChoice
import com.example.viewmodel.SovereignUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(
    uiState: SovereignUiState,
    onSyncMemory: () -> Unit,
    onSelectConflictMode: (ConflictResolutionMode) -> Unit,
    onResolveConflict: (conflictId: String, choice: ConflictChoice) -> Unit,
    onAddMemoryNote: (title: String, content: String) -> Unit,
    onDeleteMemory: (String) -> Unit,
    onConfirmStaging: (String) -> Unit = {},
    onDeleteStaging: (String) -> Unit = onDeleteMemory,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val filtered = remember(uiState.memoryEntries, searchQuery) {
        if (searchQuery.isBlank()) {
            uiState.memoryEntries
        } else {
            val q = searchQuery.trim().lowercase()
            uiState.memoryEntries.filter {
                it.title.lowercase().contains(q) || it.content.lowercase().contains(q)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // PC Sync Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianSurface,
            border = BorderStroke(
                1.dp,
                if (uiState.pendingMemoryConflicts.isNotEmpty()) GoldAmber else ObsidianCardBorder
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        val stagingCount = remember(uiState.memoryEntries) {
                            uiState.memoryEntries.count { it.isStaging }
                        }
                        val headerText = if (stagingCount > 0) {
                            "SQLITE memory.db (RAG) • ${uiState.memoryEntries.size} зап. • $stagingCount staging"
                        } else {
                            "SQLITE memory.db (RAG) • ${uiState.memoryEntries.size} зап."
                        }
                        Text(
                            text = headerText,
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanElectric
                        )
                        val syncMeta = if (uiState.lastSyncTime > 0L) {
                            val fmt = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
                            "Синхр.: ${fmt.format(Date(uiState.lastSyncTime))} • ${uiState.settings.pcHost}"
                        } else {
                            "Хост: ${uiState.settings.pcHost}"
                        }
                        Text(
                            text = syncMeta,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = onSyncMemory,
                        enabled = !uiState.isSyncingMemory,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanTealDark,
                            contentColor = CyanElectric
                        ),
                        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("sync_memory_button")
                    ) {
                        if (uiState.isSyncingMemory) {
                            CircularProgressIndicator(
                                color = CyanElectric,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Синхр.", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Conflict Resolution Strategy Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConflictResolutionMode.entries.forEach { mode ->
                        val selected = uiState.settings.memoryConflictMode == mode
                        Surface(
                            onClick = { onSelectConflictMode(mode) },
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) CyanTealDark else ObsidianBg,
                            border = BorderStroke(
                                1.dp,
                                if (selected) CyanElectric else ObsidianCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("conflict_mode_${mode.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp)
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) CyanElectric else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                uiState.memorySyncStatus?.let { status ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            status.startsWith("Ошибка") -> CoralError
                            uiState.pendingMemoryConflicts.isNotEmpty() -> GoldAmber
                            else -> EmeraldOk
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search & Add Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Поиск в памяти...", color = TextMuted) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = CyanElectric
                    )
                },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanElectric,
                    unfocusedBorderColor = ObsidianCardBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("memory_search_input")
            )

            Button(
                onClick = { showAddDialog = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanElectric,
                    contentColor = ObsidianBg
                ),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                modifier = Modifier.testTag("add_memory_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Добавить запись",
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Psychology,
                        contentDescription = null,
                        tint = CyanElectric,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (searchQuery.isBlank()) "Память пуста" else "Совпадений не найдено",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Закрепляйте ответы из чата, добавляйте заметки или синхронизируйте с ПК.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filtered, key = { it.id }) { entry ->
                    MemoryEntryCard(
                        entry = entry,
                        onCopy = {
                            clipboard.setText(AnnotatedString(entry.content))
                            onShowMessage("Скопировано в буфер")
                        },
                        onDelete = { onDeleteMemory(entry.id) },
                        onConfirmStaging = { onConfirmStaging(entry.id) },
                        onDeleteStaging = { onDeleteStaging(entry.id) }
                    )
                }
            }
        }
    }

    // Manual Conflict Resolution Dialog
    val activeConflict = uiState.pendingMemoryConflicts.firstOrNull()
    if (activeConflict != null) {
        MemoryConflictDialog(
            conflict = activeConflict,
            remainingCount = uiState.pendingMemoryConflicts.size,
            onResolve = { choice -> onResolveConflict(activeConflict.id, choice) }
        )
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = ObsidianSurface,
            titleContentColor = TextPrimary,
            title = { Text("Новая запись в Memory", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Заголовок") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanElectric,
                            unfocusedBorderColor = ObsidianCardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Содержимое") },
                        minLines = 3,
                        maxLines = 6,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyanElectric,
                            unfocusedBorderColor = ObsidianCardBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddMemoryNote(title, content)
                        showAddDialog = false
                    },
                    enabled = content.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanElectric,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text("Сохранить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Отмена", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun MemoryConflictDialog(
    conflict: MemoryConflict,
    remainingCount: Int,
    onResolve: (ConflictChoice) -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd.MM HH:mm:ss", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = {},
        containerColor = ObsidianSurface,
        titleContentColor = GoldAmber,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = GoldAmber,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Конфликт записи ($remainingCount)",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "ТЕЛЕФОН • ${fmt.format(Date(conflict.localEntry.updatedAt))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanElectric
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = conflict.localEntry.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "ПК • ${fmt.format(Date(conflict.remoteEntry.updatedAt))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldAmber
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = conflict.remoteEntry.content,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { onResolve(ConflictChoice.KEEP_PHONE) },
                    border = BorderStroke(1.dp, CyanElectric),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Телефон", style = MaterialTheme.typography.labelSmall, color = CyanElectric)
                }
                OutlinedButton(
                    onClick = { onResolve(ConflictChoice.TAKE_PC) },
                    border = BorderStroke(1.dp, GoldAmber),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("ПК", style = MaterialTheme.typography.labelSmall, color = GoldAmber)
                }
                Button(
                    onClick = { onResolve(ConflictChoice.KEEP_BOTH) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldOk,
                        contentColor = ObsidianBg
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Оба", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    )
}

@Composable
private fun MemoryEntryCard(
    entry: MemoryEntry,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onConfirmStaging: () -> Unit,
    onDeleteStaging: () -> Unit
) {
    val timeText = remember(entry.timestamp) {
        SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(entry.timestamp))
    }
    val isStaging = entry.isStaging
    val cornerRadius = 14.dp
    val shape = remember { RoundedCornerShape(cornerRadius) }
    val dashColor = GoldAmber.copy(alpha = 0.55f)

    val cardModifier = if (isStaging) {
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .drawWithContent {
                drawContent()
                drawRoundRect(
                    color = dashColor,
                    cornerRadius = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx()),
                    style = Stroke(
                        width = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }
            .testTag("memory_entry_staging")
    } else {
        Modifier
            .fillMaxWidth()
            .testTag("memory_entry_verified")
    }

    Surface(
        shape = shape,
        color = if (isStaging) ObsidianSurface.copy(alpha = 0.72f) else ObsidianSurface,
        border = if (isStaging) null else BorderStroke(1.dp, ObsidianCardBorder),
        modifier = cardModifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isStaging) TextSecondary else CyanElectric,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        val badgeColor = if (isStaging) GoldAmber.copy(alpha = 0.78f) else EmeraldOk
                        val badgeText = if (isStaging) "STAGING" else if (entry.source == MemoryEntry.SOURCE_REFLECTION) "REFLECTION" else "VERIFIED"
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = badgeColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeColor.copy(alpha = 0.14f))
                                .border(0.6.dp, badgeColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    val confPct = (entry.confidence * 100).toInt().coerceIn(0, 100)
                    Text(
                        text = "${entry.source} • $timeText • $confPct%",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isStaging) TextMuted else GoldAmber
                    )
                }
                Row {
                    if (isStaging) {
                        IconButton(
                            onClick = onConfirmStaging,
                            modifier = Modifier.testTag("confirm_staging_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Подтвердить в Verified",
                                tint = EmeraldOk,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onDeleteStaging,
                            modifier = Modifier.testTag("delete_staging_${entry.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Удалить черновик",
                                tint = CoralError,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Копировать",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Удалить",
                                tint = CoralError,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = entry.content,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isStaging) TextPrimary.copy(alpha = 0.80f) else TextPrimary
            )
        }
    }
}
