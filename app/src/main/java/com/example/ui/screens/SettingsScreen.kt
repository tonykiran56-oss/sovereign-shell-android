package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppSettingsState
import com.example.model.LocalVoiceModelFile
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.model.VoiceEngine
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanTealDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SovereignUiState

@Composable
fun SettingsScreen(
    uiState: SovereignUiState,
    onSaveSettings: (AppSettingsState) -> Unit,
    onSelectPromptPreset: (SystemPromptPreset) -> Unit,
    onVoiceFolderSelected: (Uri?) -> Unit,
    onRefreshVoiceFolder: () -> Unit,
    onSelectVoiceModel: (LocalVoiceModelFile) -> Unit,
    onTestVoice: () -> Unit,
    onTestConnection: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTarget by remember(uiState.settings.targetBackend) {
        mutableStateOf(uiState.settings.targetBackend)
    }
    var termuxEndpoint by remember(uiState.settings.termuxEndpoint) {
        mutableStateOf(uiState.settings.termuxEndpoint)
    }
    var pcHost by remember(uiState.settings.pcHost) {
        mutableStateOf(uiState.settings.pcHost)
    }
    var pcToken by remember(uiState.settings.pcAuthToken) {
        mutableStateOf(uiState.settings.pcAuthToken)
    }
    var systemPrompt by remember(uiState.settings.systemPrompt) {
        mutableStateOf(uiState.settings.systemPrompt)
    }
    var ttsEnabled by remember(uiState.settings.ttsEnabled) {
        mutableStateOf(uiState.settings.ttsEnabled)
    }
    var voiceEngine by remember(uiState.settings.voiceEngine) {
        mutableStateOf(uiState.settings.voiceEngine)
    }
    var speechRate by remember(uiState.settings.voiceSpeechRate) {
        mutableFloatStateOf(uiState.settings.voiceSpeechRate)
    }
    var speechPitch by remember(uiState.settings.voicePitch) {
        mutableFloatStateOf(uiState.settings.voicePitch)
    }

    LaunchedEffect(uiState.settings) {
        selectedTarget = uiState.settings.targetBackend
        termuxEndpoint = uiState.settings.termuxEndpoint
        pcHost = uiState.settings.pcHost
        pcToken = uiState.settings.pcAuthToken
        systemPrompt = uiState.settings.systemPrompt
        ttsEnabled = uiState.settings.ttsEnabled
        voiceEngine = uiState.settings.voiceEngine
        speechRate = uiState.settings.voiceSpeechRate
        speechPitch = uiState.settings.voicePitch
    }

    val voiceFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        onVoiceFolderSelected(uri)
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = CyanElectric,
        unfocusedBorderColor = ObsidianCardBorder,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        focusedLabelColor = CyanElectric,
        unfocusedLabelColor = TextSecondary
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Target Backend Card
        item(key = "target_backend_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "TARGET BACKEND",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TargetBackend.entries.forEach { target ->
                            val isSelected = selectedTarget == target
                            Surface(
                                onClick = {
                                    selectedTarget = target
                                    onSaveSettings(
                                        uiState.settings.copy(
                                            targetBackend = target,
                                            termuxEndpoint = termuxEndpoint,
                                            pcHost = pcHost,
                                            pcAuthToken = pcToken,
                                            systemPrompt = systemPrompt,
                                            ttsEnabled = ttsEnabled,
                                            voiceEngine = voiceEngine,
                                            voiceSpeechRate = speechRate,
                                            voicePitch = speechPitch
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) CyanTealDark else ObsidianBg,
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) CyanElectric else ObsidianCardBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("target_option_${target.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                ) {
                                    Text(
                                        text = target.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isSelected) CyanElectric else TextSecondary,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when (selectedTarget) {
                            TargetBackend.LOCAL_JNI -> "Встроенный C++/JNI движок (llama.cpp + NDK). Загрузите .gguf во вкладке Models."
                            TargetBackend.TERMUX -> "Отправка POST на локальный OpenAI-совместимый сервер Termux (llama.cpp / ollama)."
                            TargetBackend.PC_AGENT -> "Отправка POST команд на PC Agent по локальной сети."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // 2. Voice & Piper ONNX Card
        item(key = "voice_settings_card") {
            val piperCaps = uiState.piperCapabilities
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = CyanElectric,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ГОЛОС И PIPER ONNX",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = if (piperCaps.onnxLinked) "ONNX READY" else "JNI BRIDGE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (piperCaps.onnxLinked) EmeraldOk else GoldAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Озвучка ответов (TTS)",
                                style = MaterialTheme.typography.bodyLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = "Активный голос: ${uiState.settings.activeVoiceName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = CyanElectric,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = ttsEnabled,
                            onCheckedChange = {
                                ttsEnabled = it
                                onSaveSettings(uiState.settings.copy(ttsEnabled = it))
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TextPrimary,
                                checkedTrackColor = CyanGlow,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = ObsidianSurfaceElevated
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VoiceEngine.entries.forEach { engine ->
                            val isSelected = voiceEngine == engine
                            Surface(
                                onClick = {
                                    voiceEngine = engine
                                    onSaveSettings(uiState.settings.copy(voiceEngine = engine))
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) CyanTealDark else ObsidianBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) CyanElectric else ObsidianCardBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("voice_engine_${engine.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = engine.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) CyanElectric else TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // SAF Voice Folder Picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Папка с голосами Piper (.onnx)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = uiState.voiceFolderDisplayName,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.hasVoiceFolderPermission) EmeraldOk else TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.hasVoiceFolderPermission) {
                            IconButton(onClick = onRefreshVoiceFolder) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Обновить голоса",
                                    tint = CyanElectric,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { voiceFolderLauncher.launch(null) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanTealDark,
                                contentColor = CyanElectric
                            ),
                            border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("choose_voice_folder_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Папка с голосом",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = onTestVoice,
                            border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAmber),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("test_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Тест", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (uiState.localVoiceFiles.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "НАЙДЕННЫЕ ГОЛОСА (${uiState.localVoiceFiles.size}):",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanElectric
                            )
                            uiState.localVoiceFiles.forEach { voiceFile ->
                                val isSelected = uiState.settings.activeVoiceName == voiceFile.name
                                Surface(
                                    onClick = { onSelectVoiceModel(voiceFile) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) CyanTealDark else ObsidianBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) CyanElectric else ObsidianCardBorder
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = voiceFile.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (voiceFile.configUriString != null) {
                                                    "ONNX + JSON конфиг"
                                                } else {
                                                    "Только ONNX (без .json)"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (voiceFile.configUriString != null) EmeraldOk else GoldAmber
                                            )
                                        }
                                        Text(
                                            text = if (isSelected) "Активен" else "Выбрать",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) CyanElectric else TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rate and Pitch Sliders
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Скорость речи", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text(String.format("%.2fx", speechRate), style = MaterialTheme.typography.labelSmall, color = CyanElectric)
                        }
                        Slider(
                            value = speechRate,
                            onValueChange = { speechRate = it },
                            onValueChangeFinished = {
                                onSaveSettings(uiState.settings.copy(voiceSpeechRate = speechRate))
                            },
                            valueRange = 0.7f..1.6f,
                            colors = SliderDefaults.colors(
                                thumbColor = CyanElectric,
                                activeTrackColor = CyanElectric,
                                inactiveTrackColor = ObsidianBg
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Тон / Pitch (System TTS)", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Text(String.format("%.2fx", speechPitch), style = MaterialTheme.typography.labelSmall, color = GoldAmber)
                        }
                        Slider(
                            value = speechPitch,
                            onValueChange = { speechPitch = it },
                            onValueChangeFinished = {
                                onSaveSettings(uiState.settings.copy(voicePitch = speechPitch))
                            },
                            valueRange = 0.7f..1.4f,
                            colors = SliderDefaults.colors(
                                thumbColor = GoldAmber,
                                activeTrackColor = GoldAmber,
                                inactiveTrackColor = ObsidianBg
                            )
                        )
                    }
                }
            }
        }

        // 3. System Prompt & Presets Card
        item(key = "system_prompt_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "SYSTEM PROMPT МОДЕЛИ",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.promptPresets, key = { it.id }) { preset ->
                            val selected = uiState.settings.activePromptPresetId == preset.id
                            Surface(
                                onClick = { onSelectPromptPreset(preset) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) CyanTealDark else ObsidianBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) CyanElectric else ObsidianCardBorder
                                )
                            ) {
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) CyanElectric else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = systemPrompt,
                        onValueChange = { systemPrompt = it },
                        label = { Text("Системный промпт (JNI / Termux)") },
                        minLines = 2,
                        maxLines = 5,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_system_prompt_input")
                    )
                }
            }
        }

        // 4. HTTP Endpoints Card
        item(key = "endpoints_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, ObsidianCardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "HTTP ENDPOINTS",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )

                    OutlinedTextField(
                        value = termuxEndpoint,
                        onValueChange = { termuxEndpoint = it },
                        label = { Text("Termux LLM URL") },
                        supportingText = {
                            Text(
                                "POST JSON: {\"model\":\"local\",\"messages\":[...]}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_termux_url_input")
                    )

                    OutlinedTextField(
                        value = pcHost,
                        onValueChange = { pcHost = it },
                        label = { Text("PC Host (pcHost)") },
                        supportingText = {
                            Text(
                                "POST http://<pcHost>/api/v1/command и /api/v1/memory/sync",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldAmber
                            )
                        },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_pc_host_input")
                    )

                    OutlinedTextField(
                        value = pcToken,
                        onValueChange = { pcToken = it },
                        label = { Text("PC Bearer Token (опционально)") },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_pc_token_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveSettings(
                                    uiState.settings.copy(
                                        targetBackend = selectedTarget,
                                        termuxEndpoint = termuxEndpoint.trim(),
                                        pcHost = pcHost.trim(),
                                        pcAuthToken = pcToken.trim(),
                                        systemPrompt = systemPrompt.trim(),
                                        ttsEnabled = ttsEnabled,
                                        voiceEngine = voiceEngine,
                                        voiceSpeechRate = speechRate,
                                        voicePitch = speechPitch
                                    )
                                )
                                onShowMessage("Настройки сохранены")
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanElectric,
                                contentColor = ObsidianBg
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Сохранить", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                onSaveSettings(
                                    uiState.settings.copy(
                                        targetBackend = selectedTarget,
                                        termuxEndpoint = termuxEndpoint.trim(),
                                        pcHost = pcHost.trim(),
                                        pcAuthToken = pcToken.trim(),
                                        systemPrompt = systemPrompt.trim(),
                                        ttsEnabled = ttsEnabled,
                                        voiceEngine = voiceEngine,
                                        voiceSpeechRate = speechRate,
                                        voicePitch = speechPitch
                                    )
                                )
                                onTestConnection()
                            },
                            border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.7f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAmber),
                            shape = RoundedCornerShape(10.dp),
                            enabled = !uiState.isTestingConnection,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("test_connection_button")
                        ) {
                            if (uiState.isTestingConnection) {
                                CircularProgressIndicator(
                                    color = GoldAmber,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.NetworkCheck,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Тест", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    uiState.connectionTestStatus?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status.startsWith("OK")) EmeraldOk else CoralError
                        )
                    }
                }
            }
        }
    }
}
