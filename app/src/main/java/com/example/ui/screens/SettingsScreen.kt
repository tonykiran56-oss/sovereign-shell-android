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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppSettingsState
import com.example.model.ImageGenBackend
import com.example.model.LocalVoiceModelFile
import com.example.model.SttEngine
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
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SovereignUiState

private val SETTINGS_IMAGE_SIZES = listOf(
    512 to 512,
    768 to 768,
    512 to 768,
    1024 to 1024
)

private val SETTINGS_IMAGE_STEPS = listOf(12, 20, 28, 35)
private val JNI_BATCH_OPTIONS = listOf(128, 256, 512)
private val JNI_CTX_OPTIONS = listOf(2048, 3072, 4096)

@Composable
fun SettingsScreen(
    uiState: SovereignUiState,
    onSaveSettings: (AppSettingsState) -> Unit,
    onSelectPromptPreset: (SystemPromptPreset) -> Unit,
    onImportAgentsMd: (Uri?) -> Unit,
    onToggleAgentsMd: (Boolean) -> Unit,
    onUpdateAgentsMdContent: (String) -> Unit,
    onClearAgentsMd: () -> Unit,
    onIndexBundledReadme: () -> Unit,
    onImportReadmeUri: (Uri?) -> Unit,
    onToggleSfx: (Boolean) -> Unit,
    onSelectSttEngine: (SttEngine) -> Unit,
    onSelectPcHostPreset: (Int) -> Unit,
    onSelectJniThreads: (Int) -> Unit,
    onSelectJniBatchSize: (Int) -> Unit,
    onSelectJniContextSize: (Int) -> Unit,
    onUnloadJniModel: () -> Unit,
    onVoiceFolderSelected: (Uri?) -> Unit,
    onRefreshVoiceFolder: () -> Unit,
    onSelectVoiceModel: (LocalVoiceModelFile) -> Unit,
    onTestVoice: () -> Unit,
    onTestConnection: () -> Unit,
    onSelectImageGenBackend: (ImageGenBackend) -> Unit,
    onSelectImageGenSize: (Int, Int) -> Unit,
    onSelectImageGenSteps: (Int) -> Unit,
    onSetInjectMemoryContext: (Boolean) -> Unit,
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
    var imageGenEndpoint by remember(uiState.settings.imageGenEndpoint) {
        mutableStateOf(uiState.settings.imageGenEndpoint)
    }
    var imageGenNegativePrompt by remember(uiState.settings.imageGenNegativePrompt) {
        mutableStateOf(uiState.settings.imageGenNegativePrompt)
    }
    var imageGenApiKey by remember(uiState.settings.imageGenApiKey) {
        mutableStateOf(uiState.settings.imageGenApiKey)
    }
    var showImageApiKey by remember { mutableStateOf(false) }
    var agentsMdDraft by remember(uiState.settings.agentsMdContent) {
        mutableStateOf(uiState.settings.agentsMdContent)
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
        imageGenEndpoint = uiState.settings.imageGenEndpoint
        imageGenNegativePrompt = uiState.settings.imageGenNegativePrompt
        imageGenApiKey = uiState.settings.imageGenApiKey
        agentsMdDraft = uiState.settings.agentsMdContent
    }

    val voiceFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        onVoiceFolderSelected(uri)
    }

    val agentsMdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportAgentsMd(uri)
        }
    }

    val readmeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportReadmeUri(uri)
        }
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

        // 1.5 LOCAL JNI Tuning Card (4 compact controls)
        item(key = "local_jni_settings_card") {
            val jniCaps = uiState.jniCapabilities
            val physicalCores = remember { Runtime.getRuntime().availableProcessors().coerceIn(1, 8) }
            var threadsDraft by remember(uiState.settings.jniThreads) {
                mutableFloatStateOf(uiState.settings.jniThreads.coerceIn(1, 8).toFloat())
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_local_jni_card")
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
                                imageVector = Icons.Default.Memory,
                                contentDescription = null,
                                tint = GoldAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "LOCAL JNI",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = if (jniCaps.modelLoaded) {
                                "В RAM • ${jniCaps.nCtx} ctx"
                            } else {
                                "НЕ ЗАГРУЖЕНА"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (jniCaps.modelLoaded) EmeraldOk else TextMuted,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // 1. Потоки CPU (n_threads)
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Потоки CPU (n_threads)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "${threadsDraft.toInt()} (ядер: $physicalCores)",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanElectric,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = threadsDraft,
                            onValueChange = { threadsDraft = it },
                            onValueChangeFinished = {
                                onSelectJniThreads(threadsDraft.toInt().coerceIn(1, 8))
                            },
                            valueRange = 1f..8f,
                            steps = 6,
                            colors = SliderDefaults.colors(
                                thumbColor = CyanElectric,
                                activeTrackColor = CyanElectric,
                                inactiveTrackColor = ObsidianBg
                            ),
                            modifier = Modifier.testTag("jni_threads_slider")
                        )
                    }

                    // 2. Размер батча (n_batch)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Размер батча (n_batch)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            JNI_BATCH_OPTIONS.forEach { batch ->
                                val selected = uiState.settings.jniBatchSize == batch
                                Surface(
                                    onClick = { onSelectJniBatchSize(batch) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) CyanTealDark else ObsidianBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) CyanElectric else ObsidianCardBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("jni_batch_$batch")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "$batch",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) CyanElectric else TextSecondary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. Контекст (n_ctx)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Контекст (n_ctx)",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            JNI_CTX_OPTIONS.forEach { ctx ->
                                val selected = uiState.settings.jniContextSize == ctx
                                Surface(
                                    onClick = { onSelectJniContextSize(ctx) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) ObsidianSurfaceElevated else ObsidianBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) GoldAmber else ObsidianCardBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("jni_ctx_$ctx")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "$ctx",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) GoldAmber else TextSecondary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Сбросить модель (Unload)
                    OutlinedButton(
                        onClick = onUnloadJniModel,
                        enabled = jniCaps.modelLoaded,
                        border = BorderStroke(
                            1.dp,
                            if (jniCaps.modelLoaded) CoralError.copy(alpha = 0.75f) else ObsidianCardBorder
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (jniCaps.modelLoaded) CoralError else TextMuted,
                            disabledContentColor = TextMuted
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("jni_unload_ram_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = "Выгрузить модель из RAM",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Выгрузить из RAM", style = MaterialTheme.typography.labelLarge)
                    }

                    Text(
                        text = "Параметры применяются при следующей загрузке модели в JNI.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SFX-сигналы (17 WAV)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Локальные звуки на Wake, время, заметку, таймер, Retry и Stop",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = uiState.settings.sfxEnabled,
                            onCheckedChange = onToggleSfx,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TextPrimary,
                                checkedTrackColor = GoldAmber,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = ObsidianSurfaceElevated
                            ),
                            modifier = Modifier.testTag("settings_sfx_switch")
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

                    // STT Engine Selector (Android SpeechRecognizer / Vosk Offline JNI)
                    val voskCaps = uiState.voskCapabilities
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    tint = CyanElectric,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "РАСПОЗНАВАНИЕ РЕЧИ (STT)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Text(
                                text = if (voskCaps.voskLinked) "VOSK LINKED" else "JNI READY (FALLBACK)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (voskCaps.voskLinked) EmeraldOk else GoldAmber,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SttEngine.entries.forEach { stt ->
                                val isSelected = uiState.settings.sttEngine == stt
                                Surface(
                                    onClick = { onSelectSttEngine(stt) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) CyanTealDark else ObsidianBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) CyanElectric else ObsidianCardBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("stt_engine_${stt.name.lowercase()}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                                    ) {
                                        Text(
                                            text = stt.displayName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isSelected) CyanElectric else TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (!voskCaps.voskLinked) {
                            Text(
                                text = "Vosk JNI-мост собран; без libvosk.so используется Android STT.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Контекст Memory + история чата",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Передавать сохранённые факты и последние реплики в Termux/JNI",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = uiState.settings.injectMemoryContext,
                            onCheckedChange = onSetInjectMemoryContext,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TextPrimary,
                                checkedTrackColor = CyanGlow,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = ObsidianSurfaceElevated
                            ),
                            modifier = Modifier.testTag("inject_memory_context_switch")
                        )
                    }

                    Text(
                        text = "Подсказка Vision (Termux): запускайте llama-server с флагом --mmproj <файл> для анализа фото.",
                        style = MaterialTheme.typography.labelSmall,
                        color = GoldAmber
                    )
                }
            }
        }

        // 3.2 AGENTS.md Rules Card
        item(key = "agents_md_card") {
            val rulesLineCount = remember(agentsMdDraft) {
                agentsMdDraft.lines().count { it.isNotBlank() }
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.35f)),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = CyanElectric,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = "AGENTS.md (ПРАВИЛА)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                                val fileLabel = uiState.settings.agentsMdFileName.ifBlank { "Не загружен" }
                                Text(
                                    text = "$fileLabel • $rulesLineCount строк",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (rulesLineCount > 0) EmeraldOk else TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Switch(
                            checked = uiState.settings.agentsMdEnabled,
                            onCheckedChange = onToggleAgentsMd,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TextPrimary,
                                checkedTrackColor = CyanGlow,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = ObsidianSurfaceElevated
                            ),
                            modifier = Modifier.testTag("agents_md_enabled_switch")
                        )
                    }

                    Text(
                        text = "Импортируйте AGENTS.md с ПК или отредактируйте строки вручную — они автоматически добавляются в system prompt для Termux и LOCAL JNI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                agentsMdLauncher.launch(arrayOf("text/*", "text/markdown", "*/*"))
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanTealDark,
                                contentColor = CyanElectric
                            ),
                            border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_agents_md_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Загрузить AGENTS.md",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                agentsMdDraft = ""
                                onClearAgentsMd()
                            },
                            border = BorderStroke(1.dp, ObsidianCardBorder),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.testTag("clear_agents_md_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Очистить AGENTS.md",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Очистить", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    OutlinedTextField(
                        value = agentsMdDraft,
                        onValueChange = {
                            agentsMdDraft = it
                            onUpdateAgentsMdContent(it)
                        },
                        label = { Text("Правила из AGENTS.md") },
                        placeholder = {
                            Text(
                                text = "Например: отвечай кратко на русском, всегда сверяйся с memory.db",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        },
                        minLines = 3,
                        maxLines = 8,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agents_md_content_input")
                    )
                }
            }
        }

        // 3.3 README RAG (Local Docs Index in memory.db)
        item(key = "readme_rag_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("readme_rag_card")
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
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = EmeraldOk,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "README RAG (СПРАВКА)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = "Блоков: ${uiState.readmeChunkCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.readmeChunkCount > 0) EmeraldOk else TextMuted,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text(
                        text = "Встроенная справка README.md индексируется в SQLite memory.db (source = \"readme\"). При вопросах в промпт подставляются только 2–3 релевантных абзаца; на ПК эти блоки не синхронизируются.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onIndexBundledReadme,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanTealDark,
                                contentColor = CyanElectric
                            ),
                            border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("index_bundled_readme_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Переиндексировать встроенный README",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Индексировать",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                readmeLauncher.launch(arrayOf("text/*", "text/markdown", "*/*"))
                            },
                            border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldOk),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_readme_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOpen,
                                contentDescription = "Выбрать пользовательский README.md",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Выбрать .md",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3.5 Image Generation Card (SD / Flux / PC Agent)
        item(key = "image_generation_card") {
            val activeBackend = uiState.settings.imageGenBackend
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = GoldAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ГЕНЕРАЦИЯ ИЗОБРАЖЕНИЙ (SD / FLUX)",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ImageGenBackend.entries.forEach { backend ->
                            val isSelected = activeBackend == backend
                            Surface(
                                onClick = { onSelectImageGenBackend(backend) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) CyanTealDark else ObsidianBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) CyanElectric else ObsidianCardBorder
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_gen_backend_${backend.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = backend.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) CyanElectric else TextSecondary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = imageGenEndpoint,
                        onValueChange = { imageGenEndpoint = it },
                        label = { Text("Endpoint URL") },
                        supportingText = {
                            Text(
                                text = when (activeBackend) {
                                    ImageGenBackend.SD_WEBUI -> "SD WebUI / A1111: POST http://<host>:7860${activeBackend.defaultPath}"
                                    ImageGenBackend.PC_AGENT -> "PC Agent: POST http://<pcHost>${activeBackend.defaultPath} (если пусто)"
                                    ImageGenBackend.OPENAI_IMAGES -> "OpenAI / Flux: POST https://api.openai.com${activeBackend.defaultPath}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_image_gen_url_input")
                    )

                    Text(
                        text = "Размер и шаги",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SETTINGS_IMAGE_SIZES, key = { "${it.first}x${it.second}" }) { (w, h) ->
                            val active = uiState.settings.imageGenWidth == w &&
                                uiState.settings.imageGenHeight == h
                            Surface(
                                onClick = { onSelectImageGenSize(w, h) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) ObsidianSurfaceElevated else ObsidianBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) GoldAmber else ObsidianCardBorder
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = "${w}x${h}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) GoldAmber else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SETTINGS_IMAGE_STEPS, key = { "cfg_steps_$it" }) { steps ->
                            val active = uiState.settings.imageGenSteps == steps
                            Surface(
                                onClick = { onSelectImageGenSteps(steps) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) CyanTealDark else ObsidianBg,
                                border = BorderStroke(
                                    1.dp,
                                    if (active) CyanElectric else ObsidianCardBorder
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Text(
                                    text = "$steps шагов",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) CyanElectric else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = imageGenNegativePrompt,
                        onValueChange = { imageGenNegativePrompt = it },
                        label = { Text("Negative prompt") },
                        minLines = 1,
                        maxLines = 3,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_image_gen_negative_input")
                    )

                    OutlinedTextField(
                        value = imageGenApiKey,
                        onValueChange = { imageGenApiKey = it },
                        label = { Text("API Key (опционально для OpenAI / Flux)") },
                        singleLine = true,
                        visualTransformation = if (showImageApiKey) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showImageApiKey = !showImageApiKey }) {
                                Icon(
                                    imageVector = if (showImageApiKey) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = if (showImageApiKey) {
                                        "Скрыть ключ"
                                    } else {
                                        "Показать ключ"
                                    },
                                    tint = TextSecondary
                                )
                            }
                        },
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_image_gen_apikey_input")
                    )

                    Button(
                        onClick = {
                            onSaveSettings(
                                uiState.settings.copy(
                                    imageGenEndpoint = imageGenEndpoint.trim(),
                                    imageGenNegativePrompt = imageGenNegativePrompt.trim(),
                                    imageGenApiKey = imageGenApiKey.trim()
                                )
                            )
                            onShowMessage("Параметры генерации сохранены")
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldAmber,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_image_gen_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Сохранить параметры генерации", style = MaterialTheme.typography.labelLarge)
                    }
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val is8765 = pcHost.trim().endsWith(":8765")
                        val is8000 = pcHost.trim().endsWith(":8000")
                        Surface(
                            onClick = { onSelectPcHostPreset(8765) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (is8765) CyanTealDark else ObsidianBg,
                            border = BorderStroke(
                                1.dp,
                                if (is8765) CyanElectric else ObsidianCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("pc_host_preset_8765")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            ) {
                                Text(
                                    text = ":8765 mini_pc_agent",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (is8765) CyanElectric else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            onClick = { onSelectPcHostPreset(8000) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (is8000) ObsidianSurfaceElevated else ObsidianBg,
                            border = BorderStroke(
                                1.dp,
                                if (is8000) GoldAmber else ObsidianCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("pc_host_preset_8000")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                            ) {
                                Text(
                                    text = ":8000 FastAPI",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (is8000) GoldAmber else TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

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
                                        voicePitch = speechPitch,
                                        imageGenEndpoint = imageGenEndpoint.trim(),
                                        imageGenNegativePrompt = imageGenNegativePrompt.trim(),
                                        imageGenApiKey = imageGenApiKey.trim()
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
                                        voicePitch = speechPitch,
                                        imageGenEndpoint = imageGenEndpoint.trim(),
                                        imageGenNegativePrompt = imageGenNegativePrompt.trim(),
                                        imageGenApiKey = imageGenApiKey.trim()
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
