package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AppSettingsState
import com.example.model.ChatMessage
import com.example.model.ConflictResolutionMode
import com.example.model.DeviceRamHelper
import com.example.model.GgufModelInfo
import com.example.model.MemoryEntry
import com.example.model.ShellMode
import com.example.model.SttEngine
import com.example.model.SystemPromptPreset
import com.example.model.TargetBackend
import com.example.model.defaultJniThreads
import com.example.security.SecureTokenStore
import org.json.JSONArray
import org.json.JSONObject

class AppSettingsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val tokenStore = SecureTokenStore(appContext)

    init {
        // One-time migration: move legacy plaintext token into Android Keystore AES-GCM and wipe plaintext key
        tokenStore.migrateLegacyPlaintextIfNeeded(prefs, KEY_LEGACY_PC_AUTH_TOKEN)
        // Clean up removed Piper/ImageGen legacy keys silently
        val removedKeys = listOf(
            "voice_engine", "voice_folder_uri", "active_voice_name",
            "active_voice_onnx_uri", "active_voice_config_uri", "piper_speaker_id",
            "image_gen_backend", "image_gen_endpoint", "image_gen_negative",
            "image_gen_width", "image_gen_height", "image_gen_steps", "image_gen_api_key",
            "notification_capture_enabled"
        )
        if (removedKeys.any { prefs.contains(it) }) {
            prefs.edit().apply {
                removedKeys.forEach { remove(it) }
            }.apply()
        }
    }

    fun loadSettings(): AppSettingsState {
        val totalRamGb = DeviceRamHelper.getTotalRamGb(appContext)
        val ramDefaultCtx = DeviceRamHelper.defaultContextSizeForRam(totalRamGb)
        val recommendedFile = DeviceRamHelper.recommendedModelFileForRam(totalRamGb)
        val recommendedModel = DEFAULT_MODELS.firstOrNull {
            it.fileName.equals(recommendedFile, ignoreCase = true)
        } ?: DEFAULT_MODELS.first()

        val targetName = prefs.getString(KEY_TARGET_BACKEND, TargetBackend.LOCAL_JNI.name)
        val target = runCatching {
            TargetBackend.valueOf(targetName ?: TargetBackend.LOCAL_JNI.name)
        }.getOrDefault(TargetBackend.LOCAL_JNI)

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
            pcHost = prefs.getString(KEY_PC_HOST, "192.168.1.100:8765") ?: "192.168.1.100:8765",
            pcAuthToken = tokenStore.loadToken(),
            activeModelId = prefs.getString(KEY_ACTIVE_MODEL_ID, recommendedModel.id) ?: recommendedModel.id,
            activeModelName = prefs.getString(KEY_ACTIVE_MODEL_NAME, recommendedModel.name) ?: recommendedModel.name,
            modelsFolderUri = prefs.getString(KEY_MODELS_FOLDER_URI, null),
            ttsEnabled = prefs.getBoolean(KEY_TTS_ENABLED, true),
            systemPrompt = prefs.getString(
                KEY_SYSTEM_PROMPT,
                DEFAULT_PROMPT_PRESETS.first().prompt
            ) ?: DEFAULT_PROMPT_PRESETS.first().prompt,
            activePromptPresetId = prefs.getString(KEY_ACTIVE_PROMPT_PRESET_ID, "default") ?: "default",
            voiceSpeechRate = prefs.getFloat(KEY_VOICE_RATE, 1.0f),
            voicePitch = prefs.getFloat(KEY_VOICE_PITCH, 1.0f),
            memoryConflictMode = conflictMode,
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
            jniThreads = prefs.getInt(KEY_JNI_THREADS, defaultJniThreads()).coerceIn(1, 8),
            jniBatchSize = prefs.getInt(KEY_JNI_BATCH_SIZE, 512)
                .let { if (it in setOf(128, 256, 512)) it else 512 },
            jniContextSize = prefs.getInt(KEY_JNI_CONTEXT_SIZE, ramDefaultCtx)
                .let { if (it in setOf(1024, 2048, 3072, 4096)) it else ramDefaultCtx },
            jniKvCacheQ8 = prefs.getBoolean(KEY_JNI_KV_CACHE_Q8, true),
            jniEnableMmap = prefs.getBoolean(KEY_JNI_ENABLE_MMAP, true),
            sfxEnabled = prefs.getBoolean(KEY_SFX_ENABLED, true),
            smartRoutingEnabled = prefs.getBoolean(KEY_SMART_ROUTING_ENABLED, false),
            smartOffload27bEnabled = prefs.getBoolean(KEY_SMART_OFFLOAD_27B_ENABLED, false)
        )
    }

    fun saveSettings(state: AppSettingsState) {
        // Bearer token is stored ONLY in Android Keystore AES-256-GCM encrypted store
        tokenStore.saveToken(state.pcAuthToken)

        prefs.edit()
            .remove(KEY_LEGACY_PC_AUTH_TOKEN)
            .putString(KEY_TARGET_BACKEND, state.targetBackend.name)
            .putString(KEY_TERMUX_ENDPOINT, state.termuxEndpoint)
            .putString(KEY_PC_HOST, state.pcHost)
            .putString(KEY_ACTIVE_MODEL_ID, state.activeModelId)
            .putString(KEY_ACTIVE_MODEL_NAME, state.activeModelName)
            .putString(KEY_MODELS_FOLDER_URI, state.modelsFolderUri)
            .putBoolean(KEY_TTS_ENABLED, state.ttsEnabled)
            .putString(KEY_SYSTEM_PROMPT, state.systemPrompt)
            .putString(KEY_ACTIVE_PROMPT_PRESET_ID, state.activePromptPresetId)
            .putFloat(KEY_VOICE_RATE, state.voiceSpeechRate)
            .putFloat(KEY_VOICE_PITCH, state.voicePitch)
            .putString(KEY_CONFLICT_MODE, state.memoryConflictMode.name)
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
            .putBoolean(KEY_JNI_KV_CACHE_Q8, state.jniKvCacheQ8)
            .putBoolean(KEY_JNI_ENABLE_MMAP, state.jniEnableMmap)
            .putBoolean(KEY_SFX_ENABLED, state.sfxEnabled)
            .putBoolean(KEY_SMART_ROUTING_ENABLED, state.smartRoutingEnabled)
            .putBoolean(KEY_SMART_OFFLOAD_27B_ENABLED, state.smartOffload27bEnabled)
            .apply()
    }

    fun saveModelsFolderUri(uriString: String?) {
        prefs.edit().putString(KEY_MODELS_FOLDER_URI, uriString).apply()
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
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    url = obj.getString("url"),
                    expectedSha256 = obj.optString("expectedSha256", ""),
                    minRamGb = obj.optInt("minRamGb", 4),
                    defaultNCtx = obj.optInt("defaultNCtx", 2048),
                    license = obj.optString("license", "Проверить лицензию на странице модели"),
                    tested = obj.optBoolean("tested", false),
                    sourceRepo = obj.optString("sourceRepo", ""),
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
                    put("sizeBytes", m.sizeBytes)
                    put("url", m.url)
                    put("expectedSha256", m.expectedSha256)
                    put("minRamGb", m.minRamGb)
                    put("defaultNCtx", m.defaultNCtx)
                    put("license", m.license)
                    put("tested", m.tested)
                    put("sourceRepo", m.sourceRepo)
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
                    TargetBackend.valueOf(obj.optString("target", TargetBackend.LOCAL_JNI.name))
                }.getOrDefault(TargetBackend.LOCAL_JNI)
                ChatMessage(
                    id = obj.getString("id"),
                    role = obj.getString("role"),
                    content = obj.getString("content"),
                    mode = mode,
                    target = target,
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    isError = obj.optBoolean("isError", false),
                    imagePath = obj.optString("imagePath").takeIf { it.isNotBlank() }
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

    fun loadLastSyncTime(): Long = prefs.getLong(KEY_LAST_SYNC_TIME, 0L)

    fun saveLastSyncTime(timeMillis: Long) {
        prefs.edit().putLong(KEY_LAST_SYNC_TIME, timeMillis).apply()
    }

    fun isReadmeRagIndexed(): Boolean = prefs.getBoolean(KEY_README_RAG_INDEXED, false)

    fun markReadmeRagIndexed(indexed: Boolean) {
        prefs.edit().putBoolean(KEY_README_RAG_INDEXED, indexed).apply()
    }

    fun getReadmeRagHash(): String = prefs.getString(KEY_README_RAG_HASH, "").orEmpty()

    fun saveReadmeRagHash(hash: String) {
        prefs.edit().putString(KEY_README_RAG_HASH, hash).apply()
    }

    companion object {
        private const val PREFS_NAME = "sovereign_shell_prefs"
        private const val KEY_TARGET_BACKEND = "target_backend"
        private const val KEY_TERMUX_ENDPOINT = "termux_endpoint"
        private const val KEY_PC_HOST = "pc_host"
        private const val KEY_LEGACY_PC_AUTH_TOKEN = "pc_auth_token"
        private const val KEY_ACTIVE_MODEL_ID = "active_model_id"
        private const val KEY_ACTIVE_MODEL_NAME = "active_model_name"
        private const val KEY_MODELS_FOLDER_URI = "models_folder_uri"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_SYSTEM_PROMPT = "system_prompt"
        private const val KEY_ACTIVE_PROMPT_PRESET_ID = "active_prompt_preset_id"
        private const val KEY_CUSTOM_PROMPTS = "custom_prompts_json"
        private const val KEY_VOICE_RATE = "voice_rate"
        private const val KEY_VOICE_PITCH = "voice_pitch"
        private const val KEY_CONFLICT_MODE = "memory_conflict_mode"
        private const val KEY_LAST_SYNC_TIME = "memory_last_sync_time"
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
        private const val KEY_JNI_KV_CACHE_Q8 = "jni_kv_cache_q8"
        private const val KEY_JNI_ENABLE_MMAP = "jni_enable_mmap"
        private const val KEY_SFX_ENABLED = "sfx_enabled"
        private const val KEY_SMART_ROUTING_ENABLED = "smart_routing_enabled"
        private const val KEY_SMART_OFFLOAD_27B_ENABLED = "smart_offload_27b_enabled"
        private const val KEY_VERIFIED_HASHES = "verified_hashes_json"
        private const val KEY_CUSTOM_MODELS = "custom_models_json"
        private const val KEY_CHAT_HISTORY = "chat_history_json"
        private const val KEY_MEMORY_ENTRIES = "memory_entries_json"
        private const val KEY_README_RAG_INDEXED = "readme_rag_indexed_once"
        private const val KEY_README_RAG_HASH = "readme_rag_sha256"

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

        /**
         * Official GGUF catalog with exact SHA256 hashes and byte sizes from Hugging Face LFS metadata
         * (models_catalog_android.json, 19.12.2026).
         */
        val DEFAULT_MODELS = listOf(
            GgufModelInfo(
                id = "qwen2.5-0.5b-instruct-q4_k_m",
                name = "Qwen 2.5 0.5B Instruct",
                fileName = "qwen2.5-0.5b-instruct-q4_k_m.gguf",
                quant = "Q4_K_M",
                sizeLabel = "469 МБ",
                sizeBytes = 491400032L,
                url = "https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/qwen2.5-0.5b-instruct-q4_k_m.gguf",
                expectedSha256 = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db",
                minRamGb = 2,
                defaultNCtx = 2048,
                license = "Apache-2.0",
                tested = false,
                sourceRepo = "Qwen/Qwen2.5-0.5B-Instruct-GGUF"
            ),
            GgufModelInfo(
                id = "gemma-3-1b-it-q4_k_m",
                name = "Gemma 3 1B Instruct",
                fileName = "gemma-3-1b-it-Q4_K_M.gguf",
                quant = "Q4_K_M",
                sizeLabel = "769 МБ",
                sizeBytes = 806058272L,
                url = "https://huggingface.co/unsloth/gemma-3-1b-it-GGUF/resolve/main/gemma-3-1b-it-Q4_K_M.gguf",
                expectedSha256 = "8270790f3ab69fdfe860b7b64008d9a19986d8df7e407bb018184caa08798ebd",
                minRamGb = 3,
                defaultNCtx = 2048,
                license = "Gemma Terms of Use",
                tested = false,
                sourceRepo = "unsloth/gemma-3-1b-it-GGUF"
            ),
            GgufModelInfo(
                id = "qwen2.5-1.5b-instruct-q4_k_m",
                name = "Qwen 2.5 1.5B Instruct",
                fileName = "qwen2.5-1.5b-instruct-q4_k_m.gguf",
                quant = "Q4_K_M",
                sizeLabel = "1.04 ГБ",
                sizeBytes = 1117320736L,
                url = "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
                expectedSha256 = "6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e",
                minRamGb = 3,
                defaultNCtx = 2048,
                license = "Apache-2.0",
                tested = false,
                sourceRepo = "Qwen/Qwen2.5-1.5B-Instruct-GGUF"
            ),
            GgufModelInfo(
                id = "gemma-2-2b-it-q4_k_m",
                name = "Gemma 2 2B Instruct",
                fileName = "gemma-2-2b-it-Q4_K_M.gguf",
                quant = "Q4_K_M",
                sizeLabel = "1.59 ГБ",
                sizeBytes = 1708582752L,
                url = "https://huggingface.co/bartowski/gemma-2-2b-it-GGUF/resolve/main/gemma-2-2b-it-Q4_K_M.gguf",
                expectedSha256 = "e0aee85060f168f0f2d8473d7ea41ce2f3230c1bc1374847505ea599288a7787",
                minRamGb = 4,
                defaultNCtx = 2048,
                license = "Gemma Terms of Use",
                tested = false,
                sourceRepo = "bartowski/gemma-2-2b-it-GGUF"
            ),
            GgufModelInfo(
                id = "qwen3-1.7b-q8_0",
                name = "Qwen 3 1.7B",
                fileName = "Qwen3-1.7B-Q8_0.gguf",
                quant = "Q8_0",
                sizeLabel = "1.71 ГБ",
                sizeBytes = 1834426016L,
                url = "https://huggingface.co/Qwen/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q8_0.gguf",
                expectedSha256 = "061b54daade076b5d3362dac252678d17da8c68f07560be70818cace6590cb1a",
                minRamGb = 4,
                defaultNCtx = 2048,
                license = "Apache-2.0",
                tested = false,
                sourceRepo = "Qwen/Qwen3-1.7B-GGUF"
            ),
            GgufModelInfo(
                id = "qwen2.5-3b-instruct-q4_k_m",
                name = "Qwen 2.5 3B Instruct",
                fileName = "qwen2.5-3b-instruct-q4_k_m.gguf",
                quant = "Q4_K_M",
                sizeLabel = "1.96 ГБ",
                sizeBytes = 2104932768L,
                url = "https://huggingface.co/Qwen/Qwen2.5-3B-Instruct-GGUF/resolve/main/qwen2.5-3b-instruct-q4_k_m.gguf",
                expectedSha256 = "626b4a6678b86442240e33df819e00132d3ba7dddfe1cdc4fbb18e0a9615c62d",
                minRamGb = 4,
                defaultNCtx = 2048,
                license = "Qwen Research License (проверить на странице модели)",
                tested = true,
                sourceRepo = "Qwen/Qwen2.5-3B-Instruct-GGUF"
            ),
            GgufModelInfo(
                id = "qwen3-4b-q4_k_m",
                name = "Qwen 3 4B",
                fileName = "Qwen3-4B-Q4_K_M.gguf",
                quant = "Q4_K_M",
                sizeLabel = "2.33 ГБ",
                sizeBytes = 2497280256L,
                url = "https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf",
                expectedSha256 = "7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5",
                minRamGb = 6,
                defaultNCtx = 3072,
                license = "Apache-2.0",
                tested = false,
                sourceRepo = "Qwen/Qwen3-4B-GGUF"
            ),
            GgufModelInfo(
                id = "gemma-3-4b-it-q4_k_m",
                name = "Gemma 3 4B Instruct",
                fileName = "gemma-3-4b-it-Q4_K_M.gguf",
                quant = "Q4_K_M",
                sizeLabel = "2.32 ГБ",
                sizeBytes = 2489894016L,
                url = "https://huggingface.co/unsloth/gemma-3-4b-it-GGUF/resolve/main/gemma-3-4b-it-Q4_K_M.gguf",
                expectedSha256 = "04a43a22e8d2003deda5acc262f68ec1005fa76c735a9962a8c77042a74a7d19",
                minRamGb = 6,
                defaultNCtx = 3072,
                license = "Gemma Terms of Use",
                tested = true,
                sourceRepo = "unsloth/gemma-3-4b-it-GGUF"
            )
        )
    }
}
