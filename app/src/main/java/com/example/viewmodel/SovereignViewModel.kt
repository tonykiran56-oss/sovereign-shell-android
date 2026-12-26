package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.actions.InterceptedVoiceCommand
import com.example.actions.ParsedToolCall
import com.example.actions.QuickActionsHelper
import com.example.actions.RouteDestination
import com.example.actions.SmartRouter
import com.example.actions.StructuredOutputParser
import com.example.actions.VoiceCommandInterceptor
import com.example.actions.VolumeAction
import com.example.ambient.AmbientActionType
import com.example.ambient.AmbientCoreLogic
import com.example.ambient.AmbientNotice
import com.example.ambient.AmbientNoticeKind
import com.example.ambient.BatterySnapshot
import com.example.ambient.MemoryConsolidationWorker
import com.example.ambient.ProactiveMonitor
import com.example.ambient.ProactivePolicyEngine
import com.example.audio.SfxEvent
import com.example.audio.SfxPlayer
import com.example.audio.StreamSentenceBuffer
import com.example.data.AmbientCorePreferences
import com.example.data.AmbientCorePrefsState
import com.example.data.AppSettingsRepository
import com.example.data.MemoryDatabaseHelper
import com.example.data.ReadmeRagIndexer
import com.example.diagnostics.SelfTestReport
import com.example.diagnostics.SelfTestRunner
import com.example.model.AppSettingsState
import com.example.model.AttachedFile
import com.example.model.AttachedImage
import com.example.model.ChatMessage
import com.example.model.ConflictResolutionMode
import com.example.model.ContextBudgetManager
import com.example.model.DeviceRamHelper
import com.example.model.DownloadProgressState
import com.example.model.GgufModelInfo
import com.example.model.LocalModelFile
import com.example.model.MemoryConflict
import com.example.model.MemoryEntry
import com.example.model.RagDocumentSummary
import com.example.model.ShellMode
import com.example.model.ShellTab
import com.example.model.SttEngine
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.nativebridge.JniCapabilities
import com.example.nativebridge.NativeLlamaBridge
import com.example.nativebridge.VoskCapabilities
import com.example.nativebridge.VoskSttEngine
import com.example.network.LlmNetworkClient
import com.example.storage.FileAttachmentHelper
import com.example.storage.ImageMediaHelper
import com.example.storage.ModelStorageManager
import com.example.storage.VoskModelManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToInt

enum class ConflictChoice {
    KEEP_PHONE,
    TAKE_PC,
    KEEP_BOTH
}

data class SovereignUiState(
    val selectedTab: ShellTab = ShellTab.CHAT,
    val selectedMode: ShellMode = ShellMode.CHAT,
    val isChatExpanded: Boolean = false,
    val settings: AppSettingsState = AppSettingsState(),
    val promptPresets: List<SystemPromptPreset> = AppSettingsRepository.DEFAULT_PROMPT_PRESETS,
    val messages: List<ChatMessage> = emptyList(),
    val attachedImage: AttachedImage? = null,
    val attachedFile: AttachedFile? = null,
    val isProcessingFile: Boolean = false,
    val isSending: Boolean = false,
    val sendingStatusText: String? = null,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val voiceAmplitude: Float = 0f,
    val models: List<GgufModelInfo> = AppSettingsRepository.DEFAULT_MODELS,
    val localGgufFiles: List<LocalModelFile> = emptyList(),
    val folderDisplayName: String = "Папка не выбрана",
    val hasFolderPermission: Boolean = false,
    val downloadStates: Map<String, DownloadProgressState> = emptyMap(),
    val verifiedHashes: Map<String, String> = emptyMap(),
    val memoryEntries: List<MemoryEntry> = emptyList(),
    val pendingMemoryConflicts: List<MemoryConflict> = emptyList(),
    val isSyncingMemory: Boolean = false,
    val memorySyncStatus: String? = null,
    val lastSyncTime: Long = 0L,
    val connectionTestStatus: String? = null,
    val isTestingConnection: Boolean = false,
    val userBannerMessage: String? = null,
    val localFileHashes: Map<String, String> = emptyMap(),
    val jniCapabilities: JniCapabilities = JniCapabilities(),
    val voskCapabilities: VoskCapabilities = VoskCapabilities(),
    val voskModelInstalled: Boolean = false,
    val voskModelInstallPath: String = "",
    val voskDownloadState: DownloadProgressState? = null,
    val voskVerifiedSha256: String? = null,
    val isLoadingJniModel: Boolean = false,
    val isFlashlightOn: Boolean = false,
    val readmeChunkCount: Int = 0,
    val ragDocuments: List<RagDocumentSummary> = emptyList(),
    val lastRouteLabel: String? = null,
    val totalRamGb: Int = 4,
    val availableRamGb: Double = 2.0,
    val contextUsedTokens: Int = 0,
    val contextMaxTokens: Int = 2048,
    val selfTestReport: SelfTestReport? = null,
    val isRunningSelfTest: Boolean = false,
    val ambientNotice: AmbientNotice? = null,
    val isQuietMode: Boolean = false,
    val isEcoModeActive: Boolean = false,
    val isHeavyModelsBlocked: Boolean = false,
    val isThermalBlocked: Boolean = false,
    val ambientLux: Float? = null,
    val ambientCorePrefs: AmbientCorePrefsState = AmbientCorePrefsState()
)

class SovereignViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = AppSettingsRepository(application)
    private val ambientPrefs = AmbientCorePreferences(application)
    private val memoryDb = MemoryDatabaseHelper(application)
    private val networkClient = LlmNetworkClient()
    private val storageManager = ModelStorageManager(application)
    private val sfxPlayer = SfxPlayer(application)
    private val policyEngine = ProactivePolicyEngine()
    private var ambientLux: Float? = null
    private var pcProbeJob: Job? = null
    private var afterthoughtJob: Job? = null
    @Volatile
    private var lastInteractionSnapshotTs: Long = 0L

    private val downloadJobs = mutableMapOf<String, Job>()
    private var voskDownloadJob: Job? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    private var ttsQueueChannel: Channel<String>? = null
    private var ttsWorkerJob: Job? = null
    private var activeGenerationJob: Job? = null
    private val activeGenerationId = AtomicLong(0L)

    private val _uiState = MutableStateFlow(SovereignUiState())
    val uiState: StateFlow<SovereignUiState> = _uiState.asStateFlow()

    private val proactiveMonitor = ProactiveMonitor(
        context = application,
        onBatteryUpdate = ::handleBatterySnapshot,
        onUserPresent = ::handleUserPresent,
        onNetworkChanged = ::handleNetworkChanged,
        onAmbientLightChanged = ::handleAmbientLightChanged
    )

    init {
        loadInitialState()
        initTts()
        proactiveMonitor.start()
        observeAmbientCorePrefs()
    }

    private fun observeAmbientCorePrefs() {
        viewModelScope.launch {
            var prevSleepTs = 0L
            ambientPrefs.stateFlow.collect { prefs ->
                lastInteractionSnapshotTs = prefs.lastInteractionTs
                _uiState.update { it.copy(ambientCorePrefs = prefs) }
                if (prefs.ambientCoreEnabled && prefs.deepSleepEnabled) {
                    MemoryConsolidationWorker.schedulePeriodic(getApplication())
                } else {
                    MemoryConsolidationWorker.cancelPeriodic(getApplication())
                }
                if (prefs.lastSleepTs > 0L && prefs.lastSleepTs != prevSleepTs) {
                    prevSleepTs = prefs.lastSleepTs
                    refreshMemoryEntriesFromDb()
                }
            }
        }
    }

    private fun loadInitialState() {
        val settings = settingsRepo.loadSettings()
        val customModels = settingsRepo.loadCustomModels()
        val customPrompts = settingsRepo.loadCustomPromptPresets()
        val verifiedHashes = settingsRepo.loadVerifiedHashes()
        val savedMessages = settingsRepo.loadChatHistory()
        // Migrate legacy SharedPreferences entries into SQLite memory.db once
        memoryDb.migrateIfEmpty(settingsRepo.loadMemoryEntries())
        val savedMemory = memoryDb.getUserEntries(includeStaging = true)
        val ragDocs = memoryDb.getRagDocumentSummaries()
        val readmeCount = memoryDb.countRagChunks()
        val lastSync = settingsRepo.loadLastSyncTime()

        val initialMessages = savedMessages.ifEmpty {
            listOf(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    content = "Sovereign Shell v11.5 готов: исправлена автоматическая рефлексия «Послесвечение» (актуальная проверка загрузки модели, бюджет 100 токенов, восстановление обрезанного JSON, диагностика Afterthought и защита KV-кэша).",
                    mode = ShellMode.CHAT,
                    target = settings.targetBackend
                )
            )
        }

        val hasModelsPerm = storageManager.hasValidTreePermission(settings.modelsFolderUri)
        val modelsFolderLabel = if (hasModelsPerm) {
            storageManager.getFolderDisplayName(settings.modelsFolderUri)
        } else {
            "Папка не выбрана"
        }

        val app = getApplication<Application>()
        val totalRam = DeviceRamHelper.getTotalRamGb(app)
        val availRam = DeviceRamHelper.getAvailableRamGb(app)
        val voskDir = VoskModelManager.getInstallDir(app)
        val voskInstalled = VoskModelManager.isModelInstalled(voskDir)
        val voskSavedHash = verifiedHashes[VoskModelManager.VOSK_MODEL_ID]

        val initialState = SovereignUiState(
            settings = settings,
            promptPresets = AppSettingsRepository.DEFAULT_PROMPT_PRESETS + customPrompts,
            messages = initialMessages,
            models = AppSettingsRepository.DEFAULT_MODELS + customModels,
            folderDisplayName = modelsFolderLabel,
            hasFolderPermission = hasModelsPerm,
            verifiedHashes = verifiedHashes,
            memoryEntries = savedMemory,
            lastSyncTime = lastSync,
            jniCapabilities = NativeLlamaBridge.getCapabilities(),
            voskCapabilities = VoskSttEngine.getCapabilities(),
            voskModelInstalled = voskInstalled,
            voskModelInstallPath = voskDir.absolutePath,
            voskVerifiedSha256 = if (voskInstalled) voskSavedHash else null,
            readmeChunkCount = readmeCount,
            ragDocuments = ragDocs,
            totalRamGb = totalRam,
            availableRamGb = availRam
        )
        _uiState.value = applyContextUsage(initialState)

        // Automatically re-index bundled assets/README.md once whenever its SHA-256 changes
        viewModelScope.launch {
            val bundledHash = withContext(Dispatchers.IO) {
                runCatching {
                    val md = app.assets.open("README.md").bufferedReader().use { it.readText() }
                    sha256Hex(md)
                }.getOrNull()
            }
            val savedHash = settingsRepo.getReadmeRagHash()
            if (readmeCount == 0 || (bundledHash != null && bundledHash != savedHash)) {
                indexBundledReadme(showToast = false)
            } else if (readmeCount > 0 && !settingsRepo.isReadmeRagIndexed()) {
                settingsRepo.markReadmeRagIndexed(true)
            }
        }
        if (hasModelsPerm && !settings.modelsFolderUri.isNullOrBlank()) {
            refreshLocalFiles(settings.modelsFolderUri)
        }
    }

    private fun applyContextUsage(state: SovereignUiState): SovereignUiState {
        val snap = ContextBudgetManager.estimateLiveUsage(
            nCtx = state.settings.jniContextSize,
            systemPrompt = state.settings.systemPrompt,
            agentsMdRules = state.settings.agentsMdContent,
            agentsMdEnabled = state.settings.agentsMdEnabled,
            historyMessages = state.messages,
            attachedFileText = state.attachedFile?.text.orEmpty(),
            injectMemoryContext = state.settings.injectMemoryContext
        )
        return state.copy(
            contextUsedTokens = snap.usedTokens,
            contextMaxTokens = snap.maxTokens
        )
    }

    private fun computeIsQuietMode(): Boolean {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return policyEngine.isQuietModeActive(hour, ambientLux)
    }

    private fun emitAmbientNotice(notice: AmbientNotice?, forceQuietRefresh: Boolean = true) {
        val quiet = computeIsQuietMode()
        val pState = policyEngine.state
        if (forceQuietRefresh || notice != null) {
            _uiState.update { current ->
                current.copy(
                    ambientNotice = notice ?: current.ambientNotice,
                    isQuietMode = quiet,
                    isEcoModeActive = pState.ecoModeActive,
                    isHeavyModelsBlocked = pState.heavyModelsBlocked,
                    isThermalBlocked = pState.thermalBlocked,
                    ambientLux = ambientLux
                )
            }
        }
        if (notice == null) return
        val current = _uiState.value
        val allowVoice = current.settings.ttsEnabled &&
            !notice.isSilent &&
            !quiet &&
            !current.isSending &&
            !current.isListening
        if (allowVoice) {
            speakText("${notice.title}. ${notice.message}")
        }
    }

    private fun handleBatterySnapshot(snap: BatterySnapshot) {
        val now = System.currentTimeMillis()
        val quiet = computeIsQuietMode()
        val batteryNotice = policyEngine.evaluateBattery(
            percent = snap.percent,
            isCharging = snap.isCharging,
            isQuiet = quiet,
            nowMs = now
        )
        val thermalNotice = policyEngine.evaluateThermal(
            thermalLevel = snap.thermalLevel,
            tempC = snap.tempC,
            isQuiet = quiet,
            nowMs = now
        )
        emitAmbientNotice(thermalNotice ?: batteryNotice)
    }

    private fun handleUserPresent(pausedMs: Long) {
        val now = System.currentTimeMillis()
        val quiet = computeIsQuietMode()
        val topTask = findLatestTodoReminder()
        val notice = policyEngine.evaluateUserPresent(
            pausedMs = pausedMs,
            topTaskText = topTask,
            isQuiet = quiet,
            nowMs = now
        )
        if (notice != null) emitAmbientNotice(notice)
    }

    private fun handleNetworkChanged(hasLanOrVpn: Boolean) {
        pcProbeJob?.cancel()
        pcProbeJob = viewModelScope.launch {
            delay(800L)
            val settings = _uiState.value.settings
            val host = settings.pcHost.trim()
            if (host.isEmpty() || isLoopbackPcHost(host)) return@launch
            val now = System.currentTimeMillis()
            val quiet = computeIsQuietMode()
            if (!hasLanOrVpn) {
                val notice = policyEngine.evaluatePcConnectivity(
                    isOnline = false,
                    agentVersion = null,
                    activeBackend = settings.targetBackend,
                    isQuiet = quiet,
                    nowMs = now
                )
                if (notice != null) emitAmbientNotice(notice)
                return@launch
            }
            val result = networkClient.probePcHealthInfo(host, settings.pcAuthToken)
            val health = result.getOrNull()
            val notice = policyEngine.evaluatePcConnectivity(
                isOnline = result.isSuccess && health != null,
                agentVersion = health?.agentVersion,
                activeBackend = settings.targetBackend,
                isQuiet = quiet,
                nowMs = System.currentTimeMillis()
            )
            if (notice != null) emitAmbientNotice(notice)
        }
    }

    private fun handleAmbientLightChanged(lux: Float) {
        val prevLux = ambientLux
        ambientLux = lux
        val quiet = computeIsQuietMode()
        val quietChanged = quiet != _uiState.value.isQuietMode
        val significantChange = prevLux == null || abs(lux - prevLux) >= 10f
        if (quietChanged || significantChange) {
            _uiState.update { it.copy(isQuietMode = quiet, ambientLux = lux) }
        }
    }

    private fun isLoopbackPcHost(host: String): Boolean {
        val lower = host.lowercase(Locale.ROOT)
        return lower.contains("://127.0.0.1") ||
            lower.contains("://localhost") ||
            lower.startsWith("127.0.0.1") ||
            lower.startsWith("localhost")
    }

    private fun findLatestTodoReminder(): String? {
        val entries = memoryDb.getUserEntries()
        val todoEntry = entries.firstOrNull { it.source == "todo_json" }
        if (todoEntry != null) {
            val parsed = StructuredOutputParser.parseTodoJson(todoEntry.content)
            val firstTask = parsed?.items?.firstOrNull()?.task
            if (!firstTask.isNullOrBlank()) return firstTask
            return todoEntry.title.ifBlank { todoEntry.content.take(80) }
        }
        val latestNote = entries.firstOrNull { it.source == "note" }
        return latestNote?.let { it.title.ifBlank { it.content.take(80) } }
    }

    private fun checkContextHygiene() {
        val state = _uiState.value
        val maxCtx = state.contextMaxTokens.coerceAtLeast(1)
        val pct = ((state.contextUsedTokens * 100f) / maxCtx).roundToInt().coerceIn(0, 100)
        val isPcBackend = state.settings.targetBackend == TargetBackend.PC_AGENT
        val notice = policyEngine.evaluateContextHygiene(
            usagePercent = pct,
            isPcBackend = isPcBackend,
            isQuiet = computeIsQuietMode(),
            nowMs = System.currentTimeMillis()
        )
        if (notice != null) emitAmbientNotice(notice)
    }

    fun dismissAmbientNotice() {
        _uiState.update { it.copy(ambientNotice = null) }
    }

    fun performAmbientAction(notice: AmbientNotice) {
        dismissAmbientNotice()
        when (notice.actionType) {
            AmbientActionType.SWITCH_TO_PC -> {
                updateSettings(_uiState.value.settings.copy(targetBackend = TargetBackend.PC_AGENT))
                showBanner("Переключено на PC AGENT")
            }
            AmbientActionType.SWITCH_TO_LOCAL_JNI -> {
                updateSettings(_uiState.value.settings.copy(targetBackend = TargetBackend.LOCAL_JNI))
                showBanner("Переключено на LOCAL JNI")
                if (!_uiState.value.jniCapabilities.modelLoaded) {
                    tryAutoLoadActiveLocalModel()
                }
            }
            AmbientActionType.SAVE_SUMMARY_AND_CLEAR -> {
                saveDialogSummaryAndClearChat()
            }
            AmbientActionType.NONE -> Unit
        }
    }

    fun saveDialogSummaryAndClearChat() {
        val relevant = _uiState.value.messages
            .filter { !it.isError && it.content.isNotBlank() && it.content != "Консоль очищена." }
            .takeLast(6)
        if (relevant.isNotEmpty()) {
            val summaryText = relevant.joinToString("\n") { msg ->
                val who = if (msg.role == "user") "Пользователь" else "Ассистент"
                "$who: ${msg.content.replace('\n', ' ').take(140)}"
            }.take(900)
            val entry = MemoryEntry(
                id = UUID.randomUUID().toString(),
                title = "Сводка диалога (${relevant.size} сообщ.)",
                content = summaryText,
                source = "note"
            )
            memoryDb.upsertEntry(entry)
            refreshMemoryEntriesFromDb()
            showBanner("Сводка сохранена в memory.db, окно очищено")
        } else {
            showBanner("Окно контекста очищено")
        }
        clearChat()
    }

    fun abortReflectionImmediately() {
        NativeLlamaBridge.setAbortFlag(true)
        afterthoughtJob?.cancel()
        afterthoughtJob = null
    }

    fun setAmbientCoreEnabled(enabled: Boolean) {
        viewModelScope.launch {
            ambientPrefs.setAmbientCoreEnabled(enabled)
            if (!enabled) abortReflectionImmediately()
        }
    }

    fun setAfterthoughtEnabled(enabled: Boolean) {
        viewModelScope.launch {
            ambientPrefs.setAfterthoughtEnabled(enabled)
            if (!enabled) abortReflectionImmediately()
        }
    }

    fun setDeepSleepEnabled(enabled: Boolean) {
        viewModelScope.launch {
            ambientPrefs.setDeepSleepEnabled(enabled)
        }
    }

    fun setQuarantineEnabled(enabled: Boolean) {
        viewModelScope.launch {
            ambientPrefs.setQuarantineEnabled(enabled)
        }
    }

    fun enableAmbientCoreOptIn() {
        viewModelScope.launch {
            ambientPrefs.setAmbientCoreEnabled(true)
            ambientPrefs.setAfterthoughtEnabled(true)
            ambientPrefs.setDeepSleepEnabled(true)
            ambientPrefs.setQuarantineEnabled(true)
            showBanner("Ambient Core включён (с карантином staging)")
        }
    }

    fun runMemoryConsolidationNow() {
        val tempC = MemoryConsolidationWorker.readBatteryTemperatureC(getApplication())
        if (!AmbientCoreLogic.isBatteryCoolEnoughForSleep(tempC)) {
            showBanner("Отложено: АКБ ${String.format(Locale.US, "%.1f", tempC)}°C ≥ 38.0°C")
            return
        }
        MemoryConsolidationWorker.enqueueManualNow(getApplication())
        showBanner("Консолидация памяти запущена (WorkManager)...")
    }

    private fun launchAfterthoughtReflection(
        generationId: String,
        userText: String,
        responseText: String,
        isAborted: Boolean,
        isError: Boolean,
        interceptedQuickAction: Boolean = false
    ) {
        val prefs = _uiState.value.ambientCorePrefs
        if (!prefs.ambientCoreEnabled || !prefs.afterthoughtEnabled) {
            Log.d(
                "Afterthought",
                "Skipped (gen=$generationId): ambientCoreEnabled=${prefs.ambientCoreEnabled}, afterthoughtEnabled=${prefs.afterthoughtEnabled}"
            )
            return
        }
        val isQuickOrSmallTalk = AmbientCoreLogic.isQuickActionOrSmallTalkText(
            userText = userText,
            interceptedQuickAction = interceptedQuickAction
        )
        if (!AmbientCoreLogic.shouldRunAfterthought(
                isAborted = isAborted,
                isQuickActionOrSmallTalk = isQuickOrSmallTalk,
                responseText = responseText,
                isError = isError
            )
        ) {
            Log.d(
                "Afterthought",
                "Skipped by hard gate (gen=$generationId): isAborted=$isAborted, isError=$isError, " +
                    "isQuickOrSmallTalk=$isQuickOrSmallTalk, responseLen=${responseText.trim().length}"
            )
            return
        }
        val configuredThreads = _uiState.value.settings.jniThreads
        afterthoughtJob?.cancel()
        afterthoughtJob = viewModelScope.launch(Dispatchers.Default) {
            val raw = NativeLlamaBridge.runReflection(
                prompt = AmbientCoreLogic.AFTERTHOUGHT_MICRO_PROMPT,
                maxTokens = AmbientCoreLogic.AFTERTHOUGHT_MAX_TOKENS,
                temperature = 0.2f,
                configuredThreads = configuredThreads,
                keepWarmKv = true
            )
            if (raw.isBlank()) {
                Log.d("Afterthought", "Empty response from NativeLlamaBridge.runReflection (gen=$generationId)")
                return@launch
            }
            Log.d("Afterthought", "Raw reflection (gen=$generationId, len=${raw.length}): $raw")
            val parsed = AmbientCoreLogic.parseAfterthoughtJson(raw)
            if (parsed == null) {
                val reason = when {
                    !raw.contains('{') -> "missing opening brace '{'"
                    !raw.contains("\"fact\"") && !raw.contains("\"intent\"") -> "missing 'fact' and 'intent' keys"
                    else -> "invalid or empty fact/intent fields"
                }
                Log.d("Afterthought", "parseAfterthoughtJson returned null (gen=$generationId): $reason")
                return@launch
            }
            val now = System.currentTimeMillis()
            val useQuarantine = _uiState.value.ambientCorePrefs.quarantineEnabled
            val body = buildString {
                if (parsed.fact.isNotBlank()) append(parsed.fact)
                if (parsed.intent.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("Намерение: ${parsed.intent}")
                }
            }
            val title = parsed.intent.ifBlank { parsed.fact }.take(46)
            val entry = MemoryEntry(
                id = "afterthought_${UUID.randomUUID()}",
                title = title.ifBlank { "Послесвечение" },
                content = body,
                source = MemoryEntry.SOURCE_AFTERTHOUGHT,
                timestamp = now,
                updatedAt = now,
                status = if (useQuarantine) MemoryEntry.STATUS_STAGING else MemoryEntry.STATUS_VERIFIED,
                confidence = if (useQuarantine) MemoryEntry.DEFAULT_STAGING_CONFIDENCE else MemoryEntry.DEFAULT_VERIFIED_CONFIDENCE,
                expiresAt = if (useQuarantine) now + MemoryEntry.STAGING_TTL_MS else 0L,
                generationId = generationId
            )
            memoryDb.upsertEntry(entry)
            memoryDb.setMemoryDirty(true)
            refreshMemoryEntriesFromDb()
            Log.d(
                "Afterthought",
                "Saved entry to memory.db: id=${entry.id}, title='${entry.title}', status=${entry.status}, gen=$generationId"
            )
        }
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun setSmartRoutingEnabled(enabled: Boolean) {
        updateSettings(_uiState.value.settings.copy(smartRoutingEnabled = enabled))
    }

    fun setSmartOffload27bEnabled(enabled: Boolean) {
        updateSettings(_uiState.value.settings.copy(smartOffload27bEnabled = enabled))
    }

    fun parsePastedNotificationToMemory(rawText: String) {
        val cleaned = StructuredOutputParser.stripNotificationPrefix(rawText.trim())
        if (cleaned.length < 4) {
            showBanner("В буфере нет текста SMS, чека или уведомления")
            return
        }
        val record = StructuredOutputParser.extractNotificationHeuristic(
            appLabel = "Вручную",
            title = "",
            body = cleaned
        )
        val entry = StructuredOutputParser.toMemoryEntry(record)
        memoryDb.upsertEntry(entry)
        refreshMemoryEntriesFromDb()
        _uiState.update {
            it.copy(
                lastRouteLabel = "LOCAL JSON → memory.db",
                userBannerMessage = "Сохранено в memory.db (sms_json): ${entry.title}"
            )
        }
    }

    private fun initTts() {
        tts = TextToSpeech(getApplication()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val ruResult = tts?.setLanguage(Locale.forLanguageTag("ru-RU"))
                if (ruResult == TextToSpeech.LANG_MISSING_DATA ||
                    ruResult == TextToSpeech.LANG_NOT_SUPPORTED
                ) {
                    tts?.setLanguage(Locale.US)
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _uiState.update { it.copy(isSpeaking = true, voiceAmplitude = 0.65f) }
                    }

                    override fun onDone(utteranceId: String?) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                        if (pendingUtterances.isEmpty()) {
                            _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        utteranceId?.let { pendingUtterances.remove(it)?.complete(Unit) }
                        if (pendingUtterances.isEmpty()) {
                            _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
                        }
                    }
                })
                ttsReady = true
            }
        }
    }

    fun selectTab(tab: ShellTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun selectMode(mode: ShellMode) {
        _uiState.update { it.copy(selectedMode = mode) }
    }

    fun toggleChatExpanded() {
        _uiState.update { it.copy(isChatExpanded = !it.isChatExpanded) }
    }

    fun toggleTargetBackendQuick() {
        val current = _uiState.value.settings
        val entries = TargetBackend.entries
        val next = entries[(entries.indexOf(current.targetBackend) + 1) % entries.size]
        updateSettings(current.copy(targetBackend = next))
        if (next == TargetBackend.LOCAL_JNI && !_uiState.value.jniCapabilities.modelLoaded) {
            tryAutoLoadActiveLocalModel()
        }
    }

    fun updateSettings(newSettings: AppSettingsState) {
        settingsRepo.saveSettings(newSettings)
        _uiState.update { applyContextUsage(it.copy(settings = newSettings)) }
        checkContextHygiene()
    }

    fun selectPromptPreset(preset: SystemPromptPreset) {
        val updated = _uiState.value.settings.copy(
            activePromptPresetId = preset.id,
            systemPrompt = preset.prompt
        )
        updateSettings(updated)
        showBanner("Промпт: ${preset.name}")
    }

    fun updateActiveSystemPrompt(promptText: String) {
        val updated = _uiState.value.settings.copy(
            activePromptPresetId = "custom_inline",
            systemPrompt = promptText
        )
        updateSettings(updated)
    }

    fun addCustomPromptPreset(name: String, prompt: String) {
        if (name.isBlank() || prompt.isBlank()) return
        val newPreset = SystemPromptPreset(
            id = "prompt_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            prompt = prompt.trim(),
            isCustom = true
        )
        val nextPresets = _uiState.value.promptPresets + newPreset
        settingsRepo.saveCustomPromptPresets(nextPresets)
        val updated = _uiState.value.settings.copy(
            activePromptPresetId = newPreset.id,
            systemPrompt = newPreset.prompt
        )
        settingsRepo.saveSettings(updated)
        _uiState.update {
            it.copy(
                promptPresets = nextPresets,
                settings = updated,
                userBannerMessage = "Промпт «${newPreset.name}» сохранён"
            )
        }
    }

    fun setTtsEnabled(enabled: Boolean) {
        val updated = _uiState.value.settings.copy(ttsEnabled = enabled)
        updateSettings(updated)
        if (!enabled) {
            tts?.stop()
            _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
        }
    }

    fun setSfxEnabled(enabled: Boolean) {
        updateSettings(_uiState.value.settings.copy(sfxEnabled = enabled))
    }

    fun playSfx(event: SfxEvent) {
        sfxPlayer.play(event, enabled = _uiState.value.settings.sfxEnabled)
    }

    fun indexBundledReadme(showToast: Boolean = true) {
        viewModelScope.launch {
            runCatching {
                val md = withContext(Dispatchers.IO) {
                    getApplication<Application>().assets.open("README.md")
                        .bufferedReader()
                        .use { it.readText() }
                }
                val hash = sha256Hex(md)
                val chunks = ReadmeRagIndexer.chunkMarkdown(
                    markdown = md,
                    source = ReadmeRagIndexer.README_SOURCE
                )
                withContext(Dispatchers.IO) {
                    memoryDb.replaceReadmeChunks(chunks)
                }
                chunks.size to hash
            }.fold(
                onSuccess = { (count, hash) ->
                    settingsRepo.markReadmeRagIndexed(true)
                    settingsRepo.saveReadmeRagHash(hash)
                    val docs = memoryDb.getRagDocumentSummaries()
                    val total = memoryDb.countRagChunks()
                    _uiState.update {
                        it.copy(
                            readmeChunkCount = total,
                            ragDocuments = docs,
                            userBannerMessage = if (showToast) {
                                "README проиндексирован: $count блоков (всего в RAG: $total)"
                            } else {
                                it.userBannerMessage
                            }
                        )
                    }
                },
                onFailure = { err ->
                    if (showToast) {
                        showBanner("Ошибка индексации README: ${err.message}")
                    }
                }
            )
        }
    }

    fun indexReadmeFromUri(uri: Uri?) {
        if (uri == null) return
        val app = getApplication<Application>()
        val snapshotSettings = _uiState.value.settings
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingFile = true) }
            val result = runCatching {
                val fileName = FileAttachmentHelper.queryDisplayName(app, uri)
                val ext = FileAttachmentHelper.extensionOf(fileName)
                val rawText: String
                val source: String
                val parsedViaPc: Boolean

                if (FileAttachmentHelper.requiresPcParser(fileName)) {
                    if (snapshotSettings.targetBackend != TargetBackend.PC_AGENT) {
                        throw IllegalStateException(
                            "Для $fileName переключите TARGET на PC AGENT (с PC Host и токеном)."
                        )
                    }
                    val bytes = FileAttachmentHelper.readBytesWithLimit(app, uri).getOrThrow()
                    val parsed = networkClient.sendFileToPc(
                        pcHost = snapshotSettings.pcHost,
                        authToken = snapshotSettings.pcAuthToken,
                        fileBytes = bytes,
                        fileName = fileName,
                        mimeType = FileAttachmentHelper.guessMimeType(fileName)
                    ).getOrThrow()
                    rawText = parsed.text
                    source = FileAttachmentHelper.sanitizeRagSourceFromFileName(parsed.fileName)
                    parsedViaPc = true
                } else {
                    rawText = FileAttachmentHelper.readTextFull(app, uri).getOrThrow()
                    source = FileAttachmentHelper.sanitizeRagSourceFromFileName(fileName)
                    parsedViaPc = false
                }

                val isCodeOnly = ext in setOf("py", "kt", "java", "js", "ts", "sh")
                val chunks = if (isCodeOnly) {
                    ReadmeRagIndexer.chunkCodeFile(
                        code = rawText,
                        fileName = fileName,
                        source = source
                    )
                } else {
                    ReadmeRagIndexer.chunkMarkdown(
                        markdown = rawText,
                        source = source
                    )
                }
                if (chunks.isEmpty()) throw IllegalStateException("Не найдено текстовых блоков в $fileName")
                memoryDb.replaceChunksForSource(source = source, chunks = chunks)
                Triple(fileName, source, chunks.size to parsedViaPc)
            }

            result.fold(
                onSuccess = { (fileName, source, meta) ->
                    val (addedCount, parsedViaPc) = meta
                    settingsRepo.markReadmeRagIndexed(true)
                    val docs = memoryDb.getRagDocumentSummaries()
                    val total = memoryDb.countRagChunks()
                    val viaLabel = if (parsedViaPc) " (через PC Agent)" else ""
                    _uiState.update {
                        it.copy(
                            isProcessingFile = false,
                            readmeChunkCount = total,
                            ragDocuments = docs,
                            userBannerMessage = "RAG: $fileName [$source]$viaLabel — $addedCount блоков"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isProcessingFile = false,
                            userBannerMessage = "Ошибка RAG: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun deleteRagDocument(source: String) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) { memoryDb.deleteBySource(source) }
            val docs = memoryDb.getRagDocumentSummaries()
            val total = memoryDb.countRagChunks()
            _uiState.update {
                it.copy(
                    readmeChunkCount = total,
                    ragDocuments = docs,
                    userBannerMessage = "Удалено из RAG: ${ReadmeRagIndexer.sourceDisplayName(source)} ($deleted бл.)"
                )
            }
        }
    }

    fun runSelfTest() {
        if (_uiState.value.isRunningSelfTest) return
        val snapshot = _uiState.value
        _uiState.update { it.copy(isRunningSelfTest = true) }
        viewModelScope.launch {
            val report = SelfTestRunner.run(
                context = getApplication(),
                settings = snapshot.settings,
                jniCaps = NativeLlamaBridge.getCapabilities(),
                voskCaps = VoskSttEngine.getCapabilities(),
                localModels = snapshot.localGgufFiles,
                readmeIndexedOnce = settingsRepo.isReadmeRagIndexed(),
                memoryDb = memoryDb
            )
            _uiState.update {
                it.copy(
                    selfTestReport = report,
                    isRunningSelfTest = false
                )
            }
        }
    }

    fun setInjectMemoryContext(enabled: Boolean) {
        updateSettings(_uiState.value.settings.copy(injectMemoryContext = enabled))
    }

    fun setAgentsMdEnabled(enabled: Boolean) {
        updateSettings(_uiState.value.settings.copy(agentsMdEnabled = enabled))
    }

    fun updateAgentsMdContent(content: String) {
        updateSettings(_uiState.value.settings.copy(agentsMdContent = content))
    }

    fun clearAgentsMd() {
        updateSettings(
            _uiState.value.settings.copy(
                agentsMdFileName = "",
                agentsMdContent = ""
            )
        )
        showBanner("AGENTS.md очищен")
    }

    fun importAgentsMdFromUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            runCatching {
                val app = getApplication<Application>()
                val queriedName = runCatching {
                    app.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) cursor.getString(idx) else null
                        } else null
                    }
                }.getOrNull()
                val rawFallback = storageManager.getFolderDisplayName(uri.toString())
                val displayName = Uri.decode(queriedName ?: rawFallback)
                    .substringAfterLast('/')
                    .substringAfterLast(':')
                    .trim()
                    .ifBlank { "AGENTS.md" }
                val text = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    it.readText()
                } ?: throw IllegalStateException("Не удалось прочитать файл")
                val trimmed = text.trim().take(12_000)
                if (trimmed.isEmpty()) throw IllegalStateException("Файл пуст")
                displayName to trimmed
            }.fold(
                onSuccess = { (fileName, content) ->
                    updateSettings(
                        _uiState.value.settings.copy(
                            agentsMdEnabled = true,
                            agentsMdFileName = fileName,
                            agentsMdContent = content
                        )
                    )
                    showBanner("Загружен $fileName (${content.lines().size} строк)")
                },
                onFailure = { err ->
                    showBanner("Ошибка загрузки AGENTS.md: ${err.message}")
                }
            )
        }
    }

    fun setSttEngine(engine: SttEngine) {
        updateSettings(_uiState.value.settings.copy(sttEngine = engine))
        if (engine == SttEngine.VOSK_OFFLINE) {
            when {
                !_uiState.value.voskModelInstalled ->
                    showBanner("Модель Vosk не загружена — используется Android SpeechRecognizer")
                !_uiState.value.voskCapabilities.voskLinked ->
                    showBanner("libvosk не слинкован в этой сборке — используется Android SpeechRecognizer")
            }
        }
    }

    fun downloadVoskModel() {
        if (voskDownloadJob?.isActive == true) return
        val app = getApplication<Application>()
        voskDownloadJob = viewModelScope.launch {
            val result = VoskModelManager.downloadAndInstall(app) { progress ->
                _uiState.update { it.copy(voskDownloadState = progress) }
            }
            result.fold(
                onSuccess = { sha256 ->
                    settingsRepo.saveVerifiedHash(VoskModelManager.VOSK_MODEL_ID, sha256)
                    val dir = VoskModelManager.getInstallDir(app)
                    val installed = VoskModelManager.isModelInstalled(dir)
                    val caps = VoskSttEngine.getCapabilities()
                    val loaded = if (installed && caps.voskLinked) {
                        withContext(Dispatchers.IO) {
                            VoskSttEngine.loadModel(dir.absolutePath, 16000f)
                        }
                    } else false
                    val updatedCaps = VoskSttEngine.getCapabilities()
                    val updatedSettings = _uiState.value.settings.copy(
                        voskModelName = VoskModelManager.VOSK_MODEL_NAME,
                        sttEngine = if (loaded) SttEngine.VOSK_OFFLINE else _uiState.value.settings.sttEngine
                    )
                    updateSettings(updatedSettings)
                    _uiState.update {
                        it.copy(
                            voskModelInstalled = installed,
                            voskModelInstallPath = dir.absolutePath,
                            voskVerifiedSha256 = sha256,
                            voskCapabilities = updatedCaps,
                            verifiedHashes = it.verifiedHashes + (VoskModelManager.VOSK_MODEL_ID to sha256),
                            userBannerMessage = if (loaded) {
                                "Vosk RU установлен и готов к офлайн-работе"
                            } else {
                                "Vosk RU установлен (SHA-256 подтверждён)"
                            }
                        )
                    }
                },
                onFailure = { err ->
                    val statusText = if (err is CancellationException) {
                        "Загрузка отменена"
                    } else {
                        "Ошибка: ${err.message}"
                    }
                    _uiState.update {
                        it.copy(
                            voskDownloadState = DownloadProgressState(
                                modelId = VoskModelManager.VOSK_MODEL_ID,
                                bytesRead = 0L,
                                totalBytes = 0L,
                                statusText = statusText,
                                isRunning = false,
                                isError = err !is CancellationException
                            ),
                            userBannerMessage = statusText
                        )
                    }
                }
            )
        }
    }

    fun cancelVoskDownload() {
        voskDownloadJob?.cancel()
        voskDownloadJob = null
        _uiState.update {
            it.copy(
                voskDownloadState = DownloadProgressState(
                    modelId = VoskModelManager.VOSK_MODEL_ID,
                    bytesRead = 0L,
                    totalBytes = 0L,
                    statusText = "Загрузка отменена",
                    isRunning = false
                )
            )
        }
    }

    fun deleteVoskModel() {
        cancelVoskDownload()
        val app = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                VoskSttEngine.unload()
                VoskModelManager.deleteInstalledModel(app)
            }
            val updatedSettings = _uiState.value.settings.copy(
                voskModelName = "Не выбрана",
                sttEngine = SttEngine.ANDROID_SPEECH
            )
            updateSettings(updatedSettings)
            _uiState.update {
                it.copy(
                    voskModelInstalled = false,
                    voskDownloadState = null,
                    voskVerifiedSha256 = null,
                    voskCapabilities = VoskSttEngine.getCapabilities(),
                    userBannerMessage = "Модель Vosk удалена; используется Android STT"
                )
            }
        }
    }

    /**
     * Checks whether unpacked Vosk model folders (`am`, `conf`) exist and loads offline Vosk if linked.
     * Returns false cleanly when missing or unavailable so callers fall back to Android SpeechRecognizer.
     */
    suspend fun ensureVoskReadyForVoiceInput(): Boolean = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val dir = VoskModelManager.getInstallDir(app)
        val installed = VoskModelManager.isModelInstalled(dir)
        val currentCaps = VoskSttEngine.getCapabilities()
        if (!installed) {
            _uiState.update { it.copy(voskModelInstalled = false, voskCapabilities = currentCaps) }
            return@withContext false
        }
        if (!currentCaps.voskLinked) {
            _uiState.update { it.copy(voskModelInstalled = true, voskCapabilities = currentCaps) }
            return@withContext false
        }
        val loaded = if (currentCaps.modelLoaded && currentCaps.loadedModelPath == dir.absolutePath) {
            true
        } else {
            VoskSttEngine.loadModel(dir.absolutePath, 16000f)
        }
        val refreshedCaps = VoskSttEngine.getCapabilities()
        _uiState.update {
            it.copy(
                voskModelInstalled = true,
                voskCapabilities = refreshedCaps
            )
        }
        loaded && refreshedCaps.voskLinked && refreshedCaps.modelLoaded
    }

    fun setPcHostPreset(port: Int) {
        val current = _uiState.value.settings.pcHost.trim()
        val hostOnly = current
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore(":")
            .ifBlank { "192.168.1.100" }
        updateSettings(_uiState.value.settings.copy(pcHost = "$hostOnly:$port"))
        showBanner("PC Host: $hostOnly:$port")
    }

    fun attachImageFromUri(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            val result = ImageMediaHelper.importUriForVision(getApplication(), uri)
            result.fold(
                onSuccess = { attached ->
                    _uiState.update {
                        it.copy(
                            attachedImage = attached,
                            selectedMode = ShellMode.VISION,
                            userBannerMessage = "Фото добавлено (${attached.width}x${attached.height}, ${attached.sizeKb} КБ)"
                        )
                    }
                },
                onFailure = { err ->
                    showBanner("Ошибка загрузки фото: ${err.message}")
                }
            )
        }
    }

    fun attachCapturedBitmap(bitmap: Bitmap?) {
        if (bitmap == null) return
        viewModelScope.launch {
            val result = ImageMediaHelper.saveCapturedBitmapForVision(getApplication(), bitmap)
            result.fold(
                onSuccess = { attached ->
                    _uiState.update {
                        it.copy(
                            attachedImage = attached,
                            selectedMode = ShellMode.VISION,
                            userBannerMessage = "Снимок прикреплён (${attached.width}x${attached.height})"
                        )
                    }
                },
                onFailure = { err ->
                    showBanner("Ошибка обработки снимка: ${err.message}")
                }
            )
        }
    }

    fun clearAttachedImage() {
        _uiState.update { it.copy(attachedImage = null) }
    }

    fun attachFileFromUri(uri: Uri?) {
        if (uri == null) return
        val app = getApplication<Application>()
        val stateSnap = _uiState.value
        val settingsSnapshot = stateSnap.settings
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingFile = true) }
            val result = runCatching {
                val fileName = FileAttachmentHelper.queryDisplayName(app, uri)
                val (rawText, parsedViaPc) = if (FileAttachmentHelper.requiresPcParser(fileName)) {
                    if (settingsSnapshot.targetBackend != TargetBackend.PC_AGENT) {
                        throw IllegalStateException(
                            "Файл $fileName (.pdf/.docx/.xlsx/.zip) разбирается через ПК: переключите TARGET на PC AGENT."
                        )
                    }
                    val bytes = FileAttachmentHelper.readBytesWithLimit(app, uri).getOrThrow()
                    val parsed = networkClient.sendFileToPc(
                        pcHost = settingsSnapshot.pcHost,
                        authToken = settingsSnapshot.pcAuthToken,
                        fileBytes = bytes,
                        fileName = fileName,
                        mimeType = FileAttachmentHelper.guessMimeType(fileName)
                    ).getOrThrow()
                    parsed.text to true
                } else {
                    FileAttachmentHelper.readTextFull(app, uri).getOrThrow() to false
                }

                val cappedRaw = rawText.replace("\r\n", "\n").trim()
                val safeInputRaw = cappedRaw.take(FileAttachmentHelper.MAX_ACTIVE_FILE_RAW_CHARS)
                val nCtx = settingsSnapshot.jniContextSize
                val agentsRules = if (settingsSnapshot.agentsMdEnabled) settingsSnapshot.agentsMdContent else ""
                val ragPreview = if (settingsSnapshot.injectMemoryContext) {
                    withContext(Dispatchers.IO) {
                        memoryDb.searchRagContext(fileName, maxUserFacts = 5, maxReadmeChunks = 3)
                    }
                } else {
                    emptyList()
                }
                val budget = ContextBudgetManager.allocate(
                    nCtx = nCtx,
                    systemPrompt = settingsSnapshot.systemPrompt,
                    agentsMdRules = agentsRules,
                    ragEntries = ragPreview,
                    historyEntries = stateSnap.messages,
                    attachedFileText = safeInputRaw
                )
                val effectiveText = if (settingsSnapshot.targetBackend == TargetBackend.PC_AGENT) {
                    safeInputRaw
                } else {
                    budget.activeFileText
                }
                val fileTokens = ContextBudgetManager.estimateTokens(effectiveText)
                val fileCtxPercent = ((fileTokens * 100f) / nCtx.coerceAtLeast(1)).toInt().coerceIn(0, 100)
                val wasTruncated = effectiveText.length < cappedRaw.length

                val trimmedForNCtx = settingsSnapshot.targetBackend != TargetBackend.PC_AGENT && budget.trimmedForNCtx
                AttachedFile(
                    fileName = FileAttachmentHelper.sanitizeFileName(fileName),
                    text = effectiveText,
                    originalLength = cappedRaw.length,
                    truncated = wasTruncated,
                    parsedViaPc = parsedViaPc,
                    estimatedTokens = fileTokens,
                    contextPercent = fileCtxPercent,
                    trimmedForNCtx = trimmedForNCtx
                )
            }

            result.fold(
                onSuccess = { attached ->
                    val statusSuffix = buildString {
                        append("~${attached.estimatedTokens} tok / ${attached.contextPercent}% ctx")
                        when {
                            attached.trimmedForNCtx -> append(" • Файл обрезан под n_ctx")
                            attached.truncated -> append(" (обрезано)")
                        }
                        if (attached.parsedViaPc) append(" • ПК")
                    }
                    _uiState.update {
                        applyContextUsage(
                            it.copy(
                                attachedFile = attached,
                                isProcessingFile = false,
                                userBannerMessage = "📎 ${attached.fileName} — $statusSuffix"
                            )
                        )
                    }
                    checkContextHygiene()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isProcessingFile = false,
                            userBannerMessage = "Ошибка файла: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun clearAttachedFile() {
        _uiState.update { applyContextUsage(it.copy(attachedFile = null)) }
        checkContextHygiene()
    }

    fun saveImageToGallery(localPath: String) {
        viewModelScope.launch {
            val res = ImageMediaHelper.saveImageToGallery(getApplication(), localPath)
            res.fold(
                onSuccess = { msg -> showBanner(msg) },
                onFailure = { err -> showBanner("Ошибка сохранения: ${err.message}") }
            )
        }
    }

    fun setListening(listening: Boolean, amplitude: Float = 0f) {
        if (listening) {
            abortReflectionImmediately()
        }
        _uiState.update {
            it.copy(
                isListening = listening,
                voiceAmplitude = if (listening) amplitude else 0f
            )
        }
    }

    fun updateVoiceRms(rmsdB: Float) {
        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        _uiState.update {
            if (it.isListening) it.copy(voiceAmplitude = normalized) else it
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(userBannerMessage = null) }
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(userBannerMessage = message) }
    }

    fun sendMessage(rawText: String, skipUserEcho: Boolean = false) {
        abortReflectionImmediately()
        val text = rawText.trim()
        if (_uiState.value.settings.targetBackend.autoReleaseMicAfterCommand && _uiState.value.isListening) {
            setListening(false)
        }

        // Zero-Trust instant voice/text command interceptor (~0.1s, bypasses LLM & RAG entirely)
        if (!skipUserEcho && _uiState.value.attachedImage == null && _uiState.value.attachedFile == null && text.isNotEmpty()) {
            when (val cmd = VoiceCommandInterceptor.parse(text)) {
                InterceptedVoiceCommand.Stop -> {
                    stopAll(playStopSfx = true)
                    showBanner("Остановлено")
                    return
                }
                InterceptedVoiceCommand.Retry -> {
                    retryLastRequest()
                    return
                }
                InterceptedVoiceCommand.TellTime -> {
                    playSfx(SfxEvent.TIME)
                    appendInstantAssistantReply(QuickActionsHelper.formatCurrentTimeReport(), speak = true)
                    return
                }
                is InterceptedVoiceCommand.SaveNote -> {
                    addQuickNote(cmd.text)
                    return
                }
                is InterceptedVoiceCommand.SetFlashlight -> {
                    val targetOn = cmd.enable ?: !_uiState.value.isFlashlightOn
                    QuickActionsHelper.toggleFlashlight(getApplication(), targetOn)
                        .onSuccess { enabled ->
                            playSfx(SfxEvent.NOTE)
                            setFlashlightEnabled(enabled)
                            appendInstantAssistantReply(
                                if (enabled) "Фонарик включён." else "Фонарик выключен.",
                                speak = true
                            )
                        }
                        .onFailure { err ->
                            appendInstantAssistantReply("Фонарик недоступен: ${err.message}", speak = false)
                        }
                    return
                }
                is InterceptedVoiceCommand.SetTimer -> {
                    val mins = cmd.minutes
                    if (mins != null) {
                        playSfx(SfxEvent.TIMER)
                        QuickActionsHelper.setTimer(getApplication(), mins)
                            .onSuccess { msg -> appendInstantAssistantReply(msg, speak = true) }
                            .onFailure { err -> showBanner(err.message ?: "Ошибка таймера") }
                    } else {
                        appendInstantAssistantReply("Укажите минуты, например: «таймер на 5 минут».", speak = true)
                    }
                    return
                }
                is InterceptedVoiceCommand.SetAlarm -> {
                    playSfx(SfxEvent.TIMER)
                    QuickActionsHelper.setAlarm(getApplication(), cmd.hour, cmd.minute)
                        .onSuccess { msg -> appendInstantAssistantReply(msg, speak = true) }
                        .onFailure { err -> showBanner(err.message ?: "Ошибка будильника") }
                    return
                }
                InterceptedVoiceCommand.OpenCalculator -> {
                    QuickActionsHelper.openCalculator(getApplication())
                        .onSuccess { appendInstantAssistantReply("Открываю калькулятор.", speak = false) }
                        .onFailure { showBanner("Калькулятор не найден") }
                    return
                }
                is InterceptedVoiceCommand.AdjustVolume -> {
                    val dir = when (cmd.action) {
                        VolumeAction.UP -> AudioManager.ADJUST_RAISE
                        VolumeAction.DOWN -> AudioManager.ADJUST_LOWER
                        VolumeAction.MUTE -> AudioManager.ADJUST_TOGGLE_MUTE
                    }
                    QuickActionsHelper.adjustVolume(getApplication(), dir)
                    val label = when (cmd.action) {
                        VolumeAction.UP -> "Громкость увеличена."
                        VolumeAction.DOWN -> "Громкость уменьшена."
                        VolumeAction.MUTE -> "Режим звука переключён."
                    }
                    appendInstantAssistantReply(label, speak = false)
                    return
                }
                is InterceptedVoiceCommand.SmallTalkReply -> {
                    val userMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "user",
                        content = text,
                        mode = _uiState.value.selectedMode,
                        target = _uiState.value.settings.targetBackend
                    )
                    val botMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        content = cmd.reply,
                        mode = ShellMode.CHAT,
                        target = _uiState.value.settings.targetBackend
                    )
                    _uiState.update { current ->
                        val next = current.messages + userMsg + botMsg
                        settingsRepo.saveChatHistory(next)
                        current.copy(messages = next)
                    }
                    if (_uiState.value.settings.ttsEnabled) {
                        speakText(cmd.reply)
                    }
                    return
                }
                null -> Unit
            }
        }

        // Structured Output shortcut: convert messy voice note / text into TODO JSON -> memory.db
        if (!skipUserEcho && _uiState.value.attachedImage == null && StructuredOutputParser.isTodoExtractionCommand(text)) {
            val todoList = StructuredOutputParser.extractTodoHeuristic(text)
            val entry = StructuredOutputParser.toMemoryEntry(todoList)
            memoryDb.upsertEntry(entry)
            refreshMemoryEntriesFromDb()
            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = "user",
                content = text,
                mode = _uiState.value.selectedMode,
                target = _uiState.value.settings.targetBackend
            )
            val botMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = "assistant",
                content = "Сохранено в memory.db (source = \"todo_json\"):\n${entry.content}",
                mode = ShellMode.CHAT,
                target = _uiState.value.settings.targetBackend
            )
            _uiState.update { current ->
                val next = current.messages + userMsg + botMsg
                settingsRepo.saveChatHistory(next)
                current.copy(messages = next, lastRouteLabel = "LOCAL JSON → memory.db")
            }
            showBanner("TODO JSON сохранён (${todoList.items.size} задач)")
            return
        }

        // Safe manual SMS/receipt/delivery extraction shortcut (no NotificationListenerService needed)
        if (!skipUserEcho && _uiState.value.attachedImage == null && StructuredOutputParser.isNotificationParseCommand(text)) {
            val cleaned = StructuredOutputParser.stripNotificationPrefix(text)
            val record = StructuredOutputParser.extractNotificationHeuristic(
                appLabel = "Вручную",
                title = "",
                body = cleaned
            )
            val entry = StructuredOutputParser.toMemoryEntry(record)
            memoryDb.upsertEntry(entry)
            refreshMemoryEntriesFromDb()
            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = "user",
                content = text,
                mode = _uiState.value.selectedMode,
                target = _uiState.value.settings.targetBackend
            )
            val botMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = "assistant",
                content = "Сохранено в memory.db (source = \"sms_json\"):\n${entry.content}",
                mode = ShellMode.CHAT,
                target = _uiState.value.settings.targetBackend
            )
            _uiState.update { current ->
                val next = current.messages + userMsg + botMsg
                settingsRepo.saveChatHistory(next)
                current.copy(messages = next, lastRouteLabel = "LOCAL JSON → memory.db")
            }
            showBanner("Сохранено в memory.db (${entry.title})")
            return
        }

        val stateSnapshot = _uiState.value
        if (stateSnapshot.isSending) return

        val attached = stateSnapshot.attachedImage
        val attachedFile = stateSnapshot.attachedFile
        if (text.isEmpty() && attached == null && attachedFile == null) return

        val routeDecision = SmartRouter.route(
            rawText = text,
            currentTarget = stateSnapshot.settings.targetBackend,
            smartRoutingEnabled = stateSnapshot.settings.smartRoutingEnabled,
            smartOffload27bEnabled = stateSnapshot.settings.smartOffload27bEnabled,
            hasAttachedImage = attached != null,
            hasAttachedFile = attachedFile != null
        )
        val effectiveTarget = when (routeDecision.destination) {
            RouteDestination.PC_AGENT, RouteDestination.PC_OFFLOAD_27B -> TargetBackend.PC_AGENT
            RouteDestination.LOCAL_LLM -> if (stateSnapshot.settings.targetBackend == TargetBackend.PC_AGENT) {
                TargetBackend.LOCAL_JNI
            } else {
                stateSnapshot.settings.targetBackend
            }
            RouteDestination.LOCAL_ACTION -> stateSnapshot.settings.targetBackend
        }
        val target = effectiveTarget
        val mode = stateSnapshot.selectedMode
        val effectiveUserText = when {
            text.isNotEmpty() -> text
            attached != null -> "Опиши и проанализируй это изображение."
            else -> "Проанализируй и объясни прикреплённый файл."
        }
        val displayUserText = if (attachedFile != null) {
            "📎 ${attachedFile.fileName}\n$effectiveUserText"
        } else {
            effectiveUserText
        }
        val promptUserText = if (attachedFile != null) {
            "${FileAttachmentHelper.formatActiveFilePromptBlock(attachedFile)}\n\nЗапрос пользователя:\n$effectiveUserText"
        } else {
            effectiveUserText
        }

        val updatedList = if (skipUserEcho) {
            stateSnapshot.messages
        } else {
            val userMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                role = "user",
                content = displayUserText,
                mode = mode,
                target = target,
                imagePath = attached?.localPath
            )
            stateSnapshot.messages + userMsg
        }
        settingsRepo.saveChatHistory(updatedList)
        val anchorNowMs = System.currentTimeMillis()
        val previousContactTs = lastInteractionSnapshotTs
        lastInteractionSnapshotTs = anchorNowMs
        viewModelScope.launch { ambientPrefs.recordInteraction(anchorNowMs) }
        val anchoredBaseSystemPrompt = AmbientCoreLogic.prependTemporalAnchor(
            systemPrompt = stateSnapshot.settings.systemPrompt,
            nowMs = anchorNowMs,
            lastInteractionTs = previousContactTs
        )
        _uiState.update {
            it.copy(
                messages = updatedList,
                attachedImage = null,
                attachedFile = null,
                isSending = true,
                lastRouteLabel = routeDecision.destination.badgeLabel,
                sendingStatusText = when {
                    routeDecision.destination == RouteDestination.PC_OFFLOAD_27B -> "Smart Offload → 27B на ПК..."
                    routeDecision.destination == RouteDestination.PC_AGENT && stateSnapshot.settings.targetBackend != TargetBackend.PC_AGENT ->
                        "Авто-роутинг → PC AGENT..."
                    attached != null -> "Анализ фото (${target.displayName})..."
                    attachedFile != null -> "Анализ ${attachedFile.fileName} (${target.displayName})..."
                    else -> "Запрос к ${target.displayName}..."
                }
            )
        }

        // Follow-up queries (e.g. «а завтра?») always include the last 2 messages in prompt & RAG lookup
        val isFollowUp = VoiceCommandInterceptor.isFollowUpQuery(effectiveUserText)
        val ragQuery = if (isFollowUp) {
            val prevUser = stateSnapshot.messages.lastOrNull { it.role == "user" && !it.isError }?.content.orEmpty()
            "$prevUser $effectiveUserText".trim()
        } else {
            effectiveUserText
        }
        val rawAgentsRules = if (stateSnapshot.settings.agentsMdEnabled) {
            stateSnapshot.settings.agentsMdContent
        } else {
            ""
        }
        val rawMemoryContext = if (stateSnapshot.settings.injectMemoryContext) {
            memoryDb.searchRagContext(ragQuery, maxUserFacts = 5, maxReadmeChunks = 3)
        } else {
            emptyList()
        }
        val rawHistoryContext = when {
            stateSnapshot.settings.injectMemoryContext -> stateSnapshot.messages
            isFollowUp -> stateSnapshot.messages.takeLast(2)
            else -> emptyList()
        }

        // Dynamic token budgeting (v10.8): protects System Prompt + AGENTS.md inside selected n_ctx
        val budget = ContextBudgetManager.allocate(
            nCtx = stateSnapshot.settings.jniContextSize,
            systemPrompt = stateSnapshot.settings.systemPrompt,
            agentsMdRules = rawAgentsRules,
            ragEntries = rawMemoryContext,
            historyEntries = rawHistoryContext,
            attachedFileText = attachedFile?.text.orEmpty()
        )
        val memoryContext = if (target == TargetBackend.PC_AGENT) rawMemoryContext else budget.selectedRagEntries
        val historyContext = if (target == TargetBackend.PC_AGENT) rawHistoryContext else budget.selectedHistory
        val agentsRules = if (target == TargetBackend.PC_AGENT) rawAgentsRules else budget.agentsMdRules
        val budgetedUserText = if (attachedFile != null && target != TargetBackend.PC_AGENT) {
            val trimmedFile = attachedFile.copy(
                text = budget.activeFileText,
                truncated = attachedFile.truncated || budget.activeFileTruncated
            )
            "${FileAttachmentHelper.formatActiveFilePromptBlock(trimmedFile)}\n\nЗапрос пользователя:\n$effectiveUserText"
        } else {
            promptUserText
        }
        if (target != TargetBackend.PC_AGENT) {
            _uiState.update {
                it.copy(
                    contextUsedTokens = budget.usedTokens,
                    contextMaxTokens = budget.nCtx
                )
            }
        }

        val previousJob = activeGenerationJob
        val myGenId = activeGenerationId.incrementAndGet()
        NativeLlamaBridge.stopGeneration()
        networkClient.cancelActiveStream()
        activeGenerationJob = viewModelScope.launch {
            previousJob?.cancelAndJoin()
            val imageBase64 = if (attached != null) {
                ImageMediaHelper.encodeFileToBase64(attached.localPath).getOrNull()
            } else {
                null
            }

            if (target == TargetBackend.LOCAL_JNI) {
                if (attached != null) {
                    val infoMsg = ChatMessage(
                        id = UUID.randomUUID().toString(),
                        role = "assistant",
                        content = "Локальный JNI-движок (libsovereign_llama.so) пока работает только с текстом (без mmproj). Для анализа фото переключите TARGET на TERMUX (llama-server --mmproj) или PC AGENT (/api/v1/vision).",
                        mode = ShellMode.VISION,
                        target = target,
                        isError = true
                    )
                    _uiState.update { current ->
                        val next = current.messages + infoMsg
                        settingsRepo.saveChatHistory(next)
                        current.copy(
                            messages = next,
                            isSending = if (activeGenerationId.get() == myGenId) false else current.isSending,
                            sendingStatusText = if (activeGenerationId.get() == myGenId) null else current.sendingStatusText
                        )
                    }
                    return@launch
                }

                // Auto-load saved active local model if JNI isn't loaded yet
                if (!NativeLlamaBridge.getCapabilitiesAsync().modelLoaded) {
                    _uiState.update { it.copy(sendingStatusText = "Автозагрузка модели в JNI...") }
                    val autoLoaded = autoLoadActiveLocalModelSuspend()
                    if (!autoLoaded) {
                        val caps = NativeLlamaBridge.getCapabilitiesAsync()
                        val errText = buildString {
                            append("[JNI Error] Модель GGUF не загружена. ")
                            if (!caps.llamaCppLinked) {
                                append("Сборка без llama.cpp — используйте GitHub Actions или переключитесь на TERMUX.")
                            } else {
                                append("Откройте вкладку Models, выберите SAF-папку и нажмите «В JNI» на нужном .gguf.")
                            }
                            if (!caps.loadError.isNullOrBlank()) {
                                append("\nПричина: ").append(caps.loadError)
                            }
                        }
                        _uiState.update { current ->
                            val next = current.messages + ChatMessage(
                                id = UUID.randomUUID().toString(),
                                role = "assistant",
                                content = errText,
                                mode = mode,
                                target = target,
                                isError = true
                            )
                            settingsRepo.saveChatHistory(next)
                            current.copy(
                                messages = next,
                                isSending = if (activeGenerationId.get() == myGenId) false else current.isSending,
                                sendingStatusText = if (activeGenerationId.get() == myGenId) null else current.sendingStatusText,
                                jniCapabilities = caps
                            )
                        }
                        return@launch
                    }
                }

                _uiState.update { it.copy(sendingStatusText = "Генерация в LOCAL JNI...") }
                val streamMsgId = UUID.randomUUID().toString()
                val placeholder = ChatMessage(
                    id = streamMsgId,
                    role = "assistant",
                    content = "",
                    mode = mode,
                    target = target
                )
                _uiState.update { it.copy(messages = it.messages + placeholder) }

                val effectiveSystem = LlmNetworkClient.buildEffectiveSystemPrompt(
                    basePrompt = anchoredBaseSystemPrompt,
                    mode = mode,
                    memoryFacts = memoryContext,
                    agentsMdRules = agentsRules
                )

                val altHistory = LlmNetworkClient.sanitizeAlternatingHistory(
                    history = historyContext,
                    maxTurns = 4
                )
                val prompt = formatLocalJniPrompt(
                    modelName = stateSnapshot.settings.activeModelName,
                    systemPrompt = effectiveSystem,
                    alternatingHistory = altHistory,
                    userMessage = budgetedUserText
                )

                val streamBuffer = StringBuilder()
                val sentenceBuffer = StreamSentenceBuffer()
                val ttsActive = _uiState.value.settings.ttsEnabled
                if (ttsActive) startStreamingTtsQueue()

                try {
                    val tokenCap = if (policyEngine.state.ecoModeActive || policyEngine.state.thermalBlocked) 192 else 384
                    NativeLlamaBridge.generateFlow(
                        prompt = prompt,
                        maxTokens = tokenCap,
                        temperature = if (mode == ShellMode.CODE) 0.25f else 0.7f
                    ).collect { piece ->
                        streamBuffer.append(piece)
                        val partialText = streamBuffer.toString()
                        _uiState.update { current ->
                            current.copy(
                                messages = current.messages.map { m ->
                                    if (m.id == streamMsgId) m.copy(content = partialText) else m
                                }
                            )
                        }
                        if (ttsActive && !piece.startsWith("[JNI")) {
                            sentenceBuffer.append(piece).forEach { sentence ->
                                enqueueTtsSentence(sentence)
                            }
                        }
                    }

                    val wasAborted = !currentCoroutineContext().isActive || activeGenerationId.get() != myGenId
                    val rawOutput = streamBuffer.toString()
                    val finalText = when {
                        rawOutput.isNotBlank() -> rawOutput
                        wasAborted -> "Генерация остановлена."
                        else -> "[JNI Error] Пустой ответ от модели."
                    }
                    val isErr = !wasAborted && finalText.startsWith("[JNI")

                    if (ttsActive && !isErr && !wasAborted) {
                        sentenceBuffer.flush()?.let { enqueueTtsSentence(it) }
                        finishStreamingTtsQueue()
                    } else if (ttsActive) {
                        cancelStreamingTtsQueue()
                    }

                    // Model-initiated JSON tool call / Smart Offload hook
                    val hasExternalUntrustedContext = AmbientCoreLogic.isMemoryToolCallBlockedByExternalContext(
                        hasAttachedFile = attachedFile != null,
                        hasAttachedImage = attached != null,
                        hasClipboardOrNotificationText = StructuredOutputParser.isNotificationParseCommand(effectiveUserText) ||
                            effectiveUserText.startsWith("[Буфер", ignoreCase = true)
                    )
                    val toolCall = if (!isErr && !wasAborted) SmartRouter.parseFunctionCallJson(finalText) else null
                    val toolSuffix = if (toolCall != null) {
                        handleModelToolCall(
                            toolCall = toolCall,
                            hasExternalUntrustedContext = hasExternalUntrustedContext,
                            generationId = streamMsgId
                        )
                    } else {
                        null
                    }
                    val displayFinal = if (!toolSuffix.isNullOrBlank()) "$finalText\n\n$toolSuffix" else finalText

                    _uiState.update { current ->
                        val nextMessages = current.messages.map { m ->
                            if (m.id == streamMsgId) m.copy(content = displayFinal, isError = isErr) else m
                        }
                        settingsRepo.saveChatHistory(nextMessages)
                        applyContextUsage(
                            current.copy(
                                messages = nextMessages,
                                isSending = if (activeGenerationId.get() == myGenId) false else current.isSending,
                                sendingStatusText = if (activeGenerationId.get() == myGenId) null else current.sendingStatusText
                            )
                        )
                    }
                    checkContextHygiene()
                    // Phase 1 ("Послесвечение") runs in parallel with TTS playback on warm KV-cache
                    launchAfterthoughtReflection(
                        generationId = streamMsgId,
                        userText = effectiveUserText,
                        responseText = displayFinal,
                        isAborted = wasAborted,
                        isError = isErr
                    )
                } catch (_: CancellationException) {
                    val stoppedText = streamBuffer.toString().ifBlank { "Генерация остановлена." }
                    _uiState.update { current ->
                        val nextMessages = current.messages.map { m ->
                            if (m.id == streamMsgId) m.copy(content = stoppedText, isError = false) else m
                        }
                        settingsRepo.saveChatHistory(nextMessages)
                        current.copy(
                            messages = nextMessages,
                            isSending = if (activeGenerationId.get() == myGenId) false else current.isSending,
                            sendingStatusText = if (activeGenerationId.get() == myGenId) null else current.sendingStatusText
                        )
                    }
                }
                return@launch
            }

            if (target == TargetBackend.TERMUX) {
                val streamMsgId = UUID.randomUUID().toString()
                val placeholder = ChatMessage(
                    id = streamMsgId,
                    role = "assistant",
                    content = "",
                    mode = mode,
                    target = target
                )
                _uiState.update {
                    it.copy(
                        messages = it.messages + placeholder,
                        sendingStatusText = "Потоковый ответ TERMUX..."
                    )
                }

                val streamBuffer = StringBuilder()
                val sentenceBuffer = StreamSentenceBuffer()
                val ttsActive = _uiState.value.settings.ttsEnabled
                if (ttsActive) startStreamingTtsQueue()

                try {
                    networkClient.sendTermuxChatStream(
                        endpointUrl = stateSnapshot.settings.termuxEndpoint,
                        userContent = budgetedUserText,
                        mode = mode,
                        systemPrompt = anchoredBaseSystemPrompt,
                        agentsMdRules = agentsRules,
                        memoryFacts = memoryContext,
                        recentHistory = historyContext,
                        imageBase64Jpeg = imageBase64
                    ).collect { piece ->
                        streamBuffer.append(piece)
                        val partialText = streamBuffer.toString()
                        _uiState.update { current ->
                            current.copy(
                                messages = current.messages.map { m ->
                                    if (m.id == streamMsgId) m.copy(content = partialText) else m
                                }
                            )
                        }
                        if (ttsActive) {
                            sentenceBuffer.append(piece).forEach { sentence ->
                                enqueueTtsSentence(sentence)
                            }
                        }
                    }

                    val finalText = streamBuffer.toString().ifBlank { "Пустой ответ от Termux." }
                    if (ttsActive) {
                        sentenceBuffer.flush()?.let { enqueueTtsSentence(it) }
                        finishStreamingTtsQueue()
                    }
                    _uiState.update { current ->
                        val nextMessages = current.messages.map { m ->
                            if (m.id == streamMsgId) m.copy(content = finalText, isError = false) else m
                        }
                        settingsRepo.saveChatHistory(nextMessages)
                        applyContextUsage(
                            current.copy(
                                messages = nextMessages,
                                isSending = false,
                                sendingStatusText = null
                            )
                        )
                    }
                    checkContextHygiene()
                } catch (_: CancellationException) {
                    val stoppedText = streamBuffer.toString().ifBlank { "Генерация остановлена." }
                    _uiState.update { current ->
                        val nextMessages = current.messages.map { m ->
                            if (m.id == streamMsgId) m.copy(content = stoppedText) else m
                        }
                        settingsRepo.saveChatHistory(nextMessages)
                        current.copy(
                            messages = nextMessages,
                            isSending = if (activeGenerationId.get() == myGenId) false else current.isSending,
                            sendingStatusText = if (activeGenerationId.get() == myGenId) null else current.sendingStatusText
                        )
                    }
                } catch (err: Throwable) {
                    cancelStreamingTtsQueue()
                    val msg = err.message ?: "Неизвестная ошибка сети"
                    _uiState.update { current ->
                        val nextMessages = current.messages.map { m ->
                            if (m.id == streamMsgId) {
                                m.copy(content = "Ошибка (TERMUX): $msg", isError = true)
                            } else m
                        }
                        settingsRepo.saveChatHistory(nextMessages)
                        current.copy(
                            messages = nextMessages,
                            isSending = false,
                            sendingStatusText = null
                        )
                    }
                }
                return@launch
            }

            // PC AGENT (two-way SSE stream or structured JSON reply/stdout, including Smart Offload -> 27B)
            val isOffload27b = routeDecision.destination == RouteDestination.PC_OFFLOAD_27B
            val pcExtraArgs = if (isOffload27b) {
                JSONObject().apply {
                    put("route", "offload_27b")
                    put("model_hint", "27b")
                    put("reason", routeDecision.reason)
                }
            } else {
                null
            }
            if (imageBase64 != null) {
                val result = networkClient.sendPcVision(
                    pcHost = stateSnapshot.settings.pcHost,
                    prompt = promptUserText,
                    imageBase64Jpeg = imageBase64,
                    authToken = stateSnapshot.settings.pcAuthToken
                )
                val replyMsg = result.fold(
                    onSuccess = { replyText ->
                        if (_uiState.value.settings.ttsEnabled) {
                            speakText(replyText)
                        }
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = "assistant",
                            content = replyText,
                            mode = mode,
                            target = target,
                            isError = false,
                            sourceBadge = "PC AGENT • VISION"
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "Неизвестная ошибка сети"
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = "assistant",
                            content = "Ошибка (${target.displayName}): $msg",
                            mode = mode,
                            target = target,
                            isError = true,
                            sourceBadge = "PC AGENT"
                        )
                    }
                )
                _uiState.update { current ->
                    val nextMessages = current.messages + replyMsg
                    settingsRepo.saveChatHistory(nextMessages)
                    applyContextUsage(
                        current.copy(
                            messages = nextMessages,
                            isSending = false,
                            sendingStatusText = null
                        )
                    )
                }
                checkContextHygiene()
            } else {
                val pcMsgId = UUID.randomUUID().toString()
                val initialBadge = if (isOffload27b) "PC AGENT • 27B" else "PC AGENT"
                val streamBuffer = StringBuilder()
                val sentenceBuffer = StreamSentenceBuffer()
                val ttsActive = _uiState.value.settings.ttsEnabled
                var latestBadge = initialBadge
                var hasPlaceholder = false
                if (ttsActive) startStreamingTtsQueue()

                try {
                    networkClient.sendPcCommandStream(
                        pcHost = stateSnapshot.settings.pcHost,
                        command = promptUserText,
                        authToken = stateSnapshot.settings.pcAuthToken,
                        extraArgs = pcExtraArgs
                    ).collect { chunk ->
                        latestBadge = chunk.badge
                        streamBuffer.append(chunk.text)
                        val partial = streamBuffer.toString()
                        _uiState.update { current ->
                            val nextMessages = if (!hasPlaceholder) {
                                hasPlaceholder = true
                                current.messages + ChatMessage(
                                    id = pcMsgId,
                                    role = "assistant",
                                    content = partial,
                                    mode = mode,
                                    target = target,
                                    sourceBadge = latestBadge
                                )
                            } else {
                                current.messages.map { m ->
                                    if (m.id == pcMsgId) {
                                        m.copy(content = partial, sourceBadge = latestBadge)
                                    } else m
                                }
                            }
                            current.copy(messages = nextMessages)
                        }
                        if (ttsActive && !chunk.isStdout) {
                            sentenceBuffer.append(chunk.text).forEach { sentence ->
                                enqueueTtsSentence(sentence)
                            }
                        }
                    }

                    val finalText = streamBuffer.toString().ifBlank { "(пустой ответ от PC Agent)" }
                    if (ttsActive) {
                        sentenceBuffer.flush()?.let { enqueueTtsSentence(it) }
                        finishStreamingTtsQueue()
                    }
                    _uiState.update { current ->
                        val nextMessages = if (hasPlaceholder) {
                            current.messages.map { m ->
                                if (m.id == pcMsgId) {
                                    m.copy(content = finalText, isError = false, sourceBadge = latestBadge)
                                } else m
                            }
                        } else {
                            current.messages + ChatMessage(
                                id = pcMsgId,
                                role = "assistant",
                                content = finalText,
                                mode = mode,
                                target = target,
                                isError = false,
                                sourceBadge = latestBadge
                            )
                        }
                        settingsRepo.saveChatHistory(nextMessages)
                        applyContextUsage(
                            current.copy(
                                messages = nextMessages,
                                isSending = false,
                                sendingStatusText = null
                            )
                        )
                    }
                    checkContextHygiene()
                } catch (_: CancellationException) {
                    cancelStreamingTtsQueue()
                    val stoppedText = streamBuffer.toString().ifBlank { "Запрос к PC Agent остановлен." }
                    _uiState.update { current ->
                        val nextMessages = if (hasPlaceholder) {
                            current.messages.map { m ->
                                if (m.id == pcMsgId) m.copy(content = stoppedText, sourceBadge = latestBadge) else m
                            }
                        } else {
                            current.messages + ChatMessage(
                                id = pcMsgId,
                                role = "assistant",
                                content = stoppedText,
                                mode = mode,
                                target = target,
                                sourceBadge = latestBadge
                            )
                        }
                        settingsRepo.saveChatHistory(nextMessages)
                        applyContextUsage(
                            current.copy(
                                messages = nextMessages,
                                isSending = if (activeGenerationId.get() == myGenId) false else current.isSending,
                                sendingStatusText = if (activeGenerationId.get() == myGenId) null else current.sendingStatusText
                            )
                        )
                    }
                } catch (err: Throwable) {
                    cancelStreamingTtsQueue()
                    val msg = err.message ?: "Неизвестная ошибка сети"
                    _uiState.update { current ->
                        val nextMessages = if (hasPlaceholder) {
                            current.messages.map { m ->
                                if (m.id == pcMsgId) {
                                    m.copy(
                                        content = "Ошибка (${target.displayName}): $msg",
                                        isError = true,
                                        sourceBadge = latestBadge
                                    )
                                } else m
                            }
                        } else {
                            current.messages + ChatMessage(
                                id = pcMsgId,
                                role = "assistant",
                                content = "Ошибка (${target.displayName}): $msg",
                                mode = mode,
                                target = target,
                                isError = true,
                                sourceBadge = latestBadge
                            )
                        }
                        settingsRepo.saveChatHistory(nextMessages)
                        applyContextUsage(
                            current.copy(
                                messages = nextMessages,
                                isSending = false,
                                sendingStatusText = null
                            )
                        )
                    }
                }
            }
        }
    }

    fun clearChat() {
        val fresh = listOf(
            ChatMessage(
                id = UUID.randomUUID().toString(),
                role = "assistant",
                content = "Консоль очищена.",
                mode = _uiState.value.selectedMode,
                target = _uiState.value.settings.targetBackend
            )
        )
        settingsRepo.saveChatHistory(fresh)
        _uiState.update {
            applyContextUsage(it.copy(messages = fresh, attachedImage = null, attachedFile = null))
        }
        checkContextHygiene()
    }

    fun onSafFolderSelected(uri: Uri?) {
        if (uri == null) return
        storageManager.persistTreePermission(uri)
        val uriString = uri.toString()
        settingsRepo.saveModelsFolderUri(uriString)
        val displayName = storageManager.getFolderDisplayName(uriString)
        val updatedSettings = _uiState.value.settings.copy(modelsFolderUri = uriString)
        _uiState.update {
            it.copy(
                settings = updatedSettings,
                folderDisplayName = displayName,
                hasFolderPermission = true,
                userBannerMessage = "Папка моделей сохранена: $displayName"
            )
        }
        refreshLocalFiles(uriString)
    }

    fun refreshLocalFiles(treeUriString: String? = _uiState.value.settings.modelsFolderUri) {
        if (treeUriString.isNullOrBlank()) return
        viewModelScope.launch {
            val files = storageManager.listGgufFiles(treeUriString)
            val app = getApplication<Application>()
            _uiState.update {
                it.copy(
                    localGgufFiles = files,
                    totalRamGb = DeviceRamHelper.getTotalRamGb(app),
                    availableRamGb = DeviceRamHelper.getAvailableRamGb(app)
                )
            }
            if (_uiState.value.settings.targetBackend == TargetBackend.LOCAL_JNI &&
                !NativeLlamaBridge.getCapabilities().modelLoaded
            ) {
                tryAutoLoadActiveLocalModel()
            }
        }
    }

    fun testVoiceOutput() {
        speakText("Системный синтезатор речи Sovereign Shell активен и готов к работе.")
    }

    fun downloadModel(model: GgufModelInfo) {
        val folderUri = _uiState.value.settings.modelsFolderUri
        if (folderUri.isNullOrBlank() || !_uiState.value.hasFolderPermission) {
            _uiState.update {
                it.copy(userBannerMessage = "Сначала выберите папку через кнопку «Выбрать папку»")
            }
            return
        }

        if (downloadJobs[model.id]?.isActive == true) return

        val job = viewModelScope.launch {
            val result = storageManager.downloadGgufWithSha256(
                treeUriString = folderUri,
                model = model,
                onProgress = { progress ->
                    _uiState.update { current ->
                        current.copy(
                            downloadStates = current.downloadStates + (model.id to progress)
                        )
                    }
                }
            )

            result.fold(
                onSuccess = { sha256 ->
                    settingsRepo.saveVerifiedHash(model.id, sha256)
                    _uiState.update { current ->
                        current.copy(
                            verifiedHashes = current.verifiedHashes + (model.id to sha256),
                            userBannerMessage = "${model.name} скачана и проверена (SHA256 OK)"
                        )
                    }
                    refreshLocalFiles(folderUri)
                },
                onFailure = { err ->
                    val errorState = DownloadProgressState(
                        modelId = model.id,
                        bytesRead = 0L,
                        totalBytes = 0L,
                        statusText = err.message ?: "Ошибка скачивания",
                        isRunning = false,
                        isComplete = false,
                        isError = true
                    )
                    _uiState.update { current ->
                        current.copy(
                            downloadStates = current.downloadStates + (model.id to errorState),
                            userBannerMessage = "Ошибка загрузки ${model.name}: ${err.message}"
                        )
                    }
                }
            )
        }
        downloadJobs[model.id] = job
    }

    fun cancelDownload(modelId: String) {
        downloadJobs[modelId]?.cancel()
        downloadJobs.remove(modelId)
        _uiState.update { current ->
            current.copy(
                downloadStates = current.downloadStates - modelId,
                userBannerMessage = "Загрузка отменена"
            )
        }
    }

    fun verifyLocalFileSha256(file: LocalModelFile) {
        viewModelScope.launch {
            val res = storageManager.computeExistingFileSha256(file.uriString)
            res.fold(
                onSuccess = { hash ->
                    _uiState.update { current ->
                        current.copy(
                            localFileHashes = current.localFileHashes + (file.uriString to hash),
                            userBannerMessage = "${file.name}: SHA256 ${hash.take(16)}..."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(userBannerMessage = "Ошибка проверки SHA256: ${err.message}")
                    }
                }
            )
        }
    }

    fun activateModel(modelId: String, modelName: String) {
        val prevModelId = _uiState.value.settings.activeModelId
        val matchingLocal = _uiState.value.localGgufFiles.firstOrNull {
            it.uriString == modelId || it.name.equals(modelName, ignoreCase = true)
        }
        val catalogMatch = _uiState.value.models.firstOrNull {
            it.id == modelId || it.fileName.equals(modelName, ignoreCase = true)
        }
        val autoCtx = if (prevModelId != modelId) {
            DeviceRamHelper.autoContextSizeForModel(
                totalRamGb = _uiState.value.totalRamGb,
                modelFileName = matchingLocal?.name ?: catalogMatch?.fileName ?: modelName,
                modelSizeBytes = matchingLocal?.sizeBytes ?: catalogMatch?.sizeBytes ?: 0L
            )
        } else {
            _uiState.value.settings.jniContextSize
        }
        val updated = _uiState.value.settings.copy(
            activeModelId = modelId,
            activeModelName = modelName,
            jniContextSize = autoCtx
        )
        updateSettings(updated)
        if (matchingLocal != null && !matchingLocal.name.contains("mmproj", ignoreCase = true)) {
            loadLocalFileIntoJni(matchingLocal)
        } else {
            _uiState.update {
                it.copy(userBannerMessage = "Активная модель: $modelName (n_ctx: $autoCtx)")
            }
        }
    }

    fun addCustomModel(name: String, fileName: String, url: String, expectedSha256: String) {
        val cleanUrl = url.trim()
        val derivedFileName = fileName.trim().ifBlank {
            cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "custom-model.gguf" }
        }.let { if (it.endsWith(".gguf", ignoreCase = true)) it else "$it.gguf" }

        val custom = GgufModelInfo(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { derivedFileName },
            fileName = derivedFileName,
            quant = "Custom",
            sizeLabel = "GGUF",
            url = cleanUrl,
            expectedSha256 = expectedSha256.trim().lowercase(),
            isCustom = true
        )

        val nextModels = _uiState.value.models + custom
        settingsRepo.saveCustomModels(nextModels)
        _uiState.update {
            it.copy(
                models = nextModels,
                userBannerMessage = "Модель добавлена: ${custom.name}"
            )
        }
    }

    fun testConnection() {
        val s = _uiState.value.settings
        _uiState.update { it.copy(isTestingConnection = true, connectionTestStatus = "Проверка...") }
        viewModelScope.launch {
            val res = networkClient.testConnection(
                target = s.targetBackend,
                termuxUrl = s.termuxEndpoint,
                pcHost = s.pcHost,
                authToken = s.pcAuthToken
            )
            val statusMsg = res.fold(
                onSuccess = { "OK: $it" },
                onFailure = { "Нет связи: ${it.message}" }
            )
            _uiState.update {
                it.copy(isTestingConnection = false, connectionTestStatus = statusMsg)
            }
        }
    }

    fun pinMessageToMemory(message: ChatMessage) {
        val now = System.currentTimeMillis()
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString(),
            title = "${message.role.uppercase()} • ${message.target.displayName}",
            content = message.content,
            source = message.mode.label,
            timestamp = now,
            updatedAt = now
        )
        memoryDb.upsertEntry(entry)
        val next = memoryDb.getUserEntries(includeStaging = true)
        _uiState.update {
            it.copy(
                memoryEntries = next,
                userBannerMessage = "Сохранено в memory.db"
            )
        }
    }

    fun addMemoryNote(title: String, content: String) {
        if (content.isBlank()) return
        val now = System.currentTimeMillis()
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { "Заметка" },
            content = content.trim(),
            source = "Manual",
            timestamp = now,
            updatedAt = now
        )
        memoryDb.upsertEntry(entry)
        val next = memoryDb.getUserEntries(includeStaging = true)
        _uiState.update {
            it.copy(
                memoryEntries = next,
                userBannerMessage = "Запись добавлена в memory.db"
            )
        }
    }

    fun deleteMemoryEntry(id: String) {
        memoryDb.deleteByRemoteId(id)
        val next = memoryDb.getUserEntries(includeStaging = true)
        _uiState.update { it.copy(memoryEntries = next) }
    }

    fun confirmStagingEntry(id: String) {
        val updated = memoryDb.confirmStagingEntry(id)
        if (updated > 0) {
            val next = memoryDb.getUserEntries(includeStaging = true)
            _uiState.update {
                it.copy(
                    memoryEntries = next,
                    userBannerMessage = "Запись подтверждена (verified)"
                )
            }
        }
    }

    fun deleteStagingEntry(id: String) {
        val deleted = memoryDb.deleteStagingEntry(id)
        if (deleted > 0) {
            val next = memoryDb.getUserEntries(includeStaging = true)
            _uiState.update {
                it.copy(
                    memoryEntries = next,
                    userBannerMessage = "Черновик staging удалён"
                )
            }
        }
    }

    fun setMemoryConflictMode(mode: ConflictResolutionMode) {
        updateSettings(_uiState.value.settings.copy(memoryConflictMode = mode))
    }

    fun syncMemory() {
        if (_uiState.value.isSyncingMemory) return
        val s = _uiState.value.settings
        val localEntries = memoryDb.getEntriesForPcSync()
        val localStaging = memoryDb.getAllEntries().filter {
            !ReadmeRagIndexer.isRagSource(it.source) &&
                it.status.equals(MemoryEntry.STATUS_STAGING, ignoreCase = true)
        }
        val localStagingIds = localStaging.map { it.id }.toSet()

        _uiState.update {
            it.copy(
                isSyncingMemory = true,
                memorySyncStatus = "Синхронизация с ${s.pcHost}..."
            )
        }

        viewModelScope.launch {
            val res = networkClient.syncMemoryWithPc(
                pcHost = s.pcHost,
                authToken = s.pcAuthToken,
                localEntries = localEntries
            )

            res.fold(
                onSuccess = { remoteEntries ->
                    val localById = localEntries.associateBy { it.id }
                    val remoteById = remoteEntries
                        .filterNot { it.id in localStagingIds }
                        .associateBy { it.id }
                    val merged = mutableListOf<MemoryEntry>()
                    val conflicts = mutableListOf<MemoryConflict>()

                    val allIds = (localById.keys + remoteById.keys).distinct()
                    for (id in allIds) {
                        val local = localById[id]
                        val remote = remoteById[id]
                        when {
                            local != null && remote == null -> merged.add(local)
                            local == null && remote != null -> merged.add(remote)
                            local != null && remote != null -> {
                                val sameContent = normalizeFact(local.content) == normalizeFact(remote.content) &&
                                    local.title.trim() == remote.title.trim()
                                if (sameContent) {
                                    merged.add(if (local.updatedAt >= remote.updatedAt) local else remote)
                                } else if (s.memoryConflictMode == ConflictResolutionMode.LAST_WRITE_WINS) {
                                    merged.add(if (local.updatedAt >= remote.updatedAt) local else remote)
                                } else {
                                    merged.add(local)
                                    conflicts.add(
                                        MemoryConflict(
                                            id = id,
                                            localEntry = local,
                                            remoteEntry = remote
                                        )
                                    )
                                }
                            }
                        }
                    }

                    val sortedMerged = merged
                        .filter { it.status.equals(MemoryEntry.STATUS_VERIFIED, ignoreCase = true) }
                        .sortedByDescending { it.updatedAt }
                    val preservedLocal = (sortedMerged + localStaging).sortedByDescending { it.updatedAt }
                    memoryDb.replaceUserEntries(preservedLocal)

                    if (conflicts.isEmpty()) {
                        val pcPayload = memoryDb.getEntriesForPcSync()
                        val commitRes = networkClient.commitMemoryToPc(
                            pcHost = s.pcHost,
                            authToken = s.pcAuthToken,
                            mergedEntries = pcPayload
                        )
                        val syncTime = System.currentTimeMillis()
                        settingsRepo.saveLastSyncTime(syncTime)
                        val statusText = if (commitRes.isSuccess) {
                            "ПК вернул: ${remoteEntries.size} • verified: ${pcPayload.size} • staging локально: ${localStaging.size}"
                        } else {
                            "Слито локально (${pcPayload.size} verified), commit: ${commitRes.exceptionOrNull()?.message}"
                        }
                        _uiState.update {
                            it.copy(
                                isSyncingMemory = false,
                                memoryEntries = preservedLocal,
                                pendingMemoryConflicts = emptyList(),
                                lastSyncTime = syncTime,
                                memorySyncStatus = statusText,
                                userBannerMessage = statusText
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isSyncingMemory = false,
                                memoryEntries = preservedLocal,
                                pendingMemoryConflicts = conflicts,
                                memorySyncStatus = "Обнаружено конфликтов: ${conflicts.size} — требуется выбор"
                            )
                        }
                    }
                },
                onFailure = { err ->
                    val msg = "Ошибка syncMemory: ${err.message}"
                    _uiState.update {
                        it.copy(
                            isSyncingMemory = false,
                            memorySyncStatus = msg,
                            userBannerMessage = msg
                        )
                    }
                }
            )
        }
    }

    fun resolveMemoryConflict(conflictId: String, choice: ConflictChoice) {
        val currentConflicts = _uiState.value.pendingMemoryConflicts
        val conflict = currentConflicts.firstOrNull { it.id == conflictId } ?: return

        val localStaging = memoryDb.getAllEntries().filter {
            !ReadmeRagIndexer.isRagSource(it.source) &&
                it.status.equals(MemoryEntry.STATUS_STAGING, ignoreCase = true)
        }
        val currentEntries = _uiState.value.memoryEntries
            .filterNot { it.isStaging }
            .toMutableList()
        currentEntries.removeAll { it.id == conflictId }

        val now = System.currentTimeMillis()
        when (choice) {
            ConflictChoice.KEEP_PHONE -> {
                currentEntries.add(conflict.localEntry.copy(updatedAt = now))
            }
            ConflictChoice.TAKE_PC -> {
                currentEntries.add(conflict.remoteEntry.copy(updatedAt = now))
            }
            ConflictChoice.KEEP_BOTH -> {
                currentEntries.add(conflict.localEntry)
                currentEntries.add(
                    conflict.remoteEntry.copy(
                        id = "${conflict.remoteEntry.id}_pc_${UUID.randomUUID().toString().take(4)}",
                        title = "${conflict.remoteEntry.title} (ПК)"
                    )
                )
            }
        }

        val sortedVerified = currentEntries.sortedByDescending { it.updatedAt }
        val preservedAll = (sortedVerified + localStaging).sortedByDescending { it.updatedAt }
        memoryDb.replaceUserEntries(preservedAll)
        val remaining = currentConflicts.filterNot { it.id == conflictId }

        _uiState.update {
            it.copy(
                memoryEntries = preservedAll,
                pendingMemoryConflicts = remaining
            )
        }

        if (remaining.isEmpty()) {
            val s = _uiState.value.settings
            viewModelScope.launch {
                val pcPayload = memoryDb.getEntriesForPcSync()
                networkClient.commitMemoryToPc(s.pcHost, s.pcAuthToken, pcPayload)
                val syncTime = System.currentTimeMillis()
                settingsRepo.saveLastSyncTime(syncTime)
                _uiState.update {
                    it.copy(
                        lastSyncTime = syncTime,
                        memorySyncStatus = "Конфликты решены, синхронизировано (${pcPayload.size} verified)",
                        userBannerMessage = "Memory синхронизирована с ПК"
                    )
                }
            }
        }
    }

    private fun normalizeFact(text: String): String =
        text.trim().split(Regex("\\s+")).joinToString(" ").lowercase()

    private fun formatLocalJniPrompt(
        modelName: String,
        systemPrompt: String,
        alternatingHistory: List<Pair<String, String>>,
        userMessage: String
    ): String {
        val lower = modelName.lowercase()
        return when {
            lower.contains("gemma") -> buildString {
                // Gemma 2/3 template: no separate system role, strict user/model alternation
                if (alternatingHistory.isEmpty()) {
                    append("<start_of_turn>user\n")
                    if (systemPrompt.isNotBlank()) {
                        append(systemPrompt).append("\n\n")
                    }
                    append(userMessage).append("<end_of_turn>\n")
                } else {
                    alternatingHistory.forEachIndexed { idx, (role, content) ->
                        val gRole = if (role == "assistant") "model" else "user"
                        append("<start_of_turn>").append(gRole).append("\n")
                        if (idx == 0 && gRole == "user" && systemPrompt.isNotBlank()) {
                            append(systemPrompt).append("\n\n")
                        }
                        append(content.take(500)).append("<end_of_turn>\n")
                    }
                    append("<start_of_turn>user\n").append(userMessage).append("<end_of_turn>\n")
                }
                append("<start_of_turn>model\n")
            }

            lower.contains("llama-3") || lower.contains("llama 3") || lower.contains("llama3") -> buildString {
                append("<|begin_of_text|>")
                if (systemPrompt.isNotBlank()) {
                    append("<|start_header_id|>system<|end_header_id|>\n\n")
                    append(systemPrompt).append("<|eot_id|>")
                }
                alternatingHistory.forEach { (role, content) ->
                    append("<|start_header_id|>").append(role).append("<|end_header_id|>\n\n")
                    append(content.take(500)).append("<|eot_id|>")
                }
                append("<|start_header_id|>user<|end_header_id|>\n\n")
                append(userMessage).append("<|eot_id|><|start_header_id|>assistant<|end_header_id|>\n\n")
            }

            else -> buildString {
                // Default ChatML (Qwen 2.5 / SmolLM / Hermes)
                if (systemPrompt.isNotBlank()) {
                    append("<|im_start|>system\n").append(systemPrompt).append("<|im_end|>\n")
                }
                alternatingHistory.forEach { (role, content) ->
                    append("<|im_start|>").append(role).append("\n")
                    append(content.take(500)).append("<|im_end|>\n")
                }
                append("<|im_start|>user\n").append(userMessage).append("<|im_end|>\n")
                append("<|im_start|>assistant\n")
            }
        }
    }

    private fun tryAutoLoadActiveLocalModel() {
        val candidate = findActiveLocalCandidate() ?: return
        if (!_uiState.value.isLoadingJniModel) {
            loadLocalFileIntoJni(candidate)
        }
    }

    private suspend fun autoLoadActiveLocalModelSuspend(): Boolean {
        val candidate = findActiveLocalCandidate() ?: return false
        val blockReason = getHeavyModelBlockReason(candidate)
        if (blockReason != null) {
            showBanner(blockReason)
            return false
        }
        val staged = NativeLlamaBridge.stageSafModelToInternalDir(
            context = getApplication(),
            safUri = Uri.parse(candidate.uriString),
            fileName = candidate.name
        ).getOrNull() ?: return false

        val settings = _uiState.value.settings
        val loaded = NativeLlamaBridge.loadModel(
            modelPath = staged.absolutePath,
            nCtx = settings.jniContextSize,
            nBatch = settings.jniBatchSize,
            nThreads = settings.jniThreads.coerceIn(1, 8),
            enableKvCacheQ8 = settings.jniKvCacheQ8,
            enableMmap = settings.jniEnableMmap
        )
        val caps = NativeLlamaBridge.getCapabilities()
        _uiState.update { it.copy(jniCapabilities = caps) }
        return loaded
    }

    private fun findActiveLocalCandidate(): LocalModelFile? {
        val state = _uiState.value
        val activeId = state.settings.activeModelId
        val activeName = state.settings.activeModelName
        val llmFiles = state.localGgufFiles.filterNot { it.name.contains("mmproj", ignoreCase = true) }
        return llmFiles.firstOrNull { it.uriString == activeId }
            ?: llmFiles.firstOrNull { it.name.equals(activeName, ignoreCase = true) }
            ?: llmFiles.firstOrNull()
    }

    fun setJniThreads(threads: Int) {
        val clamped = threads.coerceIn(1, 8)
        updateSettings(_uiState.value.settings.copy(jniThreads = clamped))
    }

    fun setJniBatchSize(batchSize: Int) {
        val safeBatch = if (batchSize in setOf(128, 256, 512)) batchSize else 512
        updateSettings(_uiState.value.settings.copy(jniBatchSize = safeBatch))
    }

    fun setJniContextSize(contextSize: Int) {
        val safeCtx = if (contextSize in setOf(1024, 2048, 3072, 4096)) contextSize else 2048
        updateSettings(_uiState.value.settings.copy(jniContextSize = safeCtx))
    }

    fun setJniKvCacheQ8(enabled: Boolean) {
        updateSettings(_uiState.value.settings.copy(jniKvCacheQ8 = enabled))
    }

    fun setJniEnableMmap(enabled: Boolean) {
        updateSettings(_uiState.value.settings.copy(jniEnableMmap = enabled))
    }

    private fun getHeavyModelBlockReason(file: LocalModelFile): String? {
        if (!ProactivePolicyEngine.isHeavyGgufModel(file.name, file.sizeBytes)) return null
        val pState = policyEngine.state
        return when {
            pState.thermalBlocked ->
                "Thermal Gate: запуск тяжёлой модели ${file.name} приостановлен из-за перегрева."
            pState.heavyModelsBlocked ->
                "Заряд ≤ 15%: запуск тяжёлой модели ${file.name} заблокирован до подключения питания."
            else -> null
        }
    }

    fun loadLocalFileIntoJni(file: LocalModelFile) {
        if (_uiState.value.isLoadingJniModel) return
        val blockReason = getHeavyModelBlockReason(file)
        if (blockReason != null) {
            val isThermal = policyEngine.state.thermalBlocked
            showBanner(blockReason)
            emitAmbientNotice(
                AmbientNotice(
                    kind = if (isThermal) AmbientNoticeKind.THERMAL_CRITICAL else AmbientNoticeKind.BATTERY_BLOCK_15,
                    title = if (isThermal) "Заблокировано: перегрев" else "Заблокировано: АКБ ≤ 15%",
                    message = blockReason,
                    isSilent = true
                )
            )
            return
        }
        val switchingModel = _uiState.value.settings.activeModelId != file.uriString
        val effectiveCtx = if (switchingModel) {
            DeviceRamHelper.autoContextSizeForModel(
                totalRamGb = _uiState.value.totalRamGb,
                modelFileName = file.name,
                modelSizeBytes = file.sizeBytes
            )
        } else {
            _uiState.value.settings.jniContextSize
        }
        if (switchingModel && effectiveCtx != _uiState.value.settings.jniContextSize) {
            updateSettings(_uiState.value.settings.copy(jniContextSize = effectiveCtx))
        }
        _uiState.update {
            it.copy(
                isLoadingJniModel = true,
                userBannerMessage = "Подготовка ${file.name} для JNI (n_ctx=$effectiveCtx)..."
            )
        }
        viewModelScope.launch {
            val staged = NativeLlamaBridge.stageSafModelToInternalDir(
                context = getApplication(),
                safUri = Uri.parse(file.uriString),
                fileName = file.name
            )
            staged.fold(
                onSuccess = { localPath ->
                    val settings = _uiState.value.settings
                    val loaded = NativeLlamaBridge.loadModel(
                        modelPath = localPath.absolutePath,
                        nCtx = effectiveCtx,
                        nBatch = settings.jniBatchSize,
                        nThreads = settings.jniThreads.coerceIn(1, 8),
                        enableKvCacheQ8 = settings.jniKvCacheQ8,
                        enableMmap = settings.jniEnableMmap
                    )
                    val caps = NativeLlamaBridge.getCapabilities()
                    if (loaded) {
                        val updated = _uiState.value.settings.copy(
                            activeModelId = file.uriString,
                            activeModelName = file.name,
                            jniContextSize = effectiveCtx
                        )
                        updateSettings(updated)
                    }
                    _uiState.update {
                        it.copy(
                            isLoadingJniModel = false,
                            jniCapabilities = caps,
                            userBannerMessage = if (loaded) {
                                "Модель загружена в JNI: ${file.name}"
                            } else if (!caps.llamaCppLinked) {
                                "JNI мост активен, но llama.cpp ещё не слинкован (соберите через GitHub Actions)"
                            } else {
                                "Не удалось загрузить ${file.name}: ${caps.loadError ?: "ошибка llama.cpp"}"
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingJniModel = false,
                            userBannerMessage = "Ошибка подготовки модели: ${err.message}"
                        )
                    }
                }
            )
        }
    }

    fun unloadJniModel() {
        viewModelScope.launch {
            val caps = NativeLlamaBridge.unloadModelAsync()
            _uiState.update {
                it.copy(
                    jniCapabilities = caps,
                    userBannerMessage = "Модель выгружена из JNI памяти"
                )
            }
        }
    }

    fun stopJniGeneration() {
        stopAll()
    }

    /**
     * Stops active LLM generation (JNI + Termux SSE + PC stream), cancels background TTS worker,
     * drains queued sentences in Channel, and stops AudioTrack / Android TTS immediately.
     * Keeps activeGenerationJob reference intact so a rapid follow-up sendMessage() can cancelAndJoin().
     */
    fun stopAll(playStopSfx: Boolean = true) {
        abortReflectionImmediately()
        val wasActive = _uiState.value.isSending || _uiState.value.isSpeaking
        activeGenerationId.incrementAndGet()
        NativeLlamaBridge.stopGeneration()
        networkClient.cancelActiveStream()
        activeGenerationJob?.cancel()
        cancelStreamingTtsQueue()
        if (playStopSfx && wasActive) {
            playSfx(SfxEvent.STOP)
        }
        _uiState.update {
            it.copy(
                isSending = false,
                sendingStatusText = null,
                isSpeaking = false,
                isListening = if (it.settings.targetBackend.autoReleaseMicAfterCommand) false else it.isListening,
                voiceAmplitude = 0f
            )
        }
    }

    /**
     * Removes the last assistant message after the last user query, rolls back any staging
     * afterthought entries tied to that generation UUID, and re-sends that query.
     * NEVER unloads the JNI model so KV-cache remains warm.
     */
    fun retryLastRequest() {
        val currentMessages = _uiState.value.messages
        val lastUserIndex = currentMessages.indexOfLast { it.role == "user" }
        if (lastUserIndex < 0) {
            showBanner("Нет запроса для повтора")
            return
        }
        val lastUserText = currentMessages[lastUserIndex].content
        val discardedIds = currentMessages.subList(lastUserIndex + 1, currentMessages.size).map { it.id }
        playSfx(SfxEvent.RETRY)
        stopAll(playStopSfx = false)
        if (discardedIds.isNotEmpty()) {
            var rolledBack = 0
            discardedIds.forEach { id -> rolledBack += memoryDb.rollbackByGenerationId(id) }
            if (rolledBack > 0) refreshMemoryEntriesFromDb()
        }
        val trimmedMessages = currentMessages.subList(0, lastUserIndex + 1).toList()
        settingsRepo.saveChatHistory(trimmedMessages)
        _uiState.update { it.copy(messages = trimmedMessages) }
        sendMessage(lastUserText, skipUserEcho = true)
    }

    fun appendInstantAssistantReply(content: String, speak: Boolean = true) {
        val msg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "assistant",
            content = content,
            mode = ShellMode.CHAT,
            target = _uiState.value.settings.targetBackend,
            isError = false
        )
        _uiState.update { current ->
            val next = current.messages + msg
            settingsRepo.saveChatHistory(next)
            current.copy(messages = next)
        }
        if (speak && _uiState.value.settings.ttsEnabled) {
            speakText(content)
        }
    }

    fun addQuickNote(content: String) {
        val clean = content.trim()
        if (clean.isEmpty()) return
        val title = clean.take(44) + if (clean.length > 44) "…" else ""
        val entry = MemoryEntry(
            id = "note_${UUID.randomUUID().toString().take(8)}",
            title = title,
            content = clean,
            source = "note"
        )
        memoryDb.upsertEntry(entry)
        playSfx(SfxEvent.NOTE)
        _uiState.update { it.copy(memoryEntries = memoryDb.getUserEntries(includeStaging = true)) }
        appendInstantAssistantReply("Заметка сохранена в memory.db: $title", speak = false)
        showBanner("Сохранено в memory.db (note)")
    }

    fun setFlashlightEnabled(enabled: Boolean) {
        _uiState.update { it.copy(isFlashlightOn = enabled) }
    }

    private fun startStreamingTtsQueue() {
        cancelStreamingTtsQueue()
        val channel = Channel<String>(capacity = Channel.UNLIMITED)
        ttsQueueChannel = channel
        ttsWorkerJob = viewModelScope.launch {
            for (sentence in channel) {
                if (sentence.isBlank()) continue
                speakSentenceBlocking(sentence)
            }
            if (pendingUtterances.isEmpty()) {
                _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
            }
        }
    }

    private fun enqueueTtsSentence(sentence: String) {
        ttsQueueChannel?.trySend(sentence)
    }

    private fun finishStreamingTtsQueue() {
        ttsQueueChannel?.close()
    }

    private fun cancelStreamingTtsQueue() {
        ttsWorkerJob?.cancel()
        ttsWorkerJob = null
        ttsQueueChannel?.cancel()
        ttsQueueChannel = null
        tts?.stop()
        pendingUtterances.values.forEach { it.complete(Unit) }
        pendingUtterances.clear()
        _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
    }

    private suspend fun speakSentenceBlocking(sentence: String) {
        val s = _uiState.value.settings
        val clean = sentence.trim().take(500)
        if (clean.isEmpty()) return

        if (ttsReady) {
            val utteranceId = UUID.randomUUID().toString()
            val done = CompletableDeferred<Unit>()
            pendingUtterances[utteranceId] = done
            tts?.setSpeechRate(s.voiceSpeechRate.coerceIn(0.5f, 2.0f))
            tts?.setPitch(s.voicePitch.coerceIn(0.5f, 1.8f))
            val result = tts?.speak(clean, TextToSpeech.QUEUE_ADD, null, utteranceId)
            if (result == TextToSpeech.SUCCESS) {
                done.await()
            } else {
                pendingUtterances.remove(utteranceId)
            }
        }
    }

    private fun speakText(text: String) {
        val buffer = StreamSentenceBuffer()
        val sentences = buffer.append(text.take(800)) + listOfNotNull(buffer.flush())
        if (sentences.isEmpty()) return
        startStreamingTtsQueue()
        sentences.forEach { enqueueTtsSentence(it) }
        finishStreamingTtsQueue()
    }

    private fun refreshMemoryEntriesFromDb() {
        val updated = memoryDb.getUserEntries(includeStaging = true)
        _uiState.update { it.copy(memoryEntries = updated) }
    }

    internal suspend fun handleModelToolCall(
        toolCall: ParsedToolCall,
        hasExternalUntrustedContext: Boolean = false,
        generationId: String? = null
    ): String? {
        val settings = _uiState.value.settings
        return when (toolCall) {
            is ParsedToolCall.SetFlashlight -> {
                val targetOn = toolCall.enable ?: !_uiState.value.isFlashlightOn
                QuickActionsHelper.toggleFlashlight(getApplication(), targetOn)
                    .fold(
                        onSuccess = { enabled ->
                            setFlashlightEnabled(enabled)
                            "[Router] Фонарик ${if (enabled) "включён" else "выключен"}."
                        },
                        onFailure = { err -> "[Router] Фонарик недоступен: ${err.message}" }
                    )
            }
            is ParsedToolCall.SetTimer -> {
                val mins = toolCall.minutes ?: return "[Router] Не указаны минуты для таймера."
                QuickActionsHelper.setTimer(getApplication(), mins)
                    .fold(
                        onSuccess = { msg -> "[Router] $msg" },
                        onFailure = { err -> "[Router] Ошибка таймера: ${err.message}" }
                    )
            }
            is ParsedToolCall.SaveNote -> {
                if (hasExternalUntrustedContext) {
                    return "[Router] Автозапись заметки заблокирована (внешний контекст)."
                }
                val clean = toolCall.text.trim()
                if (clean.isEmpty()) return null
                val now = System.currentTimeMillis()
                val title = clean.take(44) + if (clean.length > 44) "…" else ""
                val entry = MemoryEntry(
                    id = "tool_note_${UUID.randomUUID().toString().take(8)}",
                    title = title,
                    content = clean,
                    source = "note",
                    timestamp = now,
                    updatedAt = now,
                    status = MemoryEntry.STATUS_STAGING,
                    confidence = MemoryEntry.DEFAULT_STAGING_CONFIDENCE,
                    expiresAt = now + MemoryEntry.STAGING_TTL_MS,
                    generationId = generationId
                )
                memoryDb.upsertEntry(entry)
                memoryDb.setMemoryDirty(true)
                refreshMemoryEntriesFromDb()
                "[Router] Черновик заметки отправлен в карантин (staging)."
            }
            is ParsedToolCall.SaveTodoJson -> {
                if (hasExternalUntrustedContext) {
                    return "[Router] Автозапись TODO заблокирована (внешний контекст)."
                }
                val todo = StructuredOutputParser.parseTodoJson(toolCall.rawJson)
                if (todo != null) {
                    val now = System.currentTimeMillis()
                    val entry = StructuredOutputParser.toMemoryEntry(todo).copy(
                        status = MemoryEntry.STATUS_STAGING,
                        confidence = MemoryEntry.DEFAULT_STAGING_CONFIDENCE,
                        expiresAt = now + MemoryEntry.STAGING_TTL_MS,
                        generationId = generationId
                    )
                    memoryDb.upsertEntry(entry)
                    memoryDb.setMemoryDirty(true)
                    refreshMemoryEntriesFromDb()
                    "[Router] Черновик TODO JSON отправлен в карантин (${todo.items.size} задач, staging)."
                } else {
                    null
                }
            }
            is ParsedToolCall.EscalateToPcAgent -> {
                if (!settings.smartRoutingEnabled) return null
                networkClient.sendPcCommandStructured(
                    pcHost = settings.pcHost,
                    command = toolCall.command,
                    authToken = settings.pcAuthToken
                ).fold(
                    onSuccess = { resp -> "[${resp.badge}]\n${resp.text}" },
                    onFailure = { err -> "[PC Agent недоступен: ${err.message}]" }
                )
            }
            is ParsedToolCall.OffloadTo27b -> {
                if (!settings.smartOffload27bEnabled || toolCall.prompt.isBlank()) return null
                val extra = JSONObject().apply {
                    put("route", "offload_27b")
                    put("model_hint", "27b")
                    put("reason", toolCall.reason)
                }
                networkClient.sendPcCommandStructured(
                    pcHost = settings.pcHost,
                    command = toolCall.prompt,
                    authToken = settings.pcAuthToken,
                    extraArgs = extra
                ).fold(
                    onSuccess = { resp -> "[${resp.badge}]\n${resp.text}" },
                    onFailure = { err -> "[PC 27B недоступен: ${err.message}]" }
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        pcProbeJob?.cancel()
        proactiveMonitor.stop()
        stopAll(playStopSfx = false)
        sfxPlayer.release()
        NativeLlamaBridge.unloadModel()
        VoskSttEngine.unload()
        tts?.stop()
        tts?.shutdown()
    }
}
