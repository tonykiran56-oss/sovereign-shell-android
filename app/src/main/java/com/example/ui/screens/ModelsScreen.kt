package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.DownloadProgressState
import com.example.model.GgufModelInfo
import com.example.model.LocalModelFile
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.CyanTealDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SovereignUiState

@Composable
fun ModelsScreen(
    uiState: SovereignUiState,
    onFolderSelected: (Uri?) -> Unit,
    onRefreshFolder: () -> Unit,
    onDownloadModel: (GgufModelInfo) -> Unit,
    onCancelDownload: (String) -> Unit,
    onActivateModel: (String, String) -> Unit,
    onVerifyLocalFile: (LocalModelFile) -> Unit,
    onLoadLocalFileIntoJni: (LocalModelFile) -> Unit,
    onUnloadJniModel: () -> Unit,
    onAddCustomModel: (name: String, fileName: String, url: String, sha256: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        onFolderSelected(uri)
    }

    var showAddDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // JNI Engine Card
        item(key = "jni_engine_card") {
            val caps = uiState.jniCapabilities
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(
                    1.dp,
                    if (caps.modelLoaded) EmeraldOk.copy(alpha = 0.7f) else ObsidianCardBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Memory,
                                contentDescription = null,
                                tint = CyanElectric,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "JNI ENGINE (libsovereign_llama.so)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = if (caps.jniLoaded) caps.abi.uppercase() else "OFFLINE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (caps.jniLoaded) EmeraldOk else CoralError,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = when {
                            caps.modelLoaded -> "Загружена: ${caps.loadedModelPath.substringAfterLast('/')} (n_ctx=${caps.nCtx})"
                            caps.llamaCppLinked -> "llama.cpp слинкован и готов. Выберите .gguf файл из SAF-папки для загрузки в RAM."
                            caps.jniLoaded -> "JNI мост готов. Для локального инференса подключите third_party/llama.cpp (автоматически в GitHub Actions)."
                            else -> "Нативная библиотека не загружена: ${caps.loadError ?: "unknown"}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (caps.modelLoaded) EmeraldOk else TextSecondary
                    )
                    if (!caps.modelLoaded && !caps.loadError.isNullOrBlank() && caps.jniLoaded) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Последняя ошибка JNI: ${caps.loadError}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralError
                        )
                    }
                    if (caps.modelLoaded) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onUnloadJniModel,
                            border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("unload_jni_button")
                        ) {
                            Text("Выгрузить из RAM", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        // SAF Folder Card
        item(key = "saf_folder_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(
                    1.dp,
                    if (uiState.hasFolderPermission) CyanElectric.copy(alpha = 0.55f) else GoldAmber.copy(alpha = 0.6f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ПАПКА МОДЕЛЕЙ (SAF)",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (uiState.hasFolderPermission) "SAF OK" else "НЕ ВЫБРАНА",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.hasFolderPermission) EmeraldOk else GoldAmber,
                                fontWeight = FontWeight.Bold
                            )
                            if (uiState.hasFolderPermission) {
                                IconButton(
                                    onClick = onRefreshFolder,
                                    modifier = Modifier.testTag("refresh_models_folder_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Обновить список файлов",
                                        tint = CyanElectric,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = uiState.folderDisplayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!uiState.hasFolderPermission) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Выберите папку на устройстве для сохранения GGUF-файлов.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { folderPickerLauncher.launch(null) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanElectric,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("choose_folder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.choose_folder),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = { showAddDialog = true },
                            border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("add_custom_model_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Добавить GGUF",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("URL", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Local GGUF files found in SAF folder
        if (uiState.localGgufFiles.isNotEmpty()) {
            item(key = "local_files_header") {
                Text(
                    text = "ФАЙЛЫ В ПАПКЕ (${uiState.localGgufFiles.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanElectric,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(uiState.localGgufFiles, key = { it.uriString }) { localFile ->
                val computedHash = uiState.localFileHashes[localFile.uriString]
                val isActive = uiState.settings.activeModelName == localFile.name
                val isMmproj = localFile.name.contains("mmproj", ignoreCase = true)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurfaceElevated,
                    border = BorderStroke(
                        1.dp,
                        when {
                            isActive -> CyanElectric
                            isMmproj -> GoldAmber.copy(alpha = 0.6f)
                            else -> ObsidianCardBorder
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = localFile.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isMmproj) {
                                        "${formatBytes(localFile.sizeBytes)} • Проектор Vision (для Termux --mmproj)"
                                    } else {
                                        formatBytes(localFile.sizeBytes)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isMmproj) GoldAmber else TextSecondary
                                )
                            }
                            if (isMmproj) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = GoldAmber.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = "mmproj",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldAmber,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isMmproj) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = ObsidianBg,
                                    border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.45f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Не базовая LLM (для Vision)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldAmber,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                    )
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onLoadLocalFileIntoJni(localFile) },
                                    enabled = !uiState.isLoadingJniModel,
                                    border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.7f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("load_jni_${localFile.name}")
                                ) {
                                    Text("В JNI", style = MaterialTheme.typography.labelSmall, color = CyanElectric)
                                }
                                OutlinedButton(
                                    onClick = { onActivateModel(localFile.uriString, localFile.name) },
                                    border = BorderStroke(1.dp, if (isActive) CyanElectric else ObsidianCardBorder),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("activate_local_${localFile.name}")
                                ) {
                                    Text(
                                        text = if (isActive) "Активна" else "Выбрать",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isActive) CyanElectric else TextPrimary
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { onVerifyLocalFile(localFile) },
                                border = BorderStroke(1.dp, ObsidianCardBorder),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("verify_local_${localFile.name}")
                            ) {
                                Text("SHA256", style = MaterialTheme.typography.labelSmall, color = GoldAmber)
                            }
                        }

                        if (!computedHash.isNullOrBlank()) {
                            Text(
                                text = "SHA256: $computedHash",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldOk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Catalog header
        item(key = "catalog_header") {
            Text(
                text = "КАТАЛОГ GGUF-МОДЕЛЕЙ",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(uiState.models, key = { it.id }) { model ->
            val downloadState = uiState.downloadStates[model.id]
            val verifiedHash = uiState.verifiedHashes[model.id]
            val isDownloadedInFolder = uiState.localGgufFiles.any {
                it.name.equals(model.fileName, ignoreCase = true)
            }
            val isActive = uiState.settings.activeModelId == model.id ||
                uiState.settings.activeModelName == model.name

            ModelCatalogCard(
                model = model,
                downloadState = downloadState,
                verifiedHash = verifiedHash,
                isDownloadedInFolder = isDownloadedInFolder,
                isActive = isActive,
                onDownload = { onDownloadModel(model) },
                onCancel = { onCancelDownload(model.id) },
                onActivate = { onActivateModel(model.id, model.name) }
            )
        }
    }

    if (showAddDialog) {
        AddCustomModelDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { name, fileName, url, sha ->
                onAddCustomModel(name, fileName, url, sha)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun ModelCatalogCard(
    model: GgufModelInfo,
    downloadState: DownloadProgressState?,
    verifiedHash: String?,
    isDownloadedInFolder: Boolean,
    isActive: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(
            1.dp,
            if (isActive) CyanElectric else ObsidianCardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${model.quant} • ${model.sizeLabel} • ${model.fileName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isDownloadedInFolder || !verifiedHash.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "SHA256 проверен",
                        tint = EmeraldOk,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (!verifiedHash.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "SHA256: ${verifiedHash.take(24)}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOk
                )
            } else if (model.expectedSha256.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Ожидаемый SHA256: ${model.expectedSha256.take(20)}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }

            if (downloadState != null) {
                Spacer(modifier = Modifier.height(10.dp))
                if (downloadState.isRunning) {
                    val progress = if (downloadState.totalBytes > 0L) {
                        (downloadState.bytesRead.toFloat() / downloadState.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else null

                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = CyanElectric,
                            trackColor = ObsidianBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    } else {
                        LinearProgressIndicator(
                            color = CyanElectric,
                            trackColor = ObsidianBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = downloadState.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = when {
                        downloadState.isError -> CoralError
                        downloadState.isComplete -> EmeraldOk
                        else -> CyanElectric
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (downloadState?.isRunning == true) {
                    OutlinedButton(
                        onClick = onCancel,
                        border = BorderStroke(1.dp, CoralError.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("cancel_download_${model.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Отмена", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanTealDark,
                            contentColor = CyanElectric
                        ),
                        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("download_model_${model.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isDownloadedInFolder) "Перекачать" else stringResource(R.string.download_model),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                OutlinedButton(
                    onClick = onActivate,
                    border = BorderStroke(
                        1.dp,
                        if (isActive) GoldAmber else ObsidianCardBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isActive) GoldAmber else TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("activate_model_${model.id}")
                ) {
                    if (isActive) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = if (isActive) stringResource(R.string.active_badge) else stringResource(R.string.activate_model),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun AddCustomModelDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, fileName: String, url: String, sha256: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var sha256 by remember { mutableStateOf("") }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyanElectric,
        unfocusedBorderColor = ObsidianCardBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = CyanElectric,
        unfocusedLabelColor = TextSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        titleContentColor = TextPrimary,
        title = { Text("Добавить GGUF-модель", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название (напр. Mistral 7B)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL файла .gguf") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Имя файла (необязательно)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sha256,
                    onValueChange = { sha256 = it },
                    label = { Text("Ожидаемый SHA256 (опц.)") },
                    singleLine = true,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, fileName, url, sha256) },
                enabled = url.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CyanElectric,
                    contentColor = ObsidianBg
                )
            ) {
                Text("Добавить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена", color = TextSecondary)
            }
        }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "Размер неизвестен"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        String.format("%.2f ГБ", mb / 1024.0)
    } else {
        String.format("%.1f МБ", mb)
    }
}
