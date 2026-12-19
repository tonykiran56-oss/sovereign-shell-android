package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.audio.SfxEvent
import com.example.model.ShellTab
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
import com.example.ui.theme.SovereignShellTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.SovereignViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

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

    val startVoiceInput = {
        if (speechRecognizer == null) {
            viewModel.showBanner("Распознавание речи недоступно на этом устройстве")
        } else if (uiState.isListening) {
            speechRecognizer.stopListening()
            viewModel.setListening(false)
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
            .background(ObsidianBg)
            .drawBehind {
                // Лёгкое атмосферное свечение фона #090E14 без шейдеров и BlurMaskFilter
                val topGlowCenter = Offset(size.width * 0.5f, size.height * 0.23f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CyanElectric.copy(alpha = 0.08f),
                            GoldAmber.copy(alpha = 0.025f),
                            Color.Transparent
                        ),
                        center = topGlowCenter,
                        radius = size.minDimension * 0.72f
                    ),
                    radius = size.minDimension * 0.72f,
                    center = topGlowCenter
                )
            }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
        ) {
            // Top Title
            Text(
                text = stringResource(R.string.shell_title),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
            )

            // Compact live telemetry strip (Battery / Thermal / RAM / CPU)
            TelemetryStatusStrip(telemetry = deviceTelemetry)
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
                                .height(2.dp)
                                .background(
                                    if (selected) CyanElectric else Color.Transparent
                                )
                        )
                    }
                }
            }
            HorizontalDivider(color = ObsidianCardBorder.copy(alpha = 0.6f))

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
                        onSaveImageToGallery = viewModel::saveImageToGallery,
                        onSelectImageGenBackend = viewModel::setImageGenBackend,
                        onSelectImageGenSize = viewModel::setImageGenSize,
                        onSelectImageGenSteps = viewModel::setImageGenSteps,
                        onUpdateNegativePrompt = viewModel::setImageGenNegativePrompt,
                        onMicClick = handleMicClick,
                        onToggleTts = viewModel::setTtsEnabled,
                        onPlaySfx = viewModel::playSfx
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
                        onAddCustomModel = viewModel::addCustomModel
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
                        onToggleSfx = viewModel::setSfxEnabled,
                        onSelectSttEngine = viewModel::setSttEngine,
                        onSelectPcHostPreset = viewModel::setPcHostPreset,
                        onSelectJniThreads = viewModel::setJniThreads,
                        onSelectJniBatchSize = viewModel::setJniBatchSize,
                        onSelectJniContextSize = viewModel::setJniContextSize,
                        onUnloadJniModel = viewModel::unloadJniModel,
                        onVoiceFolderSelected = viewModel::onVoiceFolderSelected,
                        onRefreshVoiceFolder = { viewModel.refreshVoiceFiles() },
                        onSelectVoiceModel = viewModel::selectAndLoadVoice,
                        onTestVoice = viewModel::testVoiceOutput,
                        onTestConnection = viewModel::testConnection,
                        onSelectImageGenBackend = viewModel::setImageGenBackend,
                        onSelectImageGenSize = viewModel::setImageGenSize,
                        onSelectImageGenSteps = viewModel::setImageGenSteps,
                        onSetInjectMemoryContext = viewModel::setInjectMemoryContext,
                        onShowMessage = viewModel::showBanner
                    )

                    ShellTab.MEMORY -> MemoryScreen(
                        uiState = uiState,
                        onSyncMemory = viewModel::syncMemory,
                        onSelectConflictMode = viewModel::setMemoryConflictMode,
                        onResolveConflict = viewModel::resolveMemoryConflict,
                        onAddMemoryNote = viewModel::addMemoryNote,
                        onDeleteMemory = viewModel::deleteMemoryEntry,
                        onShowMessage = viewModel::showBanner
                    )
                }
            }
        }
    }
}
