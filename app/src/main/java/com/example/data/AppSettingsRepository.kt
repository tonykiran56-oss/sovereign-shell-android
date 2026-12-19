package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AppSettingsState
import com.example.model.ChatMessage
import com.example.model.ConflictResolutionMode
import com.example.model.GgufModelInfo
import com.example.model.ImageGenBackend
import com.example.model.MemoryEntry
import com.example.model.ShellMode
import com.example.model.SttEngine
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.model.VoiceEngine
import org.json.JSONArray
import org.json.JSONObject

class AppSettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettingsState {
        val targetName = prefs.getString(KEY_TARGET_BACKEND, TargetBackend.PC_AGENT.name)
        val target = runCatching {
            TargetBackend.valueOf(targetName ?: TargetBackend.PC_AGENT.name)
        }.getOrDefault(TargetBackend.PC_AGENT)

        val voiceEngineName = prefs.getString(KEY_VOICE_ENGINE, VoiceEngine.PIPER_ONNX.name)
        val voiceEngine = runCatching {
            VoiceEngine.valueOf(voiceEngineName ?: VoiceEngine.PIPER_ONNX.name)
        }.getOrDefault(VoiceEngine.PIPER_ONNX)

        val conflictName = prefs.getString(
            KEY_CONFLICT_MODE,
            ConflictResolutionMode.LAST_WRITE_WINS.name
        )
        val conflictMode = runCatching {
            ConflictResolutionMode.valueOf(conflictName ?: ConflictResolutionMode.LAST_WRITE_WINS.name)
        }.getOrDefault(ConflictResolutionMode.LAST_WRITE_WINS)

