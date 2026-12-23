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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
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
import com.example.model.DeviceRamHelper
import com.example.model.DownloadProgressState
import com.example.model.GgufModelInfo
import com.example.model.LocalModelFile
import com.example.storage.VoskModelManager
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
    onDownloadVoskModel: () -> Unit,
    onCancelVoskDownload: () -> Unit,
    onDeleteVoskModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        onFolderSelected(uri)
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var pendingDownloadModel by remember { mutableStateOf<GgufModelInfo?>(null) }
    var pendingRamLoadAction by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val recommendedFileName = remember(uiState.totalRamGb) {
        DeviceRamHelper.recommendedModelFileForRam(uiState.totalRamGb)
    }
    val recommendedCtx = remember(uiState.totalRamGb) {
        DeviceRamHelper.defaultContextSizeForRam(uiState.totalRamGb)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Device RAM Summary Card
        item(key = "device_ram_card") {
            val recommendedModel = uiState.models.firstOrNull {
                it.fileName.equals(recommendedFileName, ignoreCase = true)
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CyanTealDark.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.5f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("models_ram_summary_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "ОЗУ: ${uiState.totalRamGb} ГБ (свободно ${String.format("%.1f", uiState.availableRamGb)} ГБ) • n_ctx по умолч.: $recommendedCtx",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanElectric,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Рекомендуется: ${recommendedModel?.name ?: recommendedFileName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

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
                                val localExceedsAvail = DeviceRamHelper.exceedsAvailableRam(
                                    localFile.sizeBytes,
                                    uiState.availableRamGb
                                )
                                OutlinedButton(
                                    onClick = {
                                        if (localExceedsAvail) {
                                            pendingRamLoadAction = Pair(
                                                "Файл ${localFile.name} (${formatBytes(localFile.sizeBytes)}) превышает безопасный лимит свободной ОЗУ (${String.format("%.1f", uiState.availableRamGb)} ГБ). Возможна нехватка памяти и выгрузка приложения системой."
                                            ) { onLoadLocalFileIntoJni(localFile) }
                                        } else {
                                            onLoadLocalFileIntoJni(localFile)
                                        }
                                    },
                                    enabled = !uiState.isLoadingJniModel,
                                    border = BorderStroke(
                                        1.dp,
                                        if (localExceedsAvail) GoldAmber else CyanElectric.copy(alpha = 0.7f)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("load_jni_${localFile.name}")
                                ) {
                                    Text(
                                        text = if (localExceedsAvail) "В JNI ⚠" else "В JNI",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (localExceedsAvail) GoldAmber else CyanElectric
                                    )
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

        // Offline Vosk STT Model Card
        item(key = "vosk_stt_header") {
            Text(
                text = "ОФЛАЙН-РАСПОЗНАВАНИЕ РЕЧИ (VOSK STT)",
                style = MaterialTheme.typography.labelMedium,
                color = CyanElectric,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item(key = "vosk_stt_card") {
            VoskModelCard(
                installed = uiState.voskModelInstalled,
                voskLinked = uiState.voskCapabilities.voskLinked,
                installPath = uiState.voskModelInstallPath,
                downloadState = uiState.voskDownloadState,
                verifiedHash = uiState.voskVerifiedSha256,
                onDownload = onDownloadVoskModel,
                onCancel = onCancelVoskDownload,
                onDelete = onDeleteVoskModel
            )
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

            val isRecommended = model.fileName.equals(recommendedFileName, ignoreCase = true)
            val exceedsDeviceRam = DeviceRamHelper.exceedsDeviceRam(model.minRamGb, uiState.totalRamGb)
            val exceedsAvailRam = DeviceRamHelper.exceedsAvailableRam(model.sizeBytes, uiState.availableRamGb)

            ModelCatalogCard(
                model = model,
                downloadState = downloadState,
                verifiedHash = verifiedHash,
                isDownloadedInFolder = isDownloadedInFolder,
                isActive = isActive,
                isRecommended = isRecommended,
                exceedsDeviceRam = exceedsDeviceRam,
                exceedsAvailableRam = exceedsAvailRam,
                onDownload = { pendingDownloadModel = model },
                onCancel = { onCancelDownload(model.id) },
                onActivate = {
                    if (exceedsDeviceRam || exceedsAvailRam) {
                        val details = buildString {
                            if (exceedsDeviceRam) {
                                append("Модель требует минимум ${model.minRamGb} ГБ ОЗУ, на устройстве ~${uiState.totalRamGb} ГБ. ")
                            }
                            if (exceedsAvailRam) {
                                append("Размер файла (${model.sizeLabel}) превышает безопасный лимит свободной ОЗУ (${String.format("%.1f", uiState.availableRamGb)} ГБ).")
                            }
                        }.trim()
                        pendingRamLoadAction = details to { onActivateModel(model.id, model.name) }
                    } else {
                        onActivateModel(model.id, model.name)
                    }
                }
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

    pendingDownloadModel?.let { model ->
        val exceedsDevice = DeviceRamHelper.exceedsDeviceRam(model.minRamGb, uiState.totalRamGb)
        val exceedsAvail = DeviceRamHelper.exceedsAvailableRam(model.sizeBytes, uiState.availableRamGb)
        AlertDialog(
            onDismissRequest = { pendingDownloadModel = null },
            containerColor = ObsidianSurface,
            titleContentColor = TextPrimary,
            title = {
                Text("Скачать ${model.name}?", style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Файл: ${model.fileName}\nРазмер: ${model.sizeLabel} • мин. ${model.minRamGb} ГБ ОЗУ • n_ctx: ${model.defaultNCtx}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Лицензия: ${model.license}",
                        style = MaterialTheme.typography.bodySmall,
                        color = CyanElectric
                    )
                    if (model.expectedSha256.isNotBlank()) {
                        Text(
                            text = "После загрузки будет проверен SHA256 (${model.expectedSha256.take(16)}...).",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOk
                        )
                    }
                    if (exceedsDevice || exceedsAvail) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = CoralError.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CoralError.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = buildString {
                                    append("Внимание (ОЗУ): ")
                                    if (exceedsDevice) {
                                        append("требуется ${model.minRamGb} ГБ, на устройстве ${uiState.totalRamGb} ГБ. ")
                                    }
                                    if (exceedsAvail) {
                                        append("файл ${model.sizeLabel} больше 75% свободной памяти (${String.format("%.1f", uiState.availableRamGb)} ГБ).")
                                    }
                                }.trim(),
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralError,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val chosen = model
                        pendingDownloadModel = null
                        onDownloadModel(chosen)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (exceedsDevice) GoldAmber else CyanElectric,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text(if (exceedsDevice) "Всё равно скачать" else "Скачать")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDownloadModel = null }) {
                    Text("Отмена", color = TextSecondary)
                }
            }
        )
    }

    pendingRamLoadAction?.let { (message, proceed) ->
        AlertDialog(
            onDismissRequest = { pendingRamLoadAction = null },
            containerColor = ObsidianSurface,
            titleContentColor = GoldAmber,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = GoldAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Text("Недостаточно ОЗУ", style = MaterialTheme.typography.titleMedium)
                }
            },
            text = {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRamLoadAction = null
                        proceed()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldAmber,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text("Продолжить")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRamLoadAction = null }) {
                    Text("Отмена", color = TextSecondary)
                }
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
    isRecommended: Boolean,
    exceedsDeviceRam: Boolean,
    exceedsAvailableRam: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onActivate: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(
            1.dp,
            when {
                isActive -> CyanElectric
                isRecommended -> EmeraldOk.copy(alpha = 0.6f)
                exceedsDeviceRam -> CoralError.copy(alpha = 0.45f)
                else -> ObsidianCardBorder
            }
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

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRecommended) {
                    BadgePill(label = "Рекомендуется", color = EmeraldOk)
                }
                BadgePill(
                    label = "мин. ${model.minRamGb} ГБ ОЗУ",
                    color = if (exceedsDeviceRam) CoralError else CyanElectric
                )
                BadgePill(
                    label = if (model.tested) "Проверена" else "Не проверена",
                    color = if (model.tested) EmeraldOk else GoldAmber
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Лицензия: ${model.license}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (exceedsDeviceRam || exceedsAvailableRam) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (exceedsDeviceRam) {
                        "⚠ Требуется больше ОЗУ, чем доступно на устройстве"
                    } else {
                        "⚠ Большой размер относительно свободной ОЗУ"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (exceedsDeviceRam) CoralError else GoldAmber
                )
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

@Composable
private fun BadgePill(
    label: String,
    color: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun VoskModelCard(
    installed: Boolean,
    voskLinked: Boolean,
    installPath: String,
    downloadState: DownloadProgressState?,
    verifiedHash: String?,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(
            1.dp,
            if (installed) EmeraldOk.copy(alpha = 0.65f) else CyanElectric.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vosk_model_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = if (installed) EmeraldOk else CyanElectric,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = VoskModelManager.VOSK_MODEL_NAME,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${VoskModelManager.VOSK_MODEL_ID} • ${VoskModelManager.VOSK_SIZE_LABEL}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (installed) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "Модель Vosk установлена",
                        tint = EmeraldOk,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BadgePill(
                    label = if (installed) "Установлено" else "Не загружена",
                    color = if (installed) EmeraldOk else GoldAmber
                )
                BadgePill(label = "STT", color = CyanElectric)
                BadgePill(label = VoskModelManager.VOSK_SIZE_LABEL, color = CyanElectric)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Офлайн-распознавание голоса без интернета. Пока модель не загружена, используется системное распознавание Android. Папка установки: ${installPath.ifBlank { "files/vosk_models/${VoskModelManager.VOSK_MODEL_ID}" }}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            if (installed && !voskLinked) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Модель готова в папке; для офлайн-декодирования нужна сборка с libvosk.so (подключается в CI). До этого используется системный SpeechRecognizer Android.",
                    style = MaterialTheme.typography.labelSmall,
                    color = GoldAmber
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            if (!verifiedHash.isNullOrBlank()) {
                Text(
                    text = "SHA-256 подтверждён: ${verifiedHash.take(24)}...",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOk
                )
            } else {
                Text(
                    text = "Ожидаемый SHA-256: ${VoskModelManager.VOSK_MODEL_SHA256.take(24)}...",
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
                            .testTag("cancel_vosk_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Отмена", style = MaterialTheme.typography.labelLarge)
                    }
                } else if (installed) {
                    OutlinedButton(
                        onClick = onDelete,
                        border = BorderStroke(1.dp, CoralError.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralError),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("delete_vosk_model_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Удалить модель Vosk",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Удалить", style = MaterialTheme.typography.labelLarge)
                    }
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
                            .testTag("redownload_vosk_model_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Перекачать", style = MaterialTheme.typography.labelLarge)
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
                            .fillMaxWidth()
                            .testTag("download_vosk_model_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Скачать (${VoskModelManager.VOSK_SIZE_LABEL})", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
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
