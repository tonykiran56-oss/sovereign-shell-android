package com.example.ui.screens

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AltRoute
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AppSettingsState
import com.example.model.DeviceRamHelper
import com.example.model.SttEngine
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.ui.components.AboutAndDonateCard
import com.example.ui.components.NetworkHostMode
import com.example.ui.components.SelfTestDialog
import com.example.ui.components.SettingsAccordionCard
import com.example.ui.components.detectNetworkHostMode
import com.example.ui.components.formatAgentsDisplayName
import com.example.ui.components.formatThreadsRu
import com.example.ui.components.stripEndpointHost
import com.example.ui.theme.CoralError
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.CyanTealDark
import com.example.ui.theme.EmeraldOk
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SovereignUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    onParseClipboardNotification: (String) -> Unit = {},
    onRunSelfTest: () -> Unit = {},
    onSetAmbientCoreEnabled: (Boolean) -> Unit = {},
    onSetAfterthoughtEnabled: (Boolean) -> Unit = {},
    onSetDeepSleepEnabled: (Boolean) -> Unit = {},
    onSetQuarantineEnabled: (Boolean) -> Unit = {},
    onEnableAmbientCoreOptIn: () -> Unit = {},
    onRunConsolidationNow: () -> Unit = {},
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showSelfTestDialog by remember { mutableStateOf(false) }

    // Accordion expansion state: AI Core open by default, others collapsed
    var aiCoreExpanded by remember { mutableStateOf(true) }
    var contextRagExpanded by remember { mutableStateOf(false) }
    var voiceSfxExpanded by remember { mutableStateOf(false) }
    var networkExpanded by remember { mutableStateOf(false) }
    var advancedNetworkExpanded by remember { mutableStateOf(false) }
    var experimentalExpanded by remember { mutableStateOf(false) }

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

    val persistCurrentDraft: (TargetBackend, String) -> Unit = { target, nextPcHost ->
        onSaveSettings(
            uiState.settings.copy(
                targetBackend = target,
                termuxEndpoint = termuxEndpoint.trim(),
                pcHost = nextPcHost.trim(),
                pcAuthToken = pcToken.trim(),
                systemPrompt = systemPrompt.trim(),
                ttsEnabled = ttsEnabled,
                voiceSpeechRate = speechRate,
                voicePitch = speechPitch
            )
        )
    }

    val applyNetworkMode: (NetworkHostMode) -> Unit = { mode ->
        val currentIp = stripEndpointHost(pcHost).substringBefore(':')
        val nextUrl = when (mode) {
            NetworkHostMode.LOCAL_DEVICE -> NetworkHostMode.LOCAL_DEVICE.defaultUrl
            NetworkHostMode.HOME_LAN -> {
                if (currentIp.startsWith("192.168.")) "http://$currentIp:8765"
                else NetworkHostMode.HOME_LAN.defaultUrl
            }
            NetworkHostMode.TAILSCALE -> {
                if (currentIp.startsWith("100.")) "http://$currentIp:8765"
                else NetworkHostMode.TAILSCALE.defaultUrl
            }
        }
        pcHost = nextUrl
        persistCurrentDraft(selectedTarget, nextUrl)
        val note = if (mode == NetworkHostMode.LOCAL_DEVICE) {
            "Режим: loopback телефона (Termux, не PC Agent)"
        } else {
            "Режим «${mode.title}»: $nextUrl"
        }
        onShowMessage(note)
    }

    val cleanPcHostLabel = remember(pcHost) {
        stripEndpointHost(pcHost).substringBefore(':')
    }
    val cleanTermuxLabel = remember(termuxEndpoint) {
        stripEndpointHost(termuxEndpoint)
    }
    val cleanAgentsFileName = remember(uiState.settings.agentsMdFileName) {
        formatAgentsDisplayName(uiState.settings.agentsMdFileName)
    }

    val aiCoreStatus = when (selectedTarget) {
        TargetBackend.LOCAL_JNI ->
            "LOCAL JNI • ${uiState.settings.jniContextSize} ctx • ${formatThreadsRu(uiState.settings.jniThreads)}"
        TargetBackend.TERMUX ->
            "TERMUX • $cleanTermuxLabel"
        TargetBackend.PC_AGENT ->
            "PC AGENT • $cleanPcHostLabel"
    }

    val agentsActive = uiState.settings.agentsMdEnabled && agentsMdDraft.isNotBlank()
    val contextRagStatus =
        "AGENTS.md ${if (agentsActive) "вкл" else "выкл"} • ${uiState.readmeChunkCount} блоков RAG"

    val sttShort = if (uiState.settings.sttEngine == SttEngine.VOSK_OFFLINE) "Vosk JNI" else "Android STT"
    val voiceSfxStatus = "$sttShort • TTS ${String.format(Locale.US, "%.2fx", speechRate)}"

    val networkStatus =
        "$cleanPcHostLabel • Router ${if (uiState.settings.smartRoutingEnabled) "вкл" else "выкл"}"

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. ⚡ AI Core (expanded by default)
        item(key = "group_ai_core") {
            SettingsAccordionCard(
                title = "⚡ Движок и модель (AI Core)",
                statusText = aiCoreStatus,
                expanded = aiCoreExpanded,
                accentColor = CyanElectric,
                onToggle = { aiCoreExpanded = !aiCoreExpanded },
                testTag = "settings_group_ai_core"
            ) {
                // Backend Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TargetBackend.entries.forEach { target ->
                        val isSelected = selectedTarget == target
                        Surface(
                            onClick = {
                                selectedTarget = target
                                persistCurrentDraft(target, pcHost)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) CyanTealDark else ObsidianBg,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) CyanElectric else ObsidianCardBorder
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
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

                // Backend-specific settings ONLY (hides unrelated engine options)
                when (selectedTarget) {
                    TargetBackend.LOCAL_JNI -> {
                        val jniCaps = uiState.jniCapabilities
                        val physicalCores = remember { Runtime.getRuntime().availableProcessors().coerceIn(1, 8) }
                        var threadsDraft by remember(uiState.settings.jniThreads) {
                            mutableFloatStateOf(uiState.settings.jniThreads.coerceIn(1, 8).toFloat())
                        }
                        val recommendedCtx = remember(uiState.totalRamGb) {
                            DeviceRamHelper.defaultContextSizeForRam(uiState.totalRamGb)
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.testTag("settings_local_jni_card")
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
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Параметры llama.cpp (NDK)",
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

                            // n_threads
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

                            // n_batch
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

                            // n_ctx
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
                                        "ОЗУ: ${uiState.totalRamGb} ГБ (свободно ${String.format(Locale.US, "%.1f", uiState.availableRamGb)} ГБ) — рекомендуем 1024–2048 с Q8_0."
                                    } else {
                                        "ОЗУ: ${uiState.totalRamGb} ГБ (свободно ${String.format(Locale.US, "%.1f", uiState.availableRamGb)} ГБ) — рекомендуем 2048–4096 и batch 512."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanElectric.copy(alpha = 0.85f)
                                )
                            }

                            // KV Q8_0
                            SettingsSwitchRow(
                                title = "Сжатие KV-кэша (Q8_0)",
                                subtitle = "Экономит ~50% ОЗУ под контекст",
                                checked = uiState.settings.jniKvCacheQ8,
                                onCheckedChange = onToggleJniKvCacheQ8,
                                testTag = "jni_kv_cache_q8_switch"
                            )

                            // mmap
                            SettingsSwitchRow(
                                title = "Потоковая загрузка (mmap)",
                                subtitle = "Быстрый старт и защита от вылета по памяти",
                                checked = uiState.settings.jniEnableMmap,
                                onCheckedChange = onToggleJniEnableMmap,
                                testTag = "jni_enable_mmap_switch"
                            )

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

                    TargetBackend.TERMUX -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, ObsidianCardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Terminal,
                                        contentDescription = null,
                                        tint = CyanElectric,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Локальный сервер Termux",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = "Endpoint: $termuxEndpoint",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = CyanElectric,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Для Vision запускайте llama-server с флагом --mmproj <файл>. Изменить URL можно в группе «Сеть и интеграции → Расширенные».",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                OutlinedButton(
                                    onClick = {
                                        networkExpanded = true
                                        advancedNetworkExpanded = true
                                    },
                                    border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.55f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Открыть URL в «Сеть и интеграции»", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    TargetBackend.PC_AGENT -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ObsidianBg,
                            border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.35f)),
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SettingsEthernet,
                                            contentDescription = null,
                                            tint = EmeraldOk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "PC Agent (удалённое ядро)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    detectNetworkHostMode(pcHost)?.let { mode ->
                                        Text(
                                            text = mode.title,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldOk
                                        )
                                    }
                                }
                                Text(
                                    text = "Хост: $pcHost",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = CyanElectric,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                uiState.connectionTestStatus?.let { status ->
                                    Text(
                                        text = status,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (status.startsWith("OK")) EmeraldOk else CoralError
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { networkExpanded = true },
                                        border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.55f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Настроить сеть", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = onTestConnection,
                                        enabled = !uiState.isTestingConnection,
                                        border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.65f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAmber),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (uiState.isTestingConnection) {
                                            CircularProgressIndicator(
                                                color = GoldAmber,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text("Тест связи", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. 🧠 Context & RAG (collapsed by default)
        item(key = "group_context_rag") {
            val rulesLineCount = remember(agentsMdDraft) {
                agentsMdDraft.lines().count { it.isNotBlank() }
            }
            SettingsAccordionCard(
                title = "🧠 Промпт, правила и память (Context & RAG)",
                statusText = contextRagStatus,
                expanded = contextRagExpanded,
                accentColor = EmeraldOk,
                onToggle = { contextRagExpanded = !contextRagExpanded },
                testTag = "settings_group_context_rag"
            ) {
                // System Prompt Presets
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "SYSTEM PROMPT",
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
                                ),
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) CyanElectric else TextSecondary
                                    )
                                }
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

                    SettingsSwitchRow(
                        title = "Контекст Memory + история чата",
                        subtitle = "Передавать сохранённые факты и последние реплики",
                        checked = uiState.settings.injectMemoryContext,
                        onCheckedChange = onSetInjectMemoryContext,
                        testTag = "inject_memory_context_switch"
                    )
                }

                HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.65f))

                // AGENTS.md Rules (clean filename)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Text(
                                    text = "$cleanAgentsFileName • $rulesLineCount строк",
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
                        maxLines = 7,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("agents_md_content_input")
                    )
                }

                HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.65f))

                // README RAG (FTS5 + BM25)
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("readme_rag_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "БАЗА ЗНАНИЙ README RAG",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "Блоков: ${uiState.readmeChunkCount}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.readmeChunkCount > 0) EmeraldOk else TextMuted,
                            fontWeight = FontWeight.Bold
                        )
                    }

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
                                contentDescription = "Переиндексировать README.md",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "README.md",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = { readmeLauncher.launch(arrayOf("*/*")) },
                            border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldOk),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_readme_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Добавить файл в RAG",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Добавить",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }

                    Text(
                        text = "Локально: .md/.txt/.py (FTS5 + BM25). Сложные .pdf/.docx/.xlsx/.zip разбираются через PC Agent.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }

        // 3. 🎙️ Voice & SFX (collapsed by default)
        item(key = "group_voice_sfx") {
            val voskCaps = uiState.voskCapabilities
            SettingsAccordionCard(
                title = "🎙️ Голос и звук (Voice & SFX)",
                statusText = voiceSfxStatus,
                expanded = voiceSfxExpanded,
                accentColor = GoldAmber,
                onToggle = { voiceSfxExpanded = !voiceSfxExpanded },
                testTag = "settings_group_voice_sfx"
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
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ОЗВУЧКА ОТВЕТОВ (ANDROID TTS)",
                            style = MaterialTheme.typography.labelSmall,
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

                SettingsSwitchRow(
                    title = "Озвучка ответов (TTS)",
                    subtitle = "Системный синтезатор речи Android",
                    checked = ttsEnabled,
                    onCheckedChange = {
                        ttsEnabled = it
                        onSaveSettings(uiState.settings.copy(ttsEnabled = it))
                    }
                )

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Скорость речи", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            String.format(Locale.US, "%.2fx", speechRate),
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanElectric
                        )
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
                        Text("Тон / Pitch", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Text(
                            String.format(Locale.US, "%.2fx", speechPitch),
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldAmber
                        )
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

                Text(
                    text = "Для русской озвучки установите пакет русского голоса в Google TTS (Спец. возможности → Синтез речи).",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )

                HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.65f))

                // STT Selector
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
                            text = if (voskCaps.voskLinked) "VOSK LINKED" else "FALLBACK READY",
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
                            "Без libvosk.so автоматически работает системный Android STT."
                        } else {
                            "Офлайн Vosk активен только по нажатию микрофона."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }

                HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.65f))

                // SFX
                SettingsSwitchRow(
                    title = "SFX-сигналы (17 WAV)",
                    subtitle = "Локальные звуки на Wake, время, заметку, таймер, Retry и Stop",
                    checked = uiState.settings.sfxEnabled,
                    onCheckedChange = onToggleSfx,
                    testTag = "settings_sfx_switch",
                    trackColor = GoldAmber
                )
            }
        }

        // 4. 🌐 Network & Smart Router (collapsed by default)
        item(key = "group_network_router") {
            val activeNetworkMode = detectNetworkHostMode(pcHost)
            val advChevron by animateFloatAsState(
                targetValue = if (advancedNetworkExpanded) 180f else 0f,
                animationSpec = tween(180),
                label = "adv_chevron"
            )
            SettingsAccordionCard(
                title = "🌐 Сеть и интеграции (Network & Smart Router)",
                statusText = networkStatus,
                expanded = networkExpanded,
                accentColor = CyanElectric,
                onToggle = { networkExpanded = !networkExpanded },
                testTag = "settings_group_network"
            ) {
                // 3 Network Mode Buttons (like PC)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "РЕЖИМ ПОДКЛЮЧЕНИЯ (HTTP ENDPOINTS)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        NetworkHostMode.entries.forEach { mode ->
                            val isSelected = activeNetworkMode == mode
                            val icon = when (mode) {
                                NetworkHostMode.LOCAL_DEVICE -> Icons.Default.PhoneAndroid
                                NetworkHostMode.HOME_LAN -> Icons.Default.Lan
                                NetworkHostMode.TAILSCALE -> Icons.Default.VpnLock
                            }
                            val accent = when (mode) {
                                NetworkHostMode.LOCAL_DEVICE -> GoldAmber
                                NetworkHostMode.HOME_LAN -> CyanElectric
                                NetworkHostMode.TAILSCALE -> EmeraldOk
                            }
                            Surface(
                                onClick = { applyNetworkMode(mode) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) accent.copy(alpha = 0.14f) else ObsidianBg,
                                border = BorderStroke(
                                    width = if (isSelected) 1.3.dp else 1.dp,
                                    color = if (isSelected) accent else ObsidianCardBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("network_mode_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (isSelected) accent else TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mode.title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) accent else TextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = when (mode) {
                                                NetworkHostMode.LOCAL_DEVICE -> "http://127.0.0.1:8765 • loopback телефона (не для PC Agent)"
                                                NetworkHostMode.HOME_LAN -> "http://192.168.x.x:8765 • LAN, локальный IP ПК"
                                                NetworkHostMode.TAILSCALE -> "http://100.x.x.x:8765 • Tailscale IP ПК"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.5.sp,
                                                fontFamily = JetBrainsMonoFamily
                                            ),
                                            color = if (isSelected) TextPrimary.copy(alpha = 0.85f) else TextMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // PC Host input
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

                // Quick port toggle (:8765 / :8000)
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
                        border = BorderStroke(1.dp, if (is8765) CyanElectric else ObsidianCardBorder),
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
                                maxLines = 1
                            )
                        }
                    }

                    Surface(
                        onClick = { onSelectPcHostPreset(8000) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (is8000) ObsidianSurfaceElevated else ObsidianBg,
                        border = BorderStroke(1.dp, if (is8000) GoldAmber else ObsidianCardBorder),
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
                                maxLines = 1
                            )
                        }
                    }
                }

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
                                text = "HTTP без шифрования: используйте домашнюю сеть или Tailscale.",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldAmber
                            )
                        }
                    }
                }

                // Bearer Token
                OutlinedTextField(
                    value = pcToken,
                    onValueChange = { pcToken = it },
                    label = { Text("PC Bearer Token (обязателен для PC Agent)") },
                    supportingText = {
                        Text(
                            "Шифруется в Android Keystore (AES-256-GCM).",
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

                // Save & Test buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            persistCurrentDraft(selectedTarget, pcHost)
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
                            persistCurrentDraft(selectedTarget, pcHost)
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

                // Spoiler: Advanced (Termux URL)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ObsidianBg,
                    border = BorderStroke(1.dp, ObsidianCardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_advanced_network_spoiler")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { advancedNetworkExpanded = !advancedNetworkExpanded }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Расширенные (Termux URL)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ExpandMore,
                                contentDescription = if (advancedNetworkExpanded) "Скрыть расширенные" else "Показать расширенные",
                                tint = TextSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(advChevron)
                            )
                        }

                        AnimatedVisibility(
                            visible = advancedNetworkExpanded,
                            enter = expandVertically(tween(180)) + fadeIn(tween(160)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = termuxEndpoint,
                                    onValueChange = { termuxEndpoint = it },
                                    label = { Text("Termux LLM URL") },
                                    supportingText = {
                                        Text(
                                            "По умолчанию 127.0.0.1:8080/v1/chat/completions",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    },
                                    singleLine = true,
                                    colors = fieldColors,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_termux_url_input")
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.65f))

                // Smart Router & Smart Offload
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
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "SMART ROUTER",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    val lastRoute = uiState.lastRouteLabel
                    Text(
                        text = if (!lastRoute.isNullOrBlank()) lastRoute else "Play Protect Safe",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldOk,
                        fontWeight = FontWeight.Bold
                    )
                }

                SettingsSwitchRow(
                    title = "Авто-роутинг (Smart Router)",
                    subtitle = "Опционально: задачи ПК идут на PC Agent; простые — локально.",
                    checked = uiState.settings.smartRoutingEnabled,
                    onCheckedChange = onToggleSmartRouting,
                    testTag = "switch_smart_routing"
                )

                SettingsSwitchRow(
                    title = "Smart Offload → 27B на ПК",
                    subtitle = "Опционально: эскалация сложных запросов (route = \"offload_27b\").",
                    checked = uiState.settings.smartOffload27bEnabled,
                    onCheckedChange = onToggleSmartOffload27b,
                    testTag = "switch_smart_offload_27b",
                    trackColor = GoldAmber
                )

                HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.65f))

                // Manual SMS/Receipt Parser
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "SMS / чек / доставка → JSON (вручную)",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Без доступа к уведомлениям (Play Protect Safe): скопируйте текст и нажмите кнопку.",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                    OutlinedButton(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val text = cb?.primaryClip?.takeIf { it.itemCount > 0 }
                                ?.getItemAt(0)
                                ?.coerceToText(context)
                                ?.toString()
                                ?.trim()
                                .orEmpty()
                            if (text.isBlank()) {
                                onShowMessage("Буфер обмена пуст — скопируйте текст SMS, чека или доставки")
                            } else {
                                onParseClipboardNotification(text)
                            }
                        },
                        border = BorderStroke(1.dp, EmeraldOk.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = EmeraldOk),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_notification_json_button")
                    ) {
                        Text(
                            text = "Разобрать текст из буфера → memory.db",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }

        // 4b. 🧪 Experimental Features (Ambient Core hidden in collapsed spoiler by default)
        item(key = "section_experimental_ambient") {
            val ambientPrefs = uiState.ambientCorePrefs
            val ambientActive = ambientPrefs.ambientCoreEnabled &&
                (ambientPrefs.afterthoughtEnabled || ambientPrefs.deepSleepEnabled)
            val experimentalStatus = if (ambientActive) {
                "Ambient Core: вкл • карантин ${if (ambientPrefs.quarantineEnabled) "вкл" else "выкл"}"
            } else {
                "Ambient Core: выкл (opt-in)"
            }
            SettingsAccordionCard(
                title = "🧪 Экспериментальные функции",
                statusText = experimentalStatus,
                expanded = experimentalExpanded,
                accentColor = GoldAmber,
                onToggle = { experimentalExpanded = !experimentalExpanded },
                testTag = "settings_experimental_spoiler"
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_ambient_core_card")
                ) {
                    SettingsSwitchRow(
                        title = "Автономный цикл (Ambient Core)",
                        subtitle = "Рефлексия, глубокий сон и карантин памяти",
                        checked = ambientPrefs.ambientCoreEnabled,
                        onCheckedChange = onSetAmbientCoreEnabled,
                        testTag = "ambient_core_master_switch"
                    )

                    if (!ambientPrefs.afterthoughtEnabled || !ambientPrefs.deepSleepEnabled) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = GoldAmber.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ambient_opt_in_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Авто-запись и ночной сон выключены по умолчанию для защиты базы знаний от шума.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = GoldAmber,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = onEnableAmbientCoreOptIn,
                                    border = BorderStroke(1.dp, GoldAmber.copy(alpha = 0.72f)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GoldAmber),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("ambient_opt_in_enable_button")
                                ) {
                                    Text(
                                        text = "Включить",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = ambientPrefs.ambientCoreEnabled,
                        enter = expandVertically(tween(200)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.5f))
                            SettingsSwitchRow(
                                title = "Послесвечение",
                                subtitle = "микро-рефлексия во время TTS, лимит 40 токенов",
                                checked = ambientPrefs.afterthoughtEnabled,
                                onCheckedChange = onSetAfterthoughtEnabled,
                                testTag = "ambient_afterthought_switch"
                            )
                            SettingsSwitchRow(
                                title = "Глубокий сон",
                                subtitle = "консолидация раз в 6 ч. на зарядке при АКБ < 38 °C",
                                checked = ambientPrefs.deepSleepEnabled,
                                onCheckedChange = onSetDeepSleepEnabled,
                                testTag = "ambient_deep_sleep_switch"
                            )
                            SettingsSwitchRow(
                                title = "Карантин памяти",
                                subtitle = "буфер staging → verified перед записью в ядро",
                                checked = ambientPrefs.quarantineEnabled,
                                onCheckedChange = onSetQuarantineEnabled,
                                testTag = "ambient_quarantine_switch"
                            )
                        }
                    }

                    HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.5f))

                    val sleepTimeText = if (ambientPrefs.lastSleepTs > 0L) {
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ambientPrefs.lastSleepTs))
                    } else {
                        "--:--"
                    }
                    val tempText = if (ambientPrefs.lastSleepTs > 0L) {
                        String.format(Locale.US, "%.1f °C", ambientPrefs.lastSleepTempC)
                    } else {
                        "-- °C"
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Последний сон: $sleepTimeText • +${ambientPrefs.lastSleepFactCount} фактов • АКБ $tempText",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp
                            ),
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                                .testTag("ambient_sleep_status_text")
                        )

                        OutlinedButton(
                            onClick = onRunConsolidationNow,
                            border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.72f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanElectric),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("ambient_consolidate_now_button")
                        ) {
                            Text(
                                text = "[ СЖАТЬ СЕЙЧАС ]",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 5. 🛡️ Diagnostics (Self-Test compact strip at bottom)
        item(key = "group_diagnostics_selftest") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ObsidianSurface,
                border = BorderStroke(1.dp, CyanElectric.copy(alpha = 0.42f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_selftest_card")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.HealthAndSafety,
                            contentDescription = null,
                            tint = CyanElectric,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "🛡️ Диагностика (Self-Test)",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = uiState.selfTestReport?.let {
                                    "OK: ${it.okCount} • WARN: ${it.warnCount} • FAIL: ${it.failCount}"
                                } ?: "JNI, GGUF, RAG, Vosk, LAN, ОЗУ",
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
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("open_selftest_button")
                    ) {
                        Text(
                            text = "Проверить систему",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 6. About & Donate (GitHub + TON)
        item(key = "about_donate_card") {
            AboutAndDonateCard(
                context = context,
                onShowMessage = onShowMessage
            )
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

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
    trackColor: androidx.compose.ui.graphics.Color = CyanGlow
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextPrimary,
                checkedTrackColor = trackColor,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = ObsidianSurfaceElevated
            ),
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}
