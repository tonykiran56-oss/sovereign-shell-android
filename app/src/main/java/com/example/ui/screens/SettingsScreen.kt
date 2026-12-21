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
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppSettingsState
import com.example.model.DeviceRamHelper
import com.example.model.SttEngine
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.notifications.NotificationAccessHelper
import com.example.ui.components.SelfTestDialog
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

private val JNI_BATCH_OPTIONS = listOf(128, 256, 512)
private val JNI_CTX_OPTIONS = listOf(1024, 2048, 3072, 4096)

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
    onDeleteRagSource: (String) -> Unit = {},
    onToggleSfx: (Boolean) -> Unit,
    onSelectSttEngine: (SttEngine) -> Unit,
    onSelectPcHostPreset: (Int) -> Unit,
    onSelectJniThreads: (Int) -> Unit,
    onSelectJniBatchSize: (Int) -> Unit,
    onSelectJniContextSize: (Int) -> Unit,
    onToggleJniKvCacheQ8: (Boolean) -> Unit,
    onToggleJniEnableMmap: (Boolean) -> Unit,
    onUnloadJniModel: () -> Unit,
    onTestVoice: () -> Unit,
    onTestConnection: () -> Unit,
    onSetInjectMemoryContext: (Boolean) -> Unit,
    onToggleSmartRouting: (Boolean) -> Unit = {},
    onToggleSmartOffload27b: (Boolean) -> Unit = {},
    onToggleNotificationCapture: (Boolean) -> Unit = {},
    onRunSelfTest: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showSelfTestDialog by remember { mutableStateOf(false) }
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
    var showPcToken by remember { mutableStateOf(false) }
    var systemPrompt by remember(uiState.settings.systemPrompt) {
        mutableStateOf(uiState.settings.systemPrompt)
    }
    var ttsEnabled by remember(uiState.settings.ttsEnabled) {
        mutableStateOf(uiState.settings.ttsEnabled)
    }
    var speechRate by remember(uiState.settings.voiceSpeechRate) {
        mutableFloatStateOf(uiState.settings.voiceSpeechRate)
    }
    var speechPitch by remember(uiState.settings.voicePitch) {
        mutableFloatStateOf(uiState.settings.voicePitch)
    }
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
        speechRate = uiState.settings.voiceSpeechRate
        speechPitch = uiState.settings.voicePitch
        agentsMdDraft = uiState.settings.agentsMdContent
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
        // 0. Diagnostics / Self-Test Card (v10.0)
        item(key = "selftest_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_selftest_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f).padding(end = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.HealthAndSafety,
                            contentDescription = null,
                            tint = CyanElectric,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "САМОПРОВЕРКА (SELFTEST)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = uiState.selfTestReport?.let {
                                    "OK: ${it.okCount} • WARN: ${it.warnCount} • FAIL: ${it.failCount}"
                                } ?: "JNI, GGUF, memory.db, RAG, SFX, Vosk, LAN, ОЗУ, батарея",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Button(
                        onClick = {
                            showSelfTestDialog = true
                            onRunSelfTest()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanTealDark,
                            contentColor = CyanElectric
                        ),
                        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("open_selftest_button")
                    ) {
                        Text("Проверить", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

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

        // 1.2 Smart Router & Structured Output (v10.3)
        item(key = "smart_router_and_json_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_smart_router_card")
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
                                imageVector = Icons.Default.AltRoute,
                                contentDescription = null,
                                tint = CyanElectric,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ДИСПЕТЧЕР И JSON (v10.3)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        val lastRoute = uiState.lastRouteLabel
                        if (!lastRoute.isNullOrBlank()) {
                            Text(
                                text = lastRoute,
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldOk,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Авто-роутинг (Smart Router)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Задачи ПК (бэкап, GPU, скрипты) идут на PC Agent; простые действия — локально.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = uiState.settings.smartRoutingEnabled,
                            onCheckedChange = onToggleSmartRouting,
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = CyanElectric),
                            modifier = Modifier.testTag("switch_smart_routing")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Smart Offload → 27B на ПК",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Эскалация сложных запросов и архитектуры (args.route = \"offload_27b\").",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = uiState.settings.smartOffload27bEnabled,
                            onCheckedChange = onToggleSmartOffload27b,
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = GoldAmber),
                            modifier = Modifier.testTag("switch_smart_offload_27b")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (uiState.notificationAccessGranted) EmeraldOk else GoldAmber,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "SMS/уведомления → JSON",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                            }
                            Text(
                                text = if (uiState.notificationAccessGranted) {
                                    "Доступ выдан • суммы, даты и трек-номера сохраняются в memory.db (source = \"sms_json\")."
                                } else {
                                    "Нет доступа • включите разрешение для локального разбора (без облака)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (uiState.notificationAccessGranted) EmeraldOk else TextSecondary
                            )
                        }
                        Switch(
                            checked = uiState.settings.notificationCaptureEnabled,
                            onCheckedChange = onToggleNotificationCapture,
                            colors = SwitchDefaults.colors(checkedThumbColor = ObsidianBg, checkedTrackColor = EmeraldOk),
                            modifier = Modifier.testTag("switch_notification_capture")
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            NotificationAccessHelper.openAccessSettings(context)
                                .onFailure { onShowMessage("Не удалось открыть настройки уведомлений: ${it.message}") }
                        },
                        border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldOk),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_notification_access_button")
                    ) {
                        Text(
                            text = if (uiState.notificationAccessGranted) {
                                "Доступ к уведомлениям: Выдано (открыть)"
                            } else {
                                "Выдать доступ к уведомлениям"
                            },
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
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
                    val recommendedCtx = remember(uiState.totalRamGb) {
                        DeviceRamHelper.defaultContextSizeForRam(uiState.totalRamGb)
                    }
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
                                            text = if (ctx == recommendedCtx) "$ctx ★" else "$ctx",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) GoldAmber else TextSecondary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = if (uiState.totalRamGb <= 4) {
                                "Устройство: ${uiState.totalRamGb} ГБ ОЗУ (свободно ${String.format("%.1f", uiState.availableRamGb)} ГБ) — рекомендуем n_ctx 1024–2048 с включённым Q8_0."
                            } else {
                                "Устройство: ${uiState.totalRamGb} ГБ ОЗУ (свободно ${String.format("%.1f", uiState.availableRamGb)} ГБ) — рекомендуем n_ctx 2048–4096 и n_batch 512."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanElectric.copy(alpha = 0.85f)
                        )
                    }

                    // 4. Сжатие KV-кэша (Q8_0)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Сжатие KV-кэша (Q8_0)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Экономит ~50% ОЗУ под контекст без потери качества",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = uiState.settings.jniKvCacheQ8,
                            onCheckedChange = onToggleJniKvCacheQ8,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TextPrimary,
                                checkedTrackColor = CyanGlow,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = ObsidianSurfaceElevated
                            ),
                            modifier = Modifier.testTag("jni_kv_cache_q8_switch")
                        )
                    }

                    // 5. Потоковая загрузка (mmap)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Потоковая загрузка (mmap)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Мгновенный старт и защита от вылета по памяти",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = uiState.settings.jniEnableMmap,
                            onCheckedChange = onToggleJniEnableMmap,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TextPrimary,
                                checkedTrackColor = CyanGlow,
                                uncheckedThumbColor = TextSecondary,
                                uncheckedTrackColor = ObsidianSurfaceElevated
                            ),
                            modifier = Modifier.testTag("jni_enable_mmap_switch")
                        )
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

        // 2. Voice & System Android TTS Card
        item(key = "voice_settings_card") {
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
                                text = "ГОЛОС (ANDROID TTS)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                        }
                        Text(
                            text = "SYSTEM TTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOk,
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
                                text = "Системный синтезатор речи Android",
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

                    Text(
                        text = "Для русской озвучки (например, на Redmi Pad SE) установите пакет русского голоса в настройках Google TTS (Спец. возможности → Синтез речи).",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )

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

                    OutlinedButton(
                        onClick = onTestVoice,
                        border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.7f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAmber),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Проверить голос (TTS)", style = MaterialTheme.typography.labelMedium)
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

                        Text(
                            text = if (!voskCaps.voskLinked) {
                                "Vosk JNI-мост собран; без libvosk.so используется Android STT. Работает только по кнопке микрофона (экономия батареи)."
                            } else {
                                "Офлайн Vosk активен только по кнопке микрофона (не слушает 24/7, бережёт батарею)."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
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
                        text = "Умная индексация по заголовкам #/## и целым блокам кода ``` (source = \"code\"). Поддерживаются .md/.txt/.py локально, а .pdf/.docx/.xlsx/.zip — через PC Agent (/api/v1/file). В RAG загружается по 2–3 релевантных блока; на ПК база не синхронизируется.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    if (uiState.ragDocuments.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rag_documents_list")
                        ) {
                            uiState.ragDocuments.forEach { doc ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ObsidianBg,
                                    border = BorderStroke(1.dp, ObsidianCardBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = doc.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "source: ${doc.source} • ${doc.chunkCount} бл.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onDeleteRagSource(doc.source) },
                                            modifier = Modifier.testTag("delete_rag_source_${doc.source}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "Удалить ${doc.displayName} из RAG",
                                                tint = CoralError,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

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
                                text = "README.md",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                readmeLauncher.launch(arrayOf("*/*"))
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
                                contentDescription = "Добавить файл в RAG",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Добавить файл",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
                                "POST http://<pcHost>/api/v1/command, /api/v1/memory/sync и /api/v1/vision",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_pc_host_input")
                    )

                    if (!pcHost.trim().startsWith("https://", ignoreCase = true)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = GoldAmber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cleartext_http_warning")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Предупреждение о незашифрованном HTTP",
                                    tint = GoldAmber,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "HTTP для Termux (localhost) и PC Agent: трафик не шифруется, используйте домашнюю сеть или Tailscale.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldAmber
                                )
                            }
                        }
                    }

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
                                    text = ":8765 PC Agent",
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
                        label = { Text("PC Bearer Token (обязателен для PC Agent)") },
                        supportingText = {
                            Text(
                                "Токен шифруется через Android Keystore (AES-256-GCM) и не попадает в резервные копии.",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldOk
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showPcToken) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPcToken = !showPcToken }) {
                                Icon(
                                    imageVector = if (showPcToken) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = if (showPcToken) "Скрыть токен" else "Показать токен",
                                    tint = TextSecondary
                                )
                            }
                        },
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

    if (showSelfTestDialog) {
        SelfTestDialog(
            report = uiState.selfTestReport,
            isRunning = uiState.isRunningSelfTest,
            onRerun = onRunSelfTest,
            onDismiss = { showSelfTestDialog = false }
        )
    }
}
