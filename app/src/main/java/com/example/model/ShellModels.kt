package com.example.model

enum class ShellTab(val title: String) {
    CHAT("Chat"),
    MODELS("Models"),
    SETTINGS("Settings"),
    MEMORY("Memory")
}

enum class TargetBackend(val displayName: String) {
    LOCAL_JNI("LOCAL JNI"),
    TERMUX("TERMUX"),
    PC_AGENT("PC AGENT");

    /**
     * As of v10.5, voice capture automatically releases the mic after a command
     * is finalized/dispatched in all modes (LOCAL_JNI, TERMUX, and PC_AGENT).
     */
    val autoReleaseMicAfterCommand: Boolean
        get() = true
}

enum class ShellMode(val label: String) {
    CHAT("Chat"),
    VISION("Vision"),
    CODE("Code")
}

enum class SttEngine(val displayName: String) {
    ANDROID_SPEECH("Android STT"),
    VOSK_OFFLINE("Vosk Offline (JNI)")
}

enum class ConflictResolutionMode(val label: String) {
    LAST_WRITE_WINS("Last-Write-Wins"),
    MANUAL("Ручное подтверждение")
}

data class ChatMessage(
    val id: String,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val mode: ShellMode = ShellMode.CHAT,
    val target: TargetBackend = TargetBackend.TERMUX,
    val timestamp: Long = System.currentTimeMillis(),
    val isError: Boolean = false,
    val imagePath: String? = null,
    val sourceBadge: String? = null
)

data class AttachedImage(
    val localPath: String,
    val displayName: String,
    val width: Int,
    val height: Int,
    val sizeKb: Long
)

data class AttachedFile(
    val fileName: String,
    val text: String,
    val originalLength: Int,
    val truncated: Boolean,
    val parsedViaPc: Boolean = false,
    val estimatedTokens: Int = 0,
    val contextPercent: Int = 0,
    val trimmedForNCtx: Boolean = false
)

data class RagDocumentSummary(
    val source: String,
    val displayName: String,
    val chunkCount: Int,
    val updatedAt: Long
)

data class GgufModelInfo(
    val id: String,
    val name: String,
    val fileName: String,
    val quant: String,
    val sizeLabel: String,
    val sizeBytes: Long = 0L,
    val url: String,
    val expectedSha256: String = "",
    val minRamGb: Int = 4,
    val defaultNCtx: Int = 2048,
    val license: String = "Проверить лицензию на странице модели",
    val tested: Boolean = false,
    val sourceRepo: String = "",
    val isCustom: Boolean = false
)

data class LocalModelFile(
    val name: String,
    val uriString: String,
    val sizeBytes: Long
)

data class DownloadProgressState(
    val modelId: String,
    val bytesRead: Long,
    val totalBytes: Long,
    val statusText: String,
    val isRunning: Boolean = true,
    val isComplete: Boolean = false,
    val isError: Boolean = false,
    val verifiedSha256: String? = null
)

data class MemoryEntry(
    val id: String,
    val title: String,
    val content: String,
    val source: String,
    val timestamp: Long = System.currentTimeMillis(),
    val updatedAt: Long = timestamp,
    val status: String = STATUS_VERIFIED,
    val confidence: Double = DEFAULT_VERIFIED_CONFIDENCE,
    val expiresAt: Long = 0L,
    val generationId: String? = null
) {
    val isStaging: Boolean get() = status.equals(STATUS_STAGING, ignoreCase = true)

    companion object {
        const val STATUS_STAGING = "staging"
        const val STATUS_VERIFIED = "verified"
        const val DEFAULT_STAGING_CONFIDENCE = 0.4
        const val DEFAULT_VERIFIED_CONFIDENCE = 0.9
        const val STAGING_TTL_MS = 36L * 60L * 60L * 1000L
        const val STAGING_SLEEP_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        const val SOURCE_DIALOG = "dialog"
        const val SOURCE_AFTERTHOUGHT = "afterthought"
        const val SOURCE_REFLECTION = "reflection"
    }
}

data class MemoryConflict(
    val id: String,
    val localEntry: MemoryEntry,
    val remoteEntry: MemoryEntry
)

data class SystemPromptPreset(
    val id: String,
    val name: String,
    val prompt: String,
    val isCustom: Boolean = false
)

data class AppSettingsState(
    val targetBackend: TargetBackend = TargetBackend.LOCAL_JNI,
    val termuxEndpoint: String = "http://127.0.0.1:8080/v1/chat/completions",
    val pcHost: String = "192.168.1.100:8765",
    val pcAuthToken: String = "",
    val activeModelId: String = "qwen2.5-3b-instruct-q4_k_m",
    val activeModelName: String = "Qwen 2.5 3B Instruct",
    val modelsFolderUri: String? = null,
    val ttsEnabled: Boolean = true,
    val systemPrompt: String = "",
    val activePromptPresetId: String = "default",
    val voiceSpeechRate: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val memoryConflictMode: ConflictResolutionMode = ConflictResolutionMode.LAST_WRITE_WINS,
    val injectMemoryContext: Boolean = true,
    val agentsMdEnabled: Boolean = true,
    val agentsMdFileName: String = "",
    val agentsMdContent: String = "",
    val sttEngine: SttEngine = SttEngine.ANDROID_SPEECH,
    val voskFolderUri: String? = null,
    val voskModelName: String = "Не выбрана",
    val jniThreads: Int = defaultJniThreads(),
    val jniBatchSize: Int = 512,
    val jniContextSize: Int = 2048,
    val jniKvCacheQ8: Boolean = true,
    val jniEnableMmap: Boolean = true,
    val sfxEnabled: Boolean = true,
    val smartRoutingEnabled: Boolean = false,
    val smartOffload27bEnabled: Boolean = false
)

fun defaultJniThreads(availableProcessors: Int = Runtime.getRuntime().availableProcessors()): Int =
    if (availableProcessors >= 4) 4 else availableProcessors.coerceIn(1, 8)
