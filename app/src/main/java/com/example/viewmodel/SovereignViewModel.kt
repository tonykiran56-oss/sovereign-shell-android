package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppSettingsRepository
import com.example.model.AppSettingsState
import com.example.model.ChatMessage
import com.example.model.DownloadProgressState
import com.example.model.GgufModelInfo
import com.example.model.LocalModelFile
import com.example.model.MemoryEntry
import com.example.model.ShellMode
import com.example.model.ShellTab
import com.example.model.TargetBackend
import com.example.nativebridge.JniCapabilities
import com.example.nativebridge.NativeLlamaBridge
import com.example.network.LlmNetworkClient
import com.example.storage.ModelStorageManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

data class SovereignUiState(
    val selectedTab: ShellTab = ShellTab.CHAT,
    val selectedMode: ShellMode = ShellMode.CHAT,
    val settings: AppSettingsState = AppSettingsState(),
    val messages: List<ChatMessage> = emptyList(),
    val isSending: Boolean = false,
    val isListening: Boolean = false,
    val models: List<GgufModelInfo> = AppSettingsRepository.DEFAULT_MODELS,
    val localGgufFiles: List<LocalModelFile> = emptyList(),
    val folderDisplayName: String = "Папка не выбрана",
    val hasFolderPermission: Boolean = false,
    val downloadStates: Map<String, DownloadProgressState> = emptyMap(),
    val verifiedHashes: Map<String, String> = emptyMap(),
    val memoryEntries: List<MemoryEntry> = emptyList(),
    val connectionTestStatus: String? = null,
    val isTestingConnection: Boolean = false,
    val userBannerMessage: String? = null,
    val localFileHashes: Map<String, String> = emptyMap(),
    val jniCapabilities: JniCapabilities = JniCapabilities(),
    val isLoadingJniModel: Boolean = false
)

class SovereignViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = AppSettingsRepository(application)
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
        val verifiedHashes = settingsRepo.loadVerifiedHashes()
        val savedMessages = settingsRepo.loadChatHistory()
        val savedMemory = settingsRepo.loadMemoryEntries()

        val initialMessages = savedMessages.ifEmpty {
            listOf(
                ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = "assistant",
                    content = "Sovereign Shell готов. Выберите цель (TERMUX или PC AGENT) и введите команду или вопрос.",
                    mode = ShellMode.CHAT,
                    target = settings.targetBackend
                )
            )
        }

        val hasPerm = storageManager.hasValidTreePermission(settings.modelsFolderUri)
        val folderLabel = if (hasPerm) {
            storageManager.getFolderDisplayName(settings.modelsFolderUri)
        } else {
            "Папка не выбрана"
        }

        _uiState.value = SovereignUiState(
            settings = settings,
            messages = initialMessages,
            models = AppSettingsRepository.DEFAULT_MODELS + customModels,
            folderDisplayName = folderLabel,
            hasFolderPermission = hasPerm,
            verifiedHashes = verifiedHashes,
            memoryEntries = savedMemory,
            jniCapabilities = NativeLlamaBridge.getCapabilities()
        )

        if (hasPerm && !settings.modelsFolderUri.isNullOrBlank()) {
            refreshLocalFiles(settings.modelsFolderUri)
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

    fun toggleTargetBackendQuick() {
        val current = _uiState.value.settings
        val entries = TargetBackend.entries
        val next = entries[(entries.indexOf(current.targetBackend) + 1) % entries.size]
        updateSettings(current.copy(targetBackend = next))
    }

    fun updateSettings(newSettings: AppSettingsState) {
        settingsRepo.saveSettings(newSettings)
        _uiState.update { it.copy(settings = newSettings) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        val updated = _uiState.value.settings.copy(ttsEnabled = enabled)
        updateSettings(updated)
        if (!enabled) {
            tts?.stop()
        }
    }

    fun setListening(listening: Boolean) {
        _uiState.update { it.copy(isListening = listening) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(userBannerMessage = null) }
    }

    fun showBanner(message: String) {
        _uiState.update { it.copy(userBannerMessage = message) }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _uiState.value.isSending) return

        val stateSnapshot = _uiState.value
        val target = stateSnapshot.settings.targetBackend
        val mode = stateSnapshot.selectedMode

        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            content = text,
            mode = mode,
            target = target
        )

        val updatedList = stateSnapshot.messages + userMsg
        settingsRepo.saveChatHistory(updatedList)
        _uiState.update {
            it.copy(
                messages = updatedList,
                isSending = true
            )
        }

        viewModelScope.launch {
            if (target == TargetBackend.LOCAL_JNI) {
                val streamMsgId = UUID.randomUUID().toString()
                val placeholder = ChatMessage(
                    id = streamMsgId,
                    role = "assistant",
                    content = "",
                    mode = mode,
                    target = target
                )
                _uiState.update { it.copy(messages = it.messages + placeholder) }

                val prompt = buildString {
                    if (stateSnapshot.settings.systemPrompt.isNotBlank()) {
                        append("<|system|>\n").append(stateSnapshot.settings.systemPrompt.trim()).append("\n")
                    }
                    append("<|user|>\n").append(text).append("\n<|assistant|>\n")
                }

                val streamBuffer = StringBuilder()
                val fullReply = NativeLlamaBridge.generate(
                    prompt = prompt,
                    maxTokens = 384,
                    temperature = 0.7f,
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
                    .ifBlank { "(пустой ответ от JNI-движка)" }

                if (_uiState.value.settings.ttsEnabled && ttsReady && !finalText.startsWith("[JNI")) {
                    speakText(finalText)
                }

                _uiState.update { current ->
                    val nextMessages = current.messages.map { m ->
                        if (m.id == streamMsgId) m.copy(content = finalText) else m
                    }
                    settingsRepo.saveChatHistory(nextMessages)
                    current.copy(
                        messages = nextMessages,
                        isSending = false
                    )
                }
                return@launch
            }

            val result = when (target) {
                TargetBackend.LOCAL_JNI -> Result.success("")
                TargetBackend.TERMUX -> networkClient.sendTermuxChat(
                    endpointUrl = stateSnapshot.settings.termuxEndpoint,
                    userContent = text,
                    mode = mode,
                    systemPrompt = stateSnapshot.settings.systemPrompt
                )

                TargetBackend.PC_AGENT -> networkClient.sendPcCommand(
                    pcHost = stateSnapshot.settings.pcHost,
                    command = text,
                    authToken = stateSnapshot.settings.pcAuthToken
                )
            }

            val replyMsg = result.fold(
                onSuccess = { replyText ->
                    if (_uiState.value.settings.ttsEnabled && ttsReady) {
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
                    isSending = false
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
        _uiState.update { it.copy(messages = fresh) }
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
            _uiState.update { it.copy(localGgufFiles = files) }
        }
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
        _uiState.update { it.copy(userBannerMessage = "Активная модель: $modelName") }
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
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString(),
            title = "${message.role.uppercase()} • ${message.target.displayName}",
            content = message.content,
            source = message.mode.label
        )
        val next = listOf(entry) + _uiState.value.memoryEntries
        settingsRepo.saveMemoryEntries(next)
        _uiState.update {
            it.copy(
                memoryEntries = next,
                userBannerMessage = "Сохранено в Memory"
            )
        }
    }

    fun addMemoryNote(title: String, content: String) {
        if (content.isBlank()) return
        val entry = MemoryEntry(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { "Заметка" },
            content = content.trim(),
            source = "Manual"
        )
        val next = listOf(entry) + _uiState.value.memoryEntries
        settingsRepo.saveMemoryEntries(next)
        _uiState.update {
            it.copy(
                memoryEntries = next,
                userBannerMessage = "Запись добавлена в Memory"
            )
        }
    }

    fun deleteMemoryEntry(id: String) {
        val next = _uiState.value.memoryEntries.filterNot { it.id == id }
        settingsRepo.saveMemoryEntries(next)
        _uiState.update { it.copy(memoryEntries = next) }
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
                    val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 6)
                    val loaded = NativeLlamaBridge.loadModel(
                        modelPath = localPath.absolutePath,
                        nCtx = 2048,
                        nThreads = threads
                    )
                    val caps = NativeLlamaBridge.getCapabilities()
                    if (loaded) {
                        activateModel(file.uriString, file.name)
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
                                "Не удалось загрузить ${file.name} в llama.cpp"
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
        val clean = text.take(600)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    override fun onCleared() {
        super.onCleared()
        NativeLlamaBridge.unloadModel()
        tts?.stop()
        tts?.shutdown()
    }
}