        return AppSettingsState(
            targetBackend = target,
            termuxEndpoint = prefs.getString(
                KEY_TERMUX_ENDPOINT,
                "http://127.0.0.1:8080/v1/chat/completions"
            ) ?: "http://127.0.0.1:8080/v1/chat/completions",
            pcHost = prefs.getString(KEY_PC_HOST, "192.168.1.100:8000") ?: "192.168.1.100:8000",
            pcAuthToken = prefs.getString(KEY_PC_AUTH_TOKEN, "") ?: "",
            activeModelId = prefs.getString(KEY_ACTIVE_MODEL_ID, "qwen_2_5_3b") ?: "qwen_2_5_3b",
            activeModelName = prefs.getString(KEY_ACTIVE_MODEL_NAME, "Qwen 2.5 3B") ?: "Qwen 2.5 3B",
            modelsFolderUri = prefs.getString(KEY_MODELS_FOLDER_URI, null),
            ttsEnabled = prefs.getBoolean(KEY_TTS_ENABLED, true),
            systemPrompt = prefs.getString(
                KEY_SYSTEM_PROMPT,
                DEFAULT_PROMPT_PRESETS.first().prompt
            ) ?: DEFAULT_PROMPT_PRESETS.first().prompt,
            activePromptPresetId = prefs.getString(KEY_ACTIVE_PROMPT_PRESET_ID, "default") ?: "default",
            voiceEngine = voiceEngine,
            voiceFolderUri = prefs.getString(KEY_VOICE_FOLDER_URI, null),
            activeVoiceName = prefs.getString(KEY_ACTIVE_VOICE_NAME, "Системный голос") ?: "Системный голос",
            activeVoiceOnnxUri = prefs.getString(KEY_ACTIVE_VOICE_ONNX_URI, null),
            activeVoiceConfigUri = prefs.getString(KEY_ACTIVE_VOICE_CONFIG_URI, null),
            voiceSpeechRate = prefs.getFloat(KEY_VOICE_RATE, 1.0f),
            voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.0f),
            piperSpeakerId = prefs.getInt(KEY_PIPER_SPEAKER_ID, 0),
            memoryConflictMode = conflictMode,
            imageGenBackend = runCatching {
                ImageGenBackend.valueOf(
                    prefs.getString(KEY_IMAGE_GEN_BACKEND, ImageGenBackend.SD_WEBUI.name)
                        ?: ImageGenBackend.SD_WEBUI.name
                )
            }.getOrDefault(ImageGenBackend.SD_WEBUI),
            imageGenEndpoint = prefs.getString(
                KEY_IMAGE_GEN_ENDPOINT,
                "http://192.168.1.100:7860/sdapi/v1/txt2img"
            ) ?: "http://192.168.1.100:7860/sdapi/v1/txt2img",
            imageGenNegativePrompt = prefs.getString(
                KEY_IMAGE_GEN_NEGATIVE,
                "blurry, low quality, distorted, watermark"
            ) ?: "blurry, low quality, distorted, watermark",
            imageGenWidth = prefs.getInt(KEY_IMAGE_GEN_WIDTH, 512),
            imageGenHeight = prefs.getInt(KEY_IMAGE_GEN_HEIGHT, 512),
            imageGenSteps = prefs.getInt(KEY_IMAGE_GEN_STEPS, 20),
            imageGenApiKey = prefs.getString(KEY_IMAGE_GEN_API_KEY, "") ?: "",
            injectMemoryContext = prefs.getBoolean(KEY_INJECT_MEMORY_CONTEXT, true),
            agentsMdEnabled = prefs.getBoolean(KEY_AGENTS_MD_ENABLED, true),
            agentsMdFileName = prefs.getString(KEY_AGENTS_MD_FILE_NAME, "") ?: "",
            agentsMdContent = prefs.getString(KEY_AGENTS_MD_CONTENT, "") ?: "",
            sttEngine = runCatching {
                SttEngine.valueOf(
                    prefs.getString(KEY_STT_ENGINE, SttEngine.ANDROID_SPEECH.name)
                        ?: SttEngine.ANDROID_SPEECH.name
                )
            }.getOrDefault(SttEngine.ANDROID_SPEECH),
            voskFolderUri = prefs.getString(KEY_VOSK_FOLDER_URI, null),
            voskModelName = prefs.getString(KEY_VOSK_MODEL_NAME, "Не выбрана") ?: "Не выбрана",
            jniThreads = prefs.getInt(KEY_JNI_THREADS, com.example.model.defaultJniThreads())
                .coerceIn(1, 8),
            jniBatchSize = prefs.getInt(KEY_JNI_BATCH_SIZE, 512)
                .let { if (it in setOf(128, 256, 512)) it else 512 },
            jniContextSize = prefs.getInt(KEY_JNI_CONTEXT_SIZE, 2048)
                .let { if (it in setOf(2048, 3072, 4096)) it else 2048 },
            sfxEnabled = prefs.getBoolean(KEY_SFX_ENABLED, true)
        )
    }

    fun saveSettings(state: AppSettingsState) {
        prefs.edit()
            .putString(KEY_TARGET_BACKEND, state.targetBackend.name)
            .putString(KEY_TERMUX_ENDPOINT, state.termuxEndpoint)
            .putString(KEY_PC_HOST, state.pcHost)
            .putString(KEY_PC_AUTH_TOKEN, state.pcAuthToken)
            .putString(KEY_ACTIVE_MODEL_ID, state.activeModelId)
            .putString(KEY_ACTIVE_MODEL_NAME, state.activeModelName)
            .putString(KEY_MODELS_FOLDER_URI, state.modelsFolderUri)
            .putBoolean(KEY_TTS_ENABLED, state.ttsEnabled)
            .putString(KEY_SYSTEM_PROMPT, state.systemPrompt)
            .putString(KEY_ACTIVE_PROMPT_PRESET_ID, state.activePromptPresetId)
            .putString(KEY_VOICE_ENGINE, state.voiceEngine.name)
            .putString(KEY_VOICE_FOLDER_URI, state.voiceFolderUri)
            .putString(KEY_ACTIVE_VOICE_NAME, state.activeVoiceName)
            .putString(KEY_ACTIVE_VOICE_ONNX_URI, state.activeVoiceOnnxUri)
            .putString(KEY_ACTIVE_VOICE_CONFIG_URI, state.activeVoiceConfigUri)
            .putFloat(KEY_VOICE_RATE, state.voiceSpeechRate)
            .putFloat(KEY_VOICE_PITCH, state.voicePitch)
            .putInt(KEY_PIPER_SPEAKER_ID, state.piperSpeakerId)
            .putString(KEY_CONFLICT_MODE, state.memoryConflictMode.name)
            .putString(KEY_IMAGE_GEN_BACKEND, state.imageGenBackend.name)
            .putString(KEY_IMAGE_GEN_ENDPOINT, state.imageGenEndpoint)
            .putString(KEY_IMAGE_GEN_NEGATIVE, state.imageGenNegativePrompt)
            .putInt(KEY_IMAGE_GEN_WIDTH, state.imageGenWidth)
            .putInt(KEY_IMAGE_GEN_HEIGHT, state.imageGenHeight)
            .putInt(KEY_IMAGE_GEN_STEPS, state.imageGenSteps)
            .putString(KEY_IMAGE_GEN_API_KEY, state.imageGenApiKey)
            .putBoolean(KEY_INJECT_MEMORY_CONTEXT, state.injectMemoryContext)
            .putBoolean(KEY_AGENTS_MD_ENABLED, state.agentsMdEnabled)
            .putString(KEY_AGENTS_MD_FILE_NAME, state.agentsMdFileName)
            .putString(KEY_AGENTS_MD_CONTENT, state.agentsMdContent)
            .putString(KEY_STT_ENGINE, state.sttEngine.name)
            .putString(KEY_VOSK_FOLDER_URI, state.voskFolderUri)
            .putString(KEY_VOSK_MODEL_NAME, state.voskModelName)
            .putInt(KEY_JNI_THREADS, state.jniThreads.coerceIn(1, 8))
            .putInt(KEY_JNI_BATCH_SIZE, state.jniBatchSize)
            .putInt(KEY_JNI_CONTEXT_SIZE, state.jniContextSize)
            .putBoolean(KEY_SFX_ENABLED, state.sfxEnabled)
            .apply()
    }

    fun saveModelsFolderUri(uriString: String?) {
        prefs.edit().putString(KEY_MODELS_FOLDER_URI, uriString).apply()
    }

    fun saveVoiceFolderUri(uriString: String?) {
        prefs.edit().putString(KEY_VOICE_FOLDER_URI, uriString).apply()
    }

    fun loadCustomPromptPresets(): List<SystemPromptPreset> {
        val raw = prefs.getString(KEY_CUSTOM_PROMPTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                SystemPromptPreset(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    prompt = obj.getString("prompt"),
                    isCustom = true
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomPromptPresets(presets: List<SystemPromptPreset>) {
        val arr = JSONArray()
        presets.filter { it.isCustom }.forEach { preset ->
            arr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("prompt", preset.prompt)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_PROMPTS, arr.toString()).apply()
    }

    fun loadVerifiedHashes(): Map<String, String> {
        val raw = prefs.getString(KEY_VERIFIED_HASHES, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, obj.optString(key, ""))
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun saveVerifiedHash(modelId: String, sha256: String) {
        val current = loadVerifiedHashes().toMutableMap()
        current[modelId] = sha256
        val obj = JSONObject()
        current.forEach { (k, v) -> obj.put(k, v) }
        prefs.edit().putString(KEY_VERIFIED_HASHES, obj.toString()).apply()
    }

    fun loadCustomModels(): List<GgufModelInfo> {
        val raw = prefs.getString(KEY_CUSTOM_MODELS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                GgufModelInfo(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    fileName = obj.getString("fileName"),
                    quant = obj.optString("quant", "GGUF"),
                    sizeLabel = obj.optString("sizeLabel", "Custom"),
                    url = obj.getString("url"),
                    expectedSha256 = obj.optString("expectedSha256", ""),
                    isCustom = true
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomModels(models: List<GgufModelInfo>) {
        val arr = JSONArray()
        models.filter { it.isCustom }.forEach { m ->
            arr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("name", m.name)
                    put("fileName", m.fileName)
                    put("quant", m.quant)
                    put("sizeLabel", m.sizeLabel)
                    put("url", m.url)
                    put("expectedSha256", m.expectedSha256)
                }
            )
        }
        prefs.edit().putString(KEY_CUSTOM_MODELS, arr.toString()).apply()
    }

    fun loadChatHistory(): List<ChatMessage> {
        val raw = prefs.getString(KEY_CHAT_HISTORY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                val mode = runCatching {
                    ShellMode.valueOf(obj.optString("mode", ShellMode.CHAT.name))
                }.getOrDefault(ShellMode.CHAT)
                val target = runCatching {
                    TargetBackend.valueOf(obj.optString("target", TargetBackend.TERMUX.name))
                }.getOrDefault(TargetBackend.TERMUX)
                ChatMessage(
                    id = obj.getString("id"),
                    role = obj.getString("role"),
                    content = obj.getString("content"),
                    mode = mode,
                    target = target,
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    isError = obj.optBoolean("isError", false),
                    imagePath = obj.optString("imagePath").takeIf { it.isNotBlank() },
                    isGeneratedImage = obj.optBoolean("isGeneratedImage", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveChatHistory(messages: List<ChatMessage>) {
        val arr = JSONArray()
        messages.takeLast(100).forEach { msg ->
            arr.put(
                JSONObject().apply {
                    put("id", msg.id)
                    put("role", msg.role)
                    put("content", msg.content)
                    put("mode", msg.mode.name)
                    put("target", msg.target.name)
                    put("timestamp", msg.timestamp)
                    put("isError", msg.isError)
                    if (!msg.imagePath.isNullOrBlank()) {
                        put("imagePath", msg.imagePath)
                    }
                    put("isGeneratedImage", msg.isGeneratedImage)
                }
            )
        }
        prefs.edit().putString(KEY_CHAT_HISTORY, arr.toString()).apply()
    }

    fun loadMemoryEntries(): List<MemoryEntry> {
        val raw = prefs.getString(KEY_MEMORY_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx ->
                val obj = arr.getJSONObject(idx)
                val ts = obj.optLong("timestamp", System.currentTimeMillis())
                MemoryEntry(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    content = obj.getString("content"),
                    source = obj.optString("source", "Shell"),
                    timestamp = ts,
                    updatedAt = obj.optLong("updatedAt", ts)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveMemoryEntries(entries: List<MemoryEntry>) {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("title", entry.title)
                    put("content", entry.content)
                    put("source", entry.source)
                    put("timestamp", entry.timestamp)
                    put("updatedAt", entry.updatedAt)
                }
            )
        }
        prefs.edit().putString(KEY_MEMORY_ENTRIES, arr.toString()).apply()
    }

    fun loadLastSyncTime(): Long = prefs.getLong(KEY_LAST_SYNC_TIME, 0L)

    fun saveLastSyncTime(timeMillis: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC_TIME, timeMillis).apply()
    }

    companion object {
        private const val PREFS_NAME = "sovereign_shell_prefs"
        private const val KEY_TARGET_BACKEND = "target_backend"
        private const val KEY_TERMUX_ENDPOINT = "termux_endpoint"
        private const val KEY_PC_HOST = "pc_host"
        private const val KEY_PC_AUTH_TOKEN = "pc_auth_token"
        private const val KEY_ACTIVE_MODEL_ID = "active_model_id"
        private const val KEY_ACTIVE_MODEL_NAME = "active_model_name"
        private const val KEY_MODELS_FOLDER_URI = "models_folder_uri"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val KEY_ACTIVE_PROMPT_PRESET_ID = "active_prompt_preset_id"
        private const val KEY_CUSTOM_PROMPTS = "custom_prompts_json"
        private const val KEY_VOICE_ENGINE = "voice_engine"
        private const val KEY_VOICE_FOLDER_URI = "voice_folder_uri"
        private const val KEY_ACTIVE_VOICE_NAME = "active_voice_name"
        private const val KEY_ACTIVE_VOICE_ONNX_URI = "active_voice_onnx_uri"
        private const val KEY_ACTIVE_VOICE_CONFIG_URI = "active_voice_config_uri"
        private const val KEY_VOICE_RATE = "voice_rate"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_PIPER_SPEAKER_ID = "piper_speaker_id"
        private const val KEY_CONFLICT_MODE = "memory_conflict_mode"
        private const val KEY_LAST_SYNC_TIME = "memory_last_sync_time"
        private const val KEY_IMAGE_GEN_BACKEND = "image_gen_backend"
        private const val KEY_IMAGE_GEN_ENDPOINT = "image_gen_endpoint"
        private const val KEY_IMAGE_GEN_NEGATIVE = "image_gen_negative"
        private const val KEY_IMAGE_GEN_WIDTH = "image_gen_width"
        private const val KEY_IMAGE_GEN_HEIGHT = "image_gen_height"
        private const val KEY_IMAGE_GEN_STEPS = "image_gen_steps"
        private const val KEY_IMAGE_GEN_API_KEY = "image_gen_api_key"
        private const val KEY_INJECT_MEMORY_CONTEXT = "inject_memory_context"
        private const val KEY_AGENTS_MD_ENABLED = "agents_md_enabled"
        private const val KEY_AGENTS_MD_FILE_NAME = "agents_md_file_name"
        private const val KEY_AGENTS_MD_CONTENT = "agents_md_content"
        private const val KEY_STT_ENGINE = "stt_engine"
        private const val KEY_VOSK_FOLDER_URI = "vosk_folder_uri"
        private const val KEY_VOSK_MODEL_NAME = "vosk_model_name"
        private const val KEY_JNI_THREADS = "jni_threads"
        private const val KEY_JNI_BATCH_SIZE = "jni_batch_size"
        private const val KEY_JNI_CONTEXT_SIZE = "jni_context_size"
        private const val KEY_SFX_ENABLED = "sfx_enabled"
        private const val KEY_VERIFIED_HASHES = "verified_hashes_json"
        private const val KEY_CUSTOM_MODELS = "custom_models_json"
        private const val KEY_CHAT_HISTORY = "chat_history_json"
        private const val KEY_MEMORY_ENTRIES = "memory_entries_json"

        val DEFAULT_PROMPT_PRESETS = listOf(
            SystemPromptPreset(
                id = "default",
                name = "Sovereign Default",
                prompt = "Ты — Sovereign Shell, точный и лаконичный локальный AI-ассистент. Отвечай по существу."
            ),
            SystemPromptPreset(
                id = "coder",
                name = "Code Architect",
                prompt = "Ты — опытный инженер. Давай чистый, рабочий код и краткие технические пояснения без лишней воды."
            ),
            SystemPromptPreset(
                id = "ops",
                name = "Termux / Linux Ops",
                prompt = "Ты — системный администратор Linux/Termux. Предлагай точные команды оболочки, проверку логов и безопасные решения."
            ),
            SystemPromptPreset(
                id = "concise",
                name = "Краткий режим",
                prompt = "Отвечай максимально сжато: 1–3 предложения или маркированный список ключевых фактов."
            )
        )

        val DEFAULT_MODELS = listOf(
            GgufModelInfo(
                id = "qwen_2_5_3b",
                name = "Qwen 2.5 3B Instruct",
                fileName = "qwen2.5-3b-instruct-q4_k_m.gguf",
                quant = "Q4_K_M",
                sizeLabel = "2.10 GB",
                url = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf"
            ),
            GgufModelInfo(
                id = "qwen_2_5_1_5b",
                name = "Qwen 2.5 1.5B Instruct",
                fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
                quant = "Q4_K_M",
                sizeLabel = "1.12 GB",
                url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf"
            ),
            GgufModelInfo(
                id = "qwen_2_5_0_5b",
                name = "Qwen 2.5 0.5B Instruct",
                fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
                quant = "Q4_K_M",
                sizeLabel = "491 MB",
                url = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf"
            ),
            GgufModelInfo(
                id = "llama_3_2_3b",
                name = "Llama 3.2 3B Instruct",
                fileName = "Llama-3.2-3B-Instruct-Q4_K_M.gguf",
                quant = "Q4_K_M",
                sizeLabel = "2.02 GB",
                url = "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf"
            ),
            GgufModelInfo(
                id = "gemma_2_2b",
                name = "Gemma 2 2B Instruct",
                fileName = "gemma-2-2b-it-Q4_K_M.gguf",
                quant = "Q4_K_M",
                sizeLabel = "1.71 GB",
                url = "https://huggingface.co/bartowski/gemma-2-2b-it-GGUF/resolve/main/gemma-2-2b-it-Q4_K_M.gguf"
            )
        )
    }
}
