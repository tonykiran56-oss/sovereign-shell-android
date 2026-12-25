package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.SfxEvent
import com.example.model.ShellTab
import com.example.model.TargetBackend
import com.example.nativebridge.VoskSttEngine
import java.util.concurrent.atomic.AtomicBoolean
import com.example.telemetry.DeviceTelemetry
import com.example.telemetry.DeviceTelemetryReader
import com.example.ui.components.TelemetryStatusStrip
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.ModelsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CyanElectric
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianCardBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.HudFadingDivider
import com.example.ui.theme.SovereignShellTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.hudCosmicBackground
import com.example.viewmodel.SovereignViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.log10
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            SovereignShellTheme {
                SovereignShellApp()
            }
        }
    }
}

@Composable
fun SovereignShellApp(
    viewModel: SovereignViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val telemetryReader = remember(context) { DeviceTelemetryReader(context.applicationContext) }
    var deviceTelemetry by remember { mutableStateOf(DeviceTelemetry()) }

    LaunchedEffect(telemetryReader) {
        while (isActive) {
            val snapshot = withContext(Dispatchers.IO) {
                telemetryReader.read()
            }
            deviceTelemetry = snapshot
            delay(2500L)
        }
    }

    LaunchedEffect(uiState.userBannerMessage) {
        val msg = uiState.userBannerMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissBanner()
        }
    }

    BackHandler(enabled = uiState.selectedTab != ShellTab.CHAT) {
        viewModel.selectTab(ShellTab.CHAT)
    }

    val speechRecognizer = remember {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            SpeechRecognizer.createSpeechRecognizer(context)
        } else {
            null
        }
    }

    DisposableEffect(speechRecognizer) {
        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                viewModel.updateVoiceRms(rmsdB)
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                viewModel.setListening(false)
            }
            override fun onError(error: Int) {
                viewModel.setListening(false)
                if (error != SpeechRecognizer.ERROR_CLIENT &&
                    error != SpeechRecognizer.ERROR_NO_MATCH
                ) {
                    viewModel.showBanner("Ошибка распознавания речи ($error)")
                }
            }
            override fun onResults(results: Bundle?) {
                viewModel.setListening(false)
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spokenText = matches?.firstOrNull()?.trim()
                if (!spokenText.isNullOrEmpty()) {
                    viewModel.sendMessage(spokenText)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }
        speechRecognizer?.setRecognitionListener(listener)
        onDispose {
            speechRecognizer?.destroy()
        }
    }

    val uiScope = rememberCoroutineScope()
    var voskRecordJob by remember { mutableStateOf<Job?>(null) }
    val discardVoskResult = remember { AtomicBoolean(false) }

    LaunchedEffect(uiState.isListening) {
        if (!uiState.isListening && voskRecordJob?.isActive == true) {
            discardVoskResult.set(true)
            voskRecordJob?.cancel()
        }
    }

    val startAndroidSpeechFallback = {
        if (speechRecognizer == null) {
            viewModel.showBanner("Распознавание речи недоступно на этом устройстве")
        } else {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            viewModel.playSfx(SfxEvent.WAKE)
            viewModel.setListening(true, amplitude = 0.4f)
            speechRecognizer.startListening(intent)
        }
    }

    @SuppressLint("MissingPermission")
    val startVoskCapture: () -> Boolean = {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) {
            false
        } else {
            val bufSize = (minBuf * 2).coerceAtLeast(4096)
            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufSize
                )
            }.getOrNull()
            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                false
            } else {
                discardVoskResult.set(false)
                viewModel.playSfx(SfxEvent.WAKE)
                viewModel.setListening(true, amplitude = 0.35f)
                voskRecordJob = uiScope.launch(Dispatchers.IO) {
                    val pcm = ShortArray(2048)
                    val finalBuffer = StringBuilder()
                    try {
                        recorder.startRecording()
                        while (isActive) {
                            val read = recorder.read(pcm, 0, pcm.size)
                            if (read <= 0) continue
                            var sumSq = 0.0
                            for (i in 0 until read) {
                                val v = pcm[i].toDouble()
                                sumSq += v * v
                            }
                            val rms = sqrt(sumSq / read.coerceAtLeast(1))
                            val rmsDb = if (rms > 1.0) (20.0 * log10(rms / 32768.0) + 12.0).toFloat() else -2f
                            withContext(Dispatchers.Main) {
                                viewModel.updateVoiceRms(rmsDb.coerceIn(-2f, 12f))
                            }
                            val json = VoskSttEngine.acceptWaveform(pcm, read)
                            if (json.isNotBlank()) {
                                val text = runCatching { JSONObject(json).optString("text", "") }.getOrDefault("")
                                if (text.isNotBlank()) {
                                    if (finalBuffer.isNotEmpty()) finalBuffer.append(' ')
                                    finalBuffer.append(text.trim())
                                    if (viewModel.uiState.value.settings.targetBackend.autoReleaseMicAfterCommand) {
                                        break
                                    }
                                }
                            }
                        }
                    } finally {
                        runCatching { recorder.stop() }
                        runCatching { recorder.release() }
                        val shouldSend = !discardVoskResult.getAndSet(false)
                        if (shouldSend) {
                            val tailJson = VoskSttEngine.finalResult()
                            val tailText = runCatching { JSONObject(tailJson).optString("text", "") }.getOrDefault("")
                            if (tailText.isNotBlank()) {
                                if (finalBuffer.isNotEmpty()) finalBuffer.append(' ')
                                finalBuffer.append(tailText.trim())
                            }
                        }
                        val spoken = if (shouldSend) finalBuffer.toString().trim() else ""
                        withContext(NonCancellable + Dispatchers.Main) {
                            viewModel.setListening(false)
                            voskRecordJob = null
                            if (spoken.isNotEmpty()) {
                                viewModel.sendMessage(spoken)
                            }
                        }
                    }
                }
                true
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, speechRecognizer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                // Vosk only runs on button press — stop immediately when app leaves foreground (saves battery)
                if (voskRecordJob?.isActive == true) {
                    voskRecordJob?.cancel()
                    voskRecordJob = null
                }
                runCatching { speechRecognizer?.stopListening() }
                viewModel.setListening(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            voskRecordJob?.cancel()
            voskRecordJob = null
        }
    }

    val startVoiceInput: () -> Unit = {
        if (uiState.isListening) {
            if (voskRecordJob?.isActive == true) {
                voskRecordJob?.cancel()
            } else {
                speechRecognizer?.stopListening()
                viewModel.setListening(false)
            }
        } else {
            uiScope.launch {
                val useVosk = viewModel.ensureVoskReadyForVoiceInput()
                if (useVosk) {
                    val started = startVoskCapture()
                    if (!started) {
                        startAndroidSpeechFallback()
                    }
                } else {
                    startAndroidSpeechFallback()
                }
            }
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceInput()
        } else {
            viewModel.showBanner("Разрешение на микрофон отклонено")
        }
    }

    val handleMicClick = {
        viewModel.abortReflectionImmediately()
        val hasAudioPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudioPermission) {
            startVoiceInput()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = ObsidianSurface,
                    contentColor = CyanElectric
                )
            }
        },
        modifier = Modifier
            .fillMaxSize()
            .hudCosmicBackground()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            // Top Title (high-contrast cyber terminal header)
            Text(
                text = stringResource(R.string.shell_title),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = androidx.compose.ui.unit.TextUnit(1.6f, androidx.compose.ui.unit.TextUnitType.Sp)
                ),
                color = Color(0xFFF2F9FF),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 5.dp)
            )

            // Compact live telemetry strip (CTX % / Thermal / RAM / CPU)
            TelemetryStatusStrip(
                telemetry = deviceTelemetry,
                contextUsedTokens = uiState.contextUsedTokens,
                contextMaxTokens = uiState.contextMaxTokens,
                isPcBackend = uiState.settings.targetBackend == TargetBackend.PC_AGENT,
                isEcoModeActive = uiState.isEcoModeActive || uiState.isThermalBlocked,
                isQuietMode = uiState.isQuietMode,
                onClearHistory = { viewModel.clearChat() }
            )
            Spacer(modifier = Modifier.height(2.dp))

            // 4-Tab Bar (Chat | Models | Settings | Memory)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ShellTab.entries.forEach { tab ->
                    val selected = uiState.selectedTab == tab
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { viewModel.selectTab(tab) }
                            .padding(top = 10.dp)
                            .testTag("nav_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = tab.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) TextPrimary else TextSecondary,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(
                                    brush = if (selected) {
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                CyanElectric.copy(alpha = 0.25f),
                                                CyanElectric,
                                                CyanElectric.copy(alpha = 0.25f)
                                            )
                                        )
                                    } else {
                                        Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                    }
                                )
                        )
                    }
                }
            }
            HudFadingDivider(color = CyanElectric, alpha = 0.26f)

            // Active Tab Content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (uiState.selectedTab) {
                    ShellTab.CHAT -> ChatScreen(
                        uiState = uiState,
                        onToggleTarget = viewModel::toggleTargetBackendQuick,
                        onSelectMode = viewModel::selectMode,
                        onToggleChatExpanded = viewModel::toggleChatExpanded,
                        onSelectPromptPreset = viewModel::selectPromptPreset,
                        onUpdatePromptText = viewModel::updateActiveSystemPrompt,
                        onSaveCustomPrompt = viewModel::addCustomPromptPreset,
                        onSendMessage = viewModel::sendMessage,
                        onStopGeneration = { viewModel.stopAll() },
                        onRetryLastRequest = viewModel::retryLastRequest,
                        onInstantReply = viewModel::appendInstantAssistantReply,
                        onAddQuickNote = viewModel::addQuickNote,
                        onSetFlashlightEnabled = viewModel::setFlashlightEnabled,
                        onShowMessage = viewModel::showBanner,
                        onClearChat = viewModel::clearChat,
                        onPinMessage = viewModel::pinMessageToMemory,
                        onAttachImageUri = viewModel::attachImageFromUri,
                        onAttachCameraBitmap = viewModel::attachCapturedBitmap,
                        onClearAttachedImage = viewModel::clearAttachedImage,
                        onAttachFileUri = viewModel::attachFileFromUri,
                        onClearAttachedFile = viewModel::clearAttachedFile,
                        onSaveImageToGallery = viewModel::saveImageToGallery,
                        onMicClick = handleMicClick,
                        onToggleTts = viewModel::setTtsEnabled,
                        onPlaySfx = viewModel::playSfx,
                        onPerformAmbientAction = viewModel::performAmbientAction,
                        onDismissAmbientNotice = viewModel::dismissAmbientNotice,
                        isOrbVisible = (uiState.selectedTab == ShellTab.CHAT) && !uiState.isChatExpanded
                    )

                    ShellTab.MODELS -> ModelsScreen(
                        uiState = uiState,
                        onFolderSelected = viewModel::onSafFolderSelected,
                        onRefreshFolder = { viewModel.refreshLocalFiles() },
                        onDownloadModel = viewModel::downloadModel,
                        onCancelDownload = viewModel::cancelDownload,
                        onActivateModel = viewModel::activateModel,
                        onVerifyLocalFile = viewModel::verifyLocalFileSha256,
                        onLoadLocalFileIntoJni = viewModel::loadLocalFileIntoJni,
                        onUnloadJniModel = viewModel::unloadJniModel,
                        onAddCustomModel = viewModel::addCustomModel,
                        onDownloadVoskModel = viewModel::downloadVoskModel,
                        onCancelVoskDownload = viewModel::cancelVoskDownload,
                        onDeleteVoskModel = viewModel::deleteVoskModel
                    )

                    ShellTab.SETTINGS -> SettingsScreen(
                        uiState = uiState,
                        onSaveSettings = viewModel::updateSettings,
                        onSelectPromptPreset = viewModel::selectPromptPreset,
                        onImportAgentsMd = viewModel::importAgentsMdFromUri,
                        onToggleAgentsMd = viewModel::setAgentsMdEnabled,
                        onUpdateAgentsMdContent = viewModel::updateAgentsMdContent,
                        onClearAgentsMd = viewModel::clearAgentsMd,
                        onIndexBundledReadme = { viewModel.indexBundledReadme(true) },
                        onImportReadmeUri = viewModel::indexReadmeFromUri,
                        onDeleteRagSource = viewModel::deleteRagDocument,
                        onToggleSfx = viewModel::setSfxEnabled,
                        onSelectSttEngine = viewModel::setSttEngine,
                        onSelectPcHostPreset = viewModel::setPcHostPreset,
                        onSelectJniThreads = viewModel::setJniThreads,
                        onSelectJniBatchSize = viewModel::setJniBatchSize,
                        onSelectJniContextSize = viewModel::setJniContextSize,
                        onToggleJniKvCacheQ8 = viewModel::setJniKvCacheQ8,
                        onToggleJniEnableMmap = viewModel::setJniEnableMmap,
                        onUnloadJniModel = viewModel::unloadJniModel,
                        onTestVoice = viewModel::testVoiceOutput,
                        onTestConnection = viewModel::testConnection,
                        onSetInjectMemoryContext = viewModel::setInjectMemoryContext,
                        onToggleSmartRouting = viewModel::setSmartRoutingEnabled,
                        onToggleSmartOffload27b = viewModel::setSmartOffload27bEnabled,
                        onParseClipboardNotification = viewModel::parsePastedNotificationToMemory,
                        onRunSelfTest = viewModel::runSelfTest,
                        onSetAmbientCoreEnabled = viewModel::setAmbientCoreEnabled,
                        onSetAfterthoughtEnabled = viewModel::setAfterthoughtEnabled,
                        onSetDeepSleepEnabled = viewModel::setDeepSleepEnabled,
                        onSetQuarantineEnabled = viewModel::setQuarantineEnabled,
                        onEnableAmbientCoreOptIn = viewModel::enableAmbientCoreOptIn,
                        onRunConsolidationNow = viewModel::runMemoryConsolidationNow,
                        onShowMessage = viewModel::showBanner
                    )

                    ShellTab.MEMORY -> MemoryScreen(
                        uiState = uiState,
                        onSyncMemory = viewModel::syncMemory,
                        onSelectConflictMode = viewModel::setMemoryConflictMode,
                        onResolveConflict = viewModel::resolveMemoryConflict,
                        onAddMemoryNote = viewModel::addMemoryNote,
                        onDeleteMemory = viewModel::deleteMemoryEntry,
                        onConfirmStaging = viewModel::confirmStagingEntry,
                        onDeleteStaging = viewModel::deleteStagingEntry,
                        onShowMessage = viewModel::showBanner
                    )
                }
            }
        }
    }
}
