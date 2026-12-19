package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettingsRepository
import com.example.data.MemoryDatabaseHelper
import com.example.model.AppSettingsState
import com.example.model.AttachedImage
import com.example.model.ChatMessage
import com.example.model.ConflictResolutionMode
import com.example.model.DownloadProgressState
import com.example.model.GgufModelInfo
import com.example.model.ImageGenBackend
import com.example.model.LocalModelFile
import com.example.model.LocalVoiceModelFile
import com.example.model.MemoryConflict
import com.example.model.MemoryEntry
import com.example.model.ShellMode
import com.example.model.ShellTab
import com.example.model.SttEngine
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.model.VoiceEngine
import com.example.nativebridge.JniCapabilities
import com.example.nativebridge.NativeLlamaBridge
import com.example.nativebridge.PiperCapabilities
import com.example.nativebridge.PiperTtsEngine
import com.example.nativebridge.VoskCapabilities
import com.example.nativebridge.VoskSttEngine
import com.example.network.ImageGenRequest
import com.example.network.LlmNetworkClient
import com.example.storage.ImageMediaHelper
import com.example.storage.ModelStorageManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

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
    val isSending: Boolean = false,
    val sendingStatusText: String? = null,
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val voiceAmplitude: Float = 0f,
    val models: List<GgufModelInfo> = AppSettingsRepository.DEFAULT_MODELS,
    val localGgufFiles: List<LocalModelFile> = emptyList(),
    val folderDisplayName: String = "Папка не выбрана",
    val hasFolderPermission: Boolean = false,
    val localVoiceFiles: List<LocalVoiceModelFile> = emptyList(),
    val voiceFolderDisplayName: String = "Папка не выбрана",
    val hasVoiceFolderPermission: Boolean = false,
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
    val piperCapabilities: PiperCapabilities = PiperCapabilities(),
    val voskCapabilities: VoskCapabilities = VoskCapabilities(),
    val isLoadingJniModel: Boolean = false
)

class SovereignViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = AppSettingsRepository(application)
    private val memoryDb = MemoryDatabaseHelper(application)
    private val networkClient = LlmNetworkClient()
    private val storageManager = ModelStorageManager(application)

    private val downloadJobs = mutableMapOf<String, Job>()

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _uiState = MutableStateFlow(SovereignUiState())
    val uiState: StateFlow<SovereignUiState> = _uiState.asStateFlow()

    init {
        loadInitialState()
        initTts()
    }

    private fun loadInitialState() {
        val settings = settingsRepo.loadSettings()
        val customModels = settingsRepo.loadCustomModels()
        val customPrompts = settingsRepo.loadCustomPromptPresets()
        val verifiedHashes = settingsRepo.loadVerifiedHashes()
        val savedMessages = settingsRepo.loadChatHistory()
        // Migrate legacy SharedPreferences entries into SQLite memory.db once
        memoryDb.migrateIfEmpty(settingsRepo.loadMemoryEntries())
        val savedMemory = memoryDb.getAllEntries()
        val lastSync = settingsRepo.loadLastSyncTime()

        val initialMessages = savedMessages.ifEmpty {
            listOf(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    content = "Sovereign Shell v5.0 готов. Доступны: Chat, Vision (фото/камера), Code, Generate (SD/Flux/PC Agent), AGENTS.md и SQLite Memory (RAG).",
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

        val hasVoicePerm = storageManager.hasValidTreePermission(settings.voiceFolderUri)
        val voiceFolderLabel = if (hasVoicePerm) {
            storageManager.getFolderDisplayName(settings.voiceFolderUri)
        } else {
            "Папка не выбрана"
        }

        _uiState.value = SovereignUiState(
            settings = settings,
            promptPresets = AppSettingsRepository.DEFAULT_PROMPT_PRESETS + customPrompts,
            messages = initialMessages,
            models = AppSettingsRepository.DEFAULT_MODELS + customModels,
            folderDisplayName = modelsFolderLabel,
            hasFolderPermission = hasModelsPerm,
            voiceFolderDisplayName = voiceFolderLabel,
            hasVoiceFolderPermission = hasVoicePerm,
            verifiedHashes = verifiedHashes,
            memoryEntries = savedMemory,
            lastSyncTime = lastSync,
            jniCapabilities = NativeLlamaBridge.getCapabilities(),
            piperCapabilities = PiperTtsEngine.getCapabilities(),
            voskCapabilities = VoskSttEngine.getCapabilities()
        )

        if (hasModelsPerm && !settings.modelsFolderUri.isNullOrBlank()) {
            refreshLocalFiles(settings.modelsFolderUri)
        }
        if (hasVoicePerm && !settings.voiceFolderUri.isNullOrBlank()) {
            refreshVoiceFiles(settings.voiceFolderUri)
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
                        _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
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
        _uiState.update { it.copy(settings = newSettings) }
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

    fun setImageGenBackend(backend: ImageGenBackend) {
        val s = _uiState.value.settings
        val updatedEndpoint = when {
            backend == ImageGenBackend.PC_AGENT -> {
                val base = s.pcHost.trim().ifBlank { "192.168.1.100:8000" }
                    .let { if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "http://$it" }
                    .trimEnd('/').removeSuffix("/api/v1/command")
                "$base/api/v1/generate"
            }
            backend == ImageGenBackend.SD_WEBUI && !s.imageGenEndpoint.contains("/sdapi/") -> {
                "http://192.168.1.100:7860/sdapi/v1/txt2img"
            }
            backend == ImageGenBackend.OPENAI_IMAGES && !s.imageGenEndpoint.contains("/images/") -> {
                "https://api.openai.com/v1/images/generations"
            }
            else -> s.imageGenEndpoint
        }
        updateSettings(s.copy(imageGenBackend = backend, imageGenEndpoint = updatedEndpoint))
    }

    fun setImageGenSize(width: Int, height: Int) {
        updateSettings(_uiState.value.settings.copy(imageGenWidth = width, imageGenHeight = height))
    }

    fun setImageGenSteps(steps: Int) {
        updateSettings(_uiState.value.settings.copy(imageGenSteps = steps))
    }

    fun setImageGenNegativePrompt(negative: String) {
        updateSettings(_uiState.value.settings.copy(imageGenNegativePrompt = negative))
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
                val displayName = storageManager.getFolderDisplayName(uri.toString())
                    .substringAfterLast('/')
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
        if (engine == SttEngine.VOSK_OFFLINE && !_uiState.value.voskCapabilities.voskLinked) {
            showBanner("libvosk не слинкован в этой сборке — используется Android SpeechRecognizer")
        }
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

    fun sendMessage(rawText: String) {
        val stateSnapshot = _uiState.value
        if (stateSnapshot.isSending) return

        val attached = stateSnapshot.attachedImage
        val text = rawText.trim()
        if (text.isEmpty() && attached == null) return

        val target = stateSnapshot.settings.targetBackend
        val mode = stateSnapshot.selectedMode
        val effectiveUserText = if (text.isNotEmpty()) text else "Опиши и проанализируй это изображение."

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = effectiveUserText,
            mode = mode,
            target = target,
            imagePath = if (mode != ShellMode.GENERATE) attached?.localPath else null
        )

        val updatedList = stateSnapshot.messages + userMsg
        settingsRepo.saveChatHistory(updatedList)
        _uiState.update {
            it.copy(
                messages = updatedList,
                attachedImage = if (mode != ShellMode.GENERATE) null else it.attachedImage,
                isSending = true,
                sendingStatusText = when {
                    mode == ShellMode.GENERATE -> "Генерация изображения (${stateSnapshot.settings.imageGenBackend.displayName})..."
                    attached != null -> "Анализ фото (${target.displayName})..."
                    else -> "Запрос к ${target.displayName}..."
                }
            )
        }

        // 1. IMAGE GENERATION MODE
        if (mode == ShellMode.GENERATE) {
            viewModelScope.launch {
                val s = stateSnapshot.settings
                val req = ImageGenRequest(
                    backend = s.imageGenBackend,
                    endpointUrl = s.imageGenEndpoint,
                    pcHost = s.pcHost,
                    authToken = if (s.imageGenBackend == ImageGenBackend.PC_AGENT) s.pcAuthToken else s.imageGenApiKey,
                    prompt = effectiveUserText,
                    negativePrompt = s.imageGenNegativePrompt,
                    width = s.imageGenWidth,
                    height = s.imageGenHeight,
                    steps = s.imageGenSteps
                )

                val genResult = networkClient.generateImage(req)
                val replyMsg = genResult.fold(
                    onSuccess = { bytes ->
                        val saved = ImageMediaHelper.saveGeneratedImageBytes(getApplication(), bytes)
                        saved.fold(
                            onSuccess = { file ->
                                ChatMessage(
                                    id = UUID.randomUUID().toString(),
                                    role = "assistant",
                                    content = "Готово (${s.imageGenBackend.displayName}, ${s.imageGenWidth}x${s.imageGenHeight}): $effectiveUserText",
                                    mode = ShellMode.GENERATE,
                                    target = target,
                                    imagePath = file.absolutePath,
                                    isGeneratedImage = true
                                )
                            },
                            onFailure = { err ->
                                ChatMessage(
                                    id = UUID.randomUUID().toString(),
                                    role = "assistant",
                                    content = "Ошибка сохранения изображения: ${err.message}",
                                    mode = ShellMode.GENERATE,
                                    target = target,
                                    isError = true
                                )
                            }
                        )
                    },
                    onFailure = { err ->
                        ChatMessage(
                            id = UUID.randomUUID().toString(),
                            role = "assistant",
                            content = "Не удалось сгенерировать изображение: ${err.message}\nПроверьте URL движка SD WebUI / PC Agent / Flux в Settings.",
                            mode = ShellMode.GENERATE,
                            target = target,
                            isError = true
                        )
                    }
                )

                _uiState.update { current ->
                    val nextMessages = current.messages + replyMsg
                    settingsRepo.saveChatHistory(nextMessages)
                    current.copy(
                        messages = nextMessages,
                        isSending = false,
                        sendingStatusText = null
                    )
                }
            }
            return
        }

        // 2. VISION / CHAT / CODE MODE
        val memoryContext = if (stateSnapshot.settings.injectMemoryContext) {
            memoryDb.searchRelevantFacts(effectiveUserText, limit = 8)
        } else {
            emptyList()
        }
        val historyContext = if (stateSnapshot.settings.injectMemoryContext) {
            stateSnapshot.messages
        } else {
            emptyList()
        }
        val agentsRules = if (stateSnapshot.settings.agentsMdEnabled) {
            stateSnapshot.settings.agentsMdContent
        } else {
            ""
        }

        viewModelScope.launch {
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
                        current.copy(messages = next, isSending = false, sendingStatusText = null)
                    }
                    return@launch
                }

                // Auto-load saved active local model if JNI isn't loaded yet
                if (!NativeLlamaBridge.getCapabilities().modelLoaded) {
                    _uiState.update { it.copy(sendingStatusText = "Автозагрузка модели в JNI...") }
                    val autoLoaded = autoLoadActiveLocalModelSuspend()
                    if (!autoLoaded) {
                        val caps = NativeLlamaBridge.getCapabilities()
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
                                isSending = false,
                                sendingStatusText = null,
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
                    basePrompt = stateSnapshot.settings.systemPrompt,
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
                    userMessage = effectiveUserText
                )

                val streamBuffer = StringBuilder()
                val fullReply = NativeLlamaBridge.generate(
                    prompt = prompt,
                    maxTokens = 384,
                    temperature = if (mode == ShellMode.CODE) 0.25f else 0.7f,
                    onToken = { piece ->
                        streamBuffer.append(piece)
                        val partialText = streamBuffer.toString()
                        _uiState.update { current ->
                            current.copy(
                                messages = current.messages.map { m ->
                                    if (m.id == streamMsgId) m.copy(content = partialText) else m
                                }
                            )
                        }
                    }
                )

                val finalText = fullReply.ifBlank { streamBuffer.toString() }
                    .ifBlank { "[JNI Error] Пустой ответ от модели." }

                val isErr = finalText.startsWith("[JNI")
                if (_uiState.value.settings.ttsEnabled && !isErr) {
                    speakText(finalText)
                }

                _uiState.update { current ->
                    val nextMessages = current.messages.map { m ->
                        if (m.id == streamMsgId) m.copy(content = finalText, isError = isErr) else m
                    }
                    settingsRepo.saveChatHistory(nextMessages)
                    current.copy(
                        messages = nextMessages,
                        isSending = false,
                        sendingStatusText = null
                    )
                }
                return@launch
            }

            val result = when (target) {
                TargetBackend.LOCAL_JNI -> Result.success("")
                TargetBackend.TERMUX -> networkClient.sendTermuxChat(
                    endpointUrl = stateSnapshot.settings.termuxEndpoint,
                    userContent = effectiveUserText,
                    mode = mode,
                    systemPrompt = stateSnapshot.settings.systemPrompt,
                    agentsMdRules = agentsRules,
                    memoryFacts = memoryContext,
                    recentHistory = historyContext,
                    imageBase64Jpeg = imageBase64
                )

                TargetBackend.PC_AGENT -> if (imageBase64 != null) {
                    networkClient.sendPcVision(
                        pcHost = stateSnapshot.settings.pcHost,
                        prompt = effectiveUserText,
                        imageBase64Jpeg = imageBase64,
                        authToken = stateSnapshot.settings.pcAuthToken
                    )
                } else {
                    networkClient.sendPcCommand(
                        pcHost = stateSnapshot.settings.pcHost,
                        command = effectiveUserText,
                        authToken = stateSnapshot.settings.pcAuthToken
                    )
                }
            }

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
                        isError = false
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
                        isError = true
                    )
                }
            )

            _uiState.update { current ->
                val nextMessages = current.messages + replyMsg
                settingsRepo.saveChatHistory(nextMessages)
                current.copy(
                    messages = nextMessages,
                    isSending = false,
                    sendingStatusText = null
                )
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
        _uiState.update { it.copy(messages = fresh, attachedImage = null) }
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

    fun onVoiceFolderSelected(uri: Uri?) {
        if (uri == null) return
        storageManager.persistTreePermission(uri)
        val uriString = uri.toString()
        settingsRepo.saveVoiceFolderUri(uriString)
        val displayName = storageManager.getFolderDisplayName(uriString)
        val updatedSettings = _uiState.value.settings.copy(voiceFolderUri = uriString)
        _uiState.update {
            it.copy(
                settings = updatedSettings,
                voiceFolderDisplayName = displayName,
                hasVoiceFolderPermission = true,
                userBannerMessage = "Папка голоса сохранена: $displayName"
            )
        }
        refreshVoiceFiles(uriString)
    }

    fun refreshLocalFiles(treeUriString: String? = _uiState.value.settings.modelsFolderUri) {
        if (treeUriString.isNullOrBlank()) return
        viewModelScope.launch {
            val files = storageManager.listGgufFiles(treeUriString)
            _uiState.update { it.copy(localGgufFiles = files) }
            if (_uiState.value.settings.targetBackend == TargetBackend.LOCAL_JNI &&
                !NativeLlamaBridge.getCapabilities().modelLoaded
            ) {
                tryAutoLoadActiveLocalModel()
            }
        }
    }

    fun refreshVoiceFiles(treeUriString: String? = _uiState.value.settings.voiceFolderUri) {
        if (treeUriString.isNullOrBlank()) return
        viewModelScope.launch {
            val files = storageManager.listVoiceOnnxFiles(treeUriString)
            _uiState.update { it.copy(localVoiceFiles = files) }
        }
    }

    fun selectAndLoadVoice(file: LocalVoiceModelFile) {
        viewModelScope.launch {
            val result = PiperTtsEngine.loadVoiceFromSaf(
                context = getApplication(),
                onnxUri = Uri.parse(file.onnxUriString),
                onnxFileName = file.name,
                configJsonUri = file.configUriString?.let { Uri.parse(it) }
            )
            result.fold(
                onSuccess = { caps ->
                    val updated = _uiState.value.settings.copy(
                        voiceEngine = VoiceEngine.PIPER_ONNX,
                        activeVoiceName = file.name,
                        activeVoiceOnnxUri = file.onnxUriString,
                        activeVoiceConfigUri = file.configUriString
                    )
                    updateSettings(updated)
                    _uiState.update {
                        it.copy(
                            piperCapabilities = caps,
                            userBannerMessage = if (caps.onnxLinked) {
                                "Голос Piper загружен: ${file.name}"
                            } else {
                                "Файл голоса выбран: ${file.name} (ONNX runtime подключается в CI)"
                            }
                        )
                    }
                },
                onFailure = { err ->
                    showBanner("Ошибка загрузки голоса: ${err.message}")
                }
            )
        }
    }

    fun testVoiceOutput() {
        speakText("Голосовой модуль Sovereign Shell активен и готов к работе.")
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
        val updated = _uiState.value.settings.copy(
            activeModelId = modelId,
            activeModelName = modelName
        )
        updateSettings(updated)
        val matchingLocal = _uiState.value.localGgufFiles.firstOrNull {
            it.uriString == modelId || it.name.equals(modelName, ignoreCase = true)
        }
        if (matchingLocal != null && !matchingLocal.name.contains("mmproj", ignoreCase = true)) {
            loadLocalFileIntoJni(matchingLocal)
        } else {
            _uiState.update { it.copy(userBannerMessage = "Активная модель: $modelName") }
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
        val next = memoryDb.getAllEntries()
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
        val next = memoryDb.getAllEntries()
        _uiState.update {
            it.copy(
                memoryEntries = next,
                userBannerMessage = "Запись добавлена в memory.db"
            )
        }
    }

    fun deleteMemoryEntry(id: String) {
        memoryDb.deleteByRemoteId(id)
        val next = memoryDb.getAllEntries()
        _uiState.update { it.copy(memoryEntries = next) }
    }

    fun setMemoryConflictMode(mode: ConflictResolutionMode) {
        updateSettings(_uiState.value.settings.copy(memoryConflictMode = mode))
    }

    fun syncMemory() {
        if (_uiState.value.isSyncingMemory) return
        val s = _uiState.value.settings
        val localEntries = _uiState.value.memoryEntries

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
                    val remoteById = remoteEntries.associateBy { it.id }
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

                    val sortedMerged = merged.sortedByDescending { it.updatedAt }
                    memoryDb.replaceAllEntries(sortedMerged)

                    if (conflicts.isEmpty()) {
                        val commitRes = networkClient.commitMemoryToPc(
                            pcHost = s.pcHost,
                            authToken = s.pcAuthToken,
                            mergedEntries = sortedMerged
                        )
                        val syncTime = System.currentTimeMillis()
                        settingsRepo.saveLastSyncTime(syncTime)
                        val statusText = if (commitRes.isSuccess) {
                            "ПК вернул: ${remoteEntries.size} • всего: ${sortedMerged.size}"
                        } else {
                            "Слито локально (${sortedMerged.size}), commit: ${commitRes.exceptionOrNull()?.message}"
                        }
                        _uiState.update {
                            it.copy(
                                isSyncingMemory = false,
                                memoryEntries = sortedMerged,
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
                                memoryEntries = sortedMerged,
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

        val currentEntries = _uiState.value.memoryEntries.toMutableList()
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

        val sorted = currentEntries.sortedByDescending { it.updatedAt }
        memoryDb.replaceAllEntries(sorted)
        val remaining = currentConflicts.filterNot { it.id == conflictId }

        _uiState.update {
            it.copy(
                memoryEntries = sorted,
                pendingMemoryConflicts = remaining
            )
        }

        if (remaining.isEmpty()) {
            val s = _uiState.value.settings
            viewModelScope.launch {
                networkClient.commitMemoryToPc(s.pcHost, s.pcAuthToken, sorted)
                val syncTime = System.currentTimeMillis()
                settingsRepo.saveLastSyncTime(syncTime)
                _uiState.update {
                    it.copy(
                        lastSyncTime = syncTime,
                        memorySyncStatus = "Конфликты решены, синхронизировано (${sorted.size})",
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
            nThreads = settings.jniThreads.coerceIn(1, 8)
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
        val safeCtx = if (contextSize in setOf(2048, 3072, 4096)) contextSize else 2048
        updateSettings(_uiState.value.settings.copy(jniContextSize = safeCtx))
    }

    fun loadLocalFileIntoJni(file: LocalModelFile) {
        if (_uiState.value.isLoadingJniModel) return
        _uiState.update {
            it.copy(
                isLoadingJniModel = true,
                userBannerMessage = "Подготовка ${file.name} для JNI..."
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
                        nCtx = settings.jniContextSize,
                        nBatch = settings.jniBatchSize,
                        nThreads = settings.jniThreads.coerceIn(1, 8)
                    )
                    val caps = NativeLlamaBridge.getCapabilities()
                    if (loaded) {
                        val updated = _uiState.value.settings.copy(
                            activeModelId = file.uriString,
                            activeModelName = file.name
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
        NativeLlamaBridge.unloadModel()
        _uiState.update {
            it.copy(
                jniCapabilities = NativeLlamaBridge.getCapabilities(),
                userBannerMessage = "Модель выгружена из JNI памяти"
            )
        }
    }

    fun stopJniGeneration() {
        NativeLlamaBridge.stopGeneration()
    }

    private fun speakText(text: String) {
        val s = _uiState.value.settings
        val clean = text.take(600)
        viewModelScope.launch {
            if (s.voiceEngine == VoiceEngine.PIPER_ONNX) {
                _uiState.update { it.copy(isSpeaking = true) }
                val piperPlayed = PiperTtsEngine.synthesizeAndPlay(
                    text = clean,
                    speechRate = s.voiceSpeechRate,
                    speakerId = s.piperSpeakerId,
                    onAmplitude = { amp ->
                        _uiState.update { it.copy(voiceAmplitude = amp, isSpeaking = amp > 0.01f) }
                    }
                )
                if (piperPlayed) {
                    _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
                    return@launch
                }
                _uiState.update { it.copy(isSpeaking = false, voiceAmplitude = 0f) }
            }

            if (ttsReady) {
                tts?.setSpeechRate(s.voiceSpeechRate.coerceIn(0.5f, 2.0f))
                tts?.setPitch(s.voicePitch.coerceIn(0.5f, 1.8f))
                tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        NativeLlamaBridge.unloadModel()
        PiperTtsEngine.unloadVoice()
        tts?.stop()
        tts?.shutdown()
    }
}
