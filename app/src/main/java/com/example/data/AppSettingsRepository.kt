package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.model.AppSettingsState
import com.example.model.ChatMessage
import com.example.model.GgufModelInfo
import com.example.model.MemoryEntry
import com.example.model.ShellMode
import com.example.model.TargetBackend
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
            systemPrompt = prefs.getString(KEY_SYSTEM_PROMPT, "") ?: ""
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
            .apply()
    }

    fun saveModelsFolderUri(uriString: String?) {
        prefs.edit().putString(KEY_MODELS_FOLDER_URI, uriString).apply()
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
                    isError = obj.optBoolean("isError", false)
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
                MemoryEntry(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    content = obj.getString("content"),
                    source = obj.optString("source", "Shell"),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis())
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
                }
            )
        }
        prefs.edit().putString(KEY_MEMORY_ENTRIES, arr.toString()).apply()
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
        private const val KEY_VERIFIED_HASHES = "verified_hashes_json"
        private const val KEY_CUSTOM_MODELS = "custom_models_json"
        private const val KEY_CHAT_HISTORY = "chat_history_json"
        private const val KEY_MEMORY_ENTRIES = "memory_entries_json"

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
