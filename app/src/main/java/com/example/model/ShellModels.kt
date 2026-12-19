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
    PC_AGENT("PC AGENT")
}

enum class ShellMode(val label: String) {
    CHAT("Chat"),
    VISION("Vision"),
    CODE("Code"),
    GENERATE("Generate")
}

enum class VoiceEngine(val displayName: String) {
    PIPER_ONNX("Piper ONNX (Offline)"),
    SYSTEM_TTS("Android TTS")
}

enum class SttEngine(val displayName: String) {
    ANDROID_SPEECH("Android STT"),
    VOSK_OFFLINE("Vosk Offline (JNI)")
}

enum class ConflictResolutionMode(val label: String) {
    LAST_WRITE_WINS("Last-Write-Wins"),
    MANUAL("Ручное подтверждение")
}

enum class ImageGenBackend(val displayName: String, val defaultPath: String) {
    SD_WEBUI("SD WebUI", "/sdapi/v1/txt2img"),
    PC_AGENT("PC Agent", "/api/v1/generate"),
    OPENAI_IMAGES("OpenAI / Flux", "/v1/images/generations")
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
    val isGeneratedImage: Boolean = false
)

data class AttachedImage(
    val localPath: String,
    val displayName: String,
    val width: Int,
    val height: Int,
    val sizeKb: Long
)

data class GgufModelInfo(
    val id: String,
    val name: String,
    val fileName: String,
    val quant: String,
    val sizeLabel: String,
    val url: String,
    val expectedSha256: String = "",
    val isCustom: Boolean = false
)

data class LocalModelFile(
    val name: String,
    val uriString: String,
    val sizeBytes: Long
)

data class LocalVoiceModelFile(
    val name: String,
    val onnxUriString: String,
    val configUriString: String?,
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
    val updatedAt: Long = timestamp
)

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
    val targetBackend: TargetBackend = TargetBackend.PC_AGENT,
    val termuxEndpoint: String = "http://127.0.0.1:8080/v1/chat/completions",
    val pcHost: String = "192.168.1.100:8000",
    val pcAuthToken: String = "",
    val activeModelId: String = "qwen_2_5_3b",
    val activeModelName: String = "Qwen 2.5 3B",
    val modelsFolderUri: String? = null,
    val ttsEnabled: Boolean = true,
    val systemPrompt: String = "",
    val activePromptPresetId: String = "default",
    val voiceEngine: VoiceEngine = VoiceEngine.PIPER_ONNX,
    val voiceFolderUri: String? = null,
    val activeVoiceName: String = "Системный голос",
    val activeVoiceOnnxUri: String? = null,
    val activeVoiceConfigUri: String? = null,
    val voiceSpeechRate: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val piperSpeakerId: Int = 0,
    val memoryConflictMode: ConflictResolutionMode = ConflictResolutionMode.LAST_WRITE_WINS,
    val imageGenBackend: ImageGenBackend = ImageGenBackend.SD_WEBUI,
    val imageGenEndpoint: String = "http://192.168.1.100:7860/sdapi/v1/txt2img",
    val imageGenNegativePrompt: String = "blurry, low quality, distorted, watermark",
    val imageGenWidth: Int = 512,
    val imageGenHeight: Int = 512,
    val imageGenSteps: Int = 20,
    val imageGenApiKey: String = "",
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
    val sfxEnabled: Boolean = true
)

fun defaultJniThreads(): Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)

