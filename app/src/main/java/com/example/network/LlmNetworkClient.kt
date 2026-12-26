package com.example.network

import android.util.Base64
import com.example.model.ChatMessage
import com.example.model.MemoryEntry
import com.example.model.ShellMode
import com.example.model.TargetBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class PcFileParseResult(
    val text: String,
    val source: String,
    val fileName: String,
    val truncated: Boolean = false
)

data class PcCommandResponse(
    val text: String,
    val badge: String = "PC AGENT",
    val isStdout: Boolean = false
)

data class PcHealthInfo(
    val reachable: Boolean,
    val httpCode: Int,
    val agentVersion: String? = null,
    val protocolVersion: String? = null,
    val supportsWhitelist: Boolean = false
)

class LlmNetworkClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()

    // Dedicated timeout for heavy PC Agent / Smart Offload 27B responses (up to 60s)
    private val pcOffloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val pingClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var activeStreamCall: Call? = null

    fun cancelActiveStream() {
        activeStreamCall?.cancel()
        activeStreamCall = null
    }

    suspend fun sendTermuxChat(
        endpointUrl: String,
        userContent: String,
        mode: ShellMode,
        systemPrompt: String,
        agentsMdRules: String = "",
        memoryFacts: List<MemoryEntry> = emptyList(),
        recentHistory: List<ChatMessage> = emptyList(),
        imageBase64Jpeg: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = endpointUrl.trim().ifBlank { "http://127.0.0.1:8080/v1/chat/completions" }
            val messagesArray = JSONArray()

            val effectiveSystem = buildEffectiveSystemPrompt(
                basePrompt = systemPrompt,
                mode = mode,
                memoryFacts = memoryFacts,
                agentsMdRules = agentsMdRules
            )

            if (effectiveSystem.isNotBlank()) {
                messagesArray.put(
                    JSONObject().apply {
                        put("role", "system")
                        put("content", effectiveSystem)
                    }
                )
            }

            // Strictly alternate user/assistant/user/assistant so Gemma 3 Jinja templates never throw
            sanitizeAlternatingHistory(recentHistory, maxTurns = 8).forEach { (role, content) ->
                messagesArray.put(
                    JSONObject().apply {
                        put("role", role)
                        put("content", content.take(1200))
                    }
                )
            }

            val userMsgObj = JSONObject().apply {
                put("role", "user")
                if (!imageBase64Jpeg.isNullOrBlank()) {
                    val contentArr = JSONArray().apply {
                        put(
                            JSONObject().apply {
                                put("type", "text")
                                put(
                                    "text",
                                    userContent.ifBlank { "Подробно опиши и проанализируй это изображение." }
                                )
                            }
                        )
                        put(
                            JSONObject().apply {
                                put("type", "image_url")
                                put(
                                    "image_url",
                                    JSONObject().put("url", "data:image/jpeg;base64,$imageBase64Jpeg")
                                )
                            }
                        )
                    }
                    put("content", contentArr)
                } else {
                    put("content", userContent)
                }
            }
            messagesArray.put(userMsgObj)

            val payload = JSONObject().apply {
                put("model", "local")
                put("messages", messagesArray)
                put("temperature", if (mode == ShellMode.CODE) 0.25 else 0.7)
            }

            val request = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .header("Accept", "application/json")
                .build()

            client.newCall(request).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = extractErrorMessage(bodyString)
                        ?: "HTTP ${response.code} ${response.message}"
                    val visionHint = if (!imageBase64Jpeg.isNullOrBlank() && response.code in listOf(400, 415, 422)) {
                        "\nПодсказка: для Vision запустите llama-server в Termux с флагом --mmproj <mmproj.gguf>."
                    } else ""
                    throw IllegalStateException("Termux LLM error: $errMsg$visionHint")
                }
                parseOpenAiResponse(bodyString)
            }
        }
    }

    /**
     * Streams tokens from an OpenAI-compatible Termux llama-server using SSE ("stream": true).
     * Falls back cleanly to single JSON extraction if the server ignores stream mode.
     */
    fun sendTermuxChatStream(
        endpointUrl: String,
        userContent: String,
        mode: ShellMode,
        systemPrompt: String,
        agentsMdRules: String = "",
        memoryFacts: List<MemoryEntry> = emptyList(),
        recentHistory: List<ChatMessage> = emptyList(),
        imageBase64Jpeg: String? = null
    ): Flow<String> = flow {
        val url = endpointUrl.trim().ifBlank { "http://127.0.0.1:8080/v1/chat/completions" }
        val messagesArray = JSONArray()

        val effectiveSystem = buildEffectiveSystemPrompt(
            basePrompt = systemPrompt,
            mode = mode,
            memoryFacts = memoryFacts,
            agentsMdRules = agentsMdRules
        )
        if (effectiveSystem.isNotBlank()) {
            messagesArray.put(
                JSONObject().apply {
                    put("role", "system")
                    put("content", effectiveSystem)
                }
            )
        }

        sanitizeAlternatingHistory(recentHistory, maxTurns = 8).forEach { (role, content) ->
            messagesArray.put(
                JSONObject().apply {
                    put("role", role)
                    put("content", content.take(1200))
                }
            )
        }

        val userMsgObj = JSONObject().apply {
            put("role", "user")
            if (!imageBase64Jpeg.isNullOrBlank()) {
                val contentArr = JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("type", "text")
                            put(
                                "text",
                                userContent.ifBlank { "Подробно опиши и проанализируй это изображение." }
                            )
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("type", "image_url")
                            put(
                                "image_url",
                                JSONObject().put("url", "data:image/jpeg;base64,$imageBase64Jpeg")
                            )
                        }
                    )
                }
                put("content", contentArr)
            } else {
                put("content", userContent)
            }
        }
        messagesArray.put(userMsgObj)

        val payload = JSONObject().apply {
            put("model", "local")
            put("messages", messagesArray)
            put("temperature", if (mode == ShellMode.CODE) 0.25 else 0.7)
            put("stream", true)
        }

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Accept", "text/event-stream, application/json")
            .build()

        val call = client.newCall(request)
        activeStreamCall = call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val bodyString = response.body?.string().orEmpty()
                    val errMsg = extractErrorMessage(bodyString)
                        ?: "HTTP ${response.code} ${response.message}"
                    val visionHint = if (!imageBase64Jpeg.isNullOrBlank() && response.code in listOf(400, 415, 422)) {
                        "\nПодсказка: для Vision запустите llama-server в Termux с флагом --mmproj <mmproj.gguf>."
                    } else ""
                    throw IllegalStateException("Termux LLM error: $errMsg$visionHint")
                }

                val contentType = response.header("Content-Type").orEmpty()
                val body = response.body ?: throw IllegalStateException("Пустой ответ от Termux")

                if (contentType.contains("text/event-stream", ignoreCase = true)) {
                    body.charStream().buffered().useLines { lines ->
                        for (rawLine in lines) {
                            val line = rawLine.trim()
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]" || data.isEmpty()) break
                            val delta = runCatching {
                                val obj = JSONObject(data)
                                val choices = obj.optJSONArray("choices")
                                if (choices != null && choices.length() > 0) {
                                    val first = choices.getJSONObject(0)
                                    val deltaObj = first.optJSONObject("delta")
                                    deltaObj?.optString("content", "")
                                        ?.takeIf { it.isNotEmpty() }
                                        ?: first.optJSONObject("message")?.optString("content", "")
                                } else {
                                    null
                                }
                            }.getOrNull()
                            if (!delta.isNullOrEmpty()) {
                                emit(delta)
                            }
                        }
                    }
                } else {
                    val fullBody = body.string()
                    val trimmed = fullBody.trim()
                    if (trimmed.startsWith("data:")) {
                        for (rawLine in trimmed.lineSequence()) {
                            val line = rawLine.trim()
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]" || data.isEmpty()) break
                            val delta = runCatching {
                                val choices = JSONObject(data).optJSONArray("choices")
                                choices?.optJSONObject(0)
                                    ?.optJSONObject("delta")
                                    ?.optString("content", "")
                            }.getOrNull()
                            if (!delta.isNullOrEmpty()) {
                                emit(delta)
                            }
                        }
                    } else {
                        emit(parseOpenAiResponse(fullBody))
                    }
                }
            }
        } finally {
            if (activeStreamCall === call) {
                activeStreamCall = null
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun sendPcCommand(
        pcHost: String,
        command: String,
        authToken: String,
        extraArgs: JSONObject? = null
    ): Result<String> = sendPcCommandStructured(pcHost, command, authToken, extraArgs).map { it.text }

    /**
     * Two-way PC Agent dispatch (v10.8): reads `reply_text`, `reply`, `stdout`/`stderr`
     * and annotates provenance badge (`PC AGENT • 27B` or `PC STDOUT`).
     */
    suspend fun sendPcCommandStructured(
        pcHost: String,
        command: String,
        authToken: String,
        extraArgs: JSONObject? = null
    ): Result<PcCommandResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val is27bOffload = extraArgs?.optString("route") == "offload_27b" ||
                extraArgs?.optString("model_hint")?.contains("27b", ignoreCase = true) == true
            val url = buildPcCommandUrl(pcHost)
            val payload = JSONObject().apply {
                put("command", command)
                put("args", extraArgs ?: JSONObject())
            }

            val builder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .header("Accept", "application/json, text/event-stream")

            if (authToken.isNotBlank()) {
                builder.header("Authorization", "Bearer ${authToken.trim()}")
            }

            pcOffloadClient.newCall(builder.build()).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = extractErrorMessage(bodyString)
                        ?: "HTTP ${response.code} ${response.message}"
                    throw IllegalStateException("PC Agent error: $errMsg")
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.contains("text/event-stream", ignoreCase = true) ||
                    bodyString.trimStart().startsWith("data:")
                ) {
                    val collected = extractSseText(bodyString)
                    PcCommandResponse(
                        text = collected.ifBlank { "(пустой SSE-ответ от PC Agent)" },
                        badge = if (is27bOffload) "PC AGENT • 27B" else "PC AGENT",
                        isStdout = false
                    )
                } else {
                    parsePcAgentStructured(bodyString, is27bOffload = is27bOffload)
                }
            }
        }
    }

    /**
     * Streams tokens from PC Agent / Smart Offload 27B when the server responds with SSE;
     * falls back cleanly to a single structured JSON response otherwise.
     */
    fun sendPcCommandStream(
        pcHost: String,
        command: String,
        authToken: String,
        extraArgs: JSONObject? = null
    ): Flow<PcCommandResponse> = flow {
        val is27bOffload = extraArgs?.optString("route") == "offload_27b" ||
            extraArgs?.optString("model_hint")?.contains("27b", ignoreCase = true) == true
        val defaultBadge = if (is27bOffload) "PC AGENT • 27B" else "PC AGENT"
        val url = buildPcCommandUrl(pcHost)
        val payload = JSONObject().apply {
            put("command", command)
            put("args", extraArgs ?: JSONObject())
            put("stream", true)
        }
        val builder = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .header("Accept", "text/event-stream, application/json")
        if (authToken.isNotBlank()) {
            builder.header("Authorization", "Bearer ${authToken.trim()}")
        }
        val call = pcOffloadClient.newCall(builder.build())
        activeStreamCall = call
        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val bodyString = response.body?.string().orEmpty()
                    val errMsg = extractErrorMessage(bodyString)
                        ?: "HTTP ${response.code} ${response.message}"
                    throw IllegalStateException("PC Agent error: $errMsg")
                }
                val contentType = response.header("Content-Type").orEmpty()
                val body = response.body ?: throw IllegalStateException("Пустой ответ от PC Agent")
                if (contentType.contains("text/event-stream", ignoreCase = true)) {
                    body.charStream().buffered().useLines { lines ->
                        for (rawLine in lines) {
                            val line = rawLine.trim()
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]" || data.isEmpty()) break
                            val delta = parseSseDeltaOrText(data)
                            if (!delta.isNullOrEmpty()) {
                                emit(PcCommandResponse(text = delta, badge = defaultBadge, isStdout = false))
                            }
                        }
                    }
                } else {
                    emit(parsePcAgentStructured(body.string(), is27bOffload = is27bOffload))
                }
            }
        } finally {
            if (activeStreamCall === call) {
                activeStreamCall = null
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun sendPcVision(
        pcHost: String,
        prompt: String,
        imageBase64Jpeg: String,
        authToken: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeHostBase(pcHost)
            val visionUrl = "$base/api/v1/vision"
            val effectivePrompt = prompt.ifBlank { "Подробно опиши и проанализируй это изображение." }
            val payload = JSONObject().apply {
                put("prompt", effectivePrompt)
                put("command", effectivePrompt)
                put("image_base64", imageBase64Jpeg)
                put("mime_type", "image/jpeg")
            }

            val builder = Request.Builder()
                .url(visionUrl)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .header("Accept", "application/json")
            if (authToken.isNotBlank()) {
                builder.header("Authorization", "Bearer ${authToken.trim()}")
            }

            client.newCall(builder.build()).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.code == 404 || response.code == 405) {
                    // Fallback to /api/v1/command with image arg
                    val fallbackUrl = "$base/api/v1/command"
                    val fbPayload = JSONObject().apply {
                        put("command", effectivePrompt)
                        put(
                            "args",
                            JSONObject().apply {
                                put("mode", "vision")
                                put("image_base64", imageBase64Jpeg)
                                put("mime_type", "image/jpeg")
                            }
                        )
                    }
                    val fbReq = Request.Builder()
                        .url(fallbackUrl)
                        .post(fbPayload.toString().toRequestBody(jsonMediaType))
                        .header("Accept", "application/json")
                    if (authToken.isNotBlank()) {
                        fbReq.header("Authorization", "Bearer ${authToken.trim()}")
                    }
                    return@use client.newCall(fbReq.build()).execute().use { fbResp ->
                        val fbBody = fbResp.body?.string().orEmpty()
                        if (!fbResp.isSuccessful) {
                            throw IllegalStateException(
                                "PC Vision не настроен (обновите Sovereign Shell Windows 1.0.8+ с /api/v1/vision). HTTP ${fbResp.code}"
                            )
                        }
                        parsePcAgentResponse(fbBody)
                    }
                }
                if (!response.isSuccessful) {
                    val errMsg = extractErrorMessage(bodyString)
                        ?: "HTTP ${response.code} ${response.message}"
                    throw IllegalStateException("PC Vision error: $errMsg")
                }
                parsePcAgentResponse(bodyString)
            }
        }
    }

    /**
     * Uploads a heavy/binary document (.pdf, .docx, .xlsx, .zip) to PC Agent POST /api/v1/file
     * so the PC extracts plain text without bloating the Android APK.
     */
    suspend fun sendFileToPc(
        pcHost: String,
        authToken: String,
        fileBytes: ByteArray,
        fileName: String,
        mimeType: String = "application/octet-stream"
    ): Result<PcFileParseResult> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeHostBase(pcHost)
            val url = "$base/api/v1/file"
            val encoded = Base64.encodeToString(fileBytes, Base64.NO_WRAP)
            val payload = JSONObject().apply {
                put("filename", fileName)
                put("content_base64", encoded)
                put("mime_type", mimeType)
            }

            val builder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .header("Accept", "application/json")
            if (authToken.isNotBlank()) {
                builder.header("Authorization", "Bearer ${authToken.trim()}")
            }

            client.newCall(builder.build()).execute().use { response ->
                val bodyString = response.body?.string().orEmpty()
                if (response.code == 404 || response.code == 405) {
                    throw IllegalStateException(
                        "PC Agent не поддерживает /api/v1/file (обновите pc_agent.py по примеру docs/pc_bridge_example.py)"
                    )
                }
                if (!response.isSuccessful) {
                    val errMsg = extractErrorMessage(bodyString)
                        ?: "HTTP ${response.code} ${response.message}"
                    throw IllegalStateException("PC Agent /api/v1/file error: $errMsg")
                }
                val root = runCatching { JSONObject(bodyString) }
                    .getOrElse { throw IllegalStateException("Некорректный JSON от PC Agent /api/v1/file") }
                val text = root.optString("text", "").trim()
                if (text.isBlank()) {
                    throw IllegalStateException("PC Agent вернул пустой текст для $fileName")
                }
                val returnedName = root.optString("filename", fileName).ifBlank { fileName }
                val returnedSource = root.optString("source", "file:$returnedName")
                    .ifBlank { "file:$returnedName" }
                val truncated = root.optBoolean("truncated", false)
                PcFileParseResult(
                    text = text,
                    source = returnedSource,
                    fileName = returnedName,
                    truncated = truncated
                )
            }
        }
    }

    suspend fun testConnection(
        target: TargetBackend,
        termuxUrl: String,
        pcHost: String,
        authToken: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (target == TargetBackend.LOCAL_JNI) {
                return@runCatching "OK: Локальный JNI-режим (сеть не требуется)"
            }
            val checkUrl = when (target) {
                TargetBackend.LOCAL_JNI -> ""
                TargetBackend.TERMUX -> {
                    val base = termuxUrl.trim()
                        .ifBlank { "http://127.0.0.1:8080/v1/chat/completions" }
                    val idx = base.indexOf("/v1/")
                    if (idx > 0) base.substring(0, idx) + "/v1/models" else base
                }
                TargetBackend.PC_AGENT -> {
                    val normalized = normalizeHostBase(pcHost)
                    "$normalized/health"
                }
            }

            val builder = Request.Builder().url(checkUrl).get()
            if (target == TargetBackend.PC_AGENT && authToken.isNotBlank()) {
                builder.header("Authorization", "Bearer ${authToken.trim()}")
            }

            pingClient.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (target == TargetBackend.PC_AGENT && response.isSuccessful) {
                    val info = parsePcHealthInfo(response.code, body)
                    val verLabel = info.agentVersion?.let { "v$it" } ?: "версия не указана"
                    val protoLabel = info.protocolVersion?.let { " (proto $it)" }.orEmpty()
                    val wlNote = if (!info.supportsWhitelist) {
                        " • WARN: устаревший PC Agent (нет защиты whitelist)"
                    } else {
                        " • whitelist OK"
                    }
                    "HTTP ${response.code} • $verLabel$protoLabel$wlNote"
                } else {
                    "HTTP ${response.code} ($checkUrl)"
                }
            }
        }
    }

    suspend fun probePcHealthInfo(
        pcHost: String,
        authToken: String
    ): Result<PcHealthInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeHostBase(pcHost)
            val builder = Request.Builder().url("$normalized/health").get()
            if (authToken.isNotBlank()) {
                builder.header("Authorization", "Bearer ${authToken.trim()}")
            }
            pingClient.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                parsePcHealthInfo(response.code, body)
            }
        }
    }

    suspend fun syncMemoryWithPc(
        pcHost: String,
        authToken: String,
        localEntries: List<MemoryEntry>
    ): Result<List<MemoryEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeHostBase(pcHost)
            val url = "$base/api/v1/memory/sync"
            val entriesArray = JSONArray().apply {
                localEntries.forEach { entry ->
                    put(
                        JSONObject().apply {
                            put("id", entry.id)
                            put("title", entry.title)
                            put("content", entry.content)
                            put("fact", entry.content)
                            put("source", entry.source)
                            put("timestamp", entry.timestamp)
                            put("updatedAt", entry.updatedAt)
                            put("status", entry.status)
                            put("confidence", entry.confidence)
                            put("expiresAt", entry.expiresAt)
                            if (!entry.generationId.isNullOrBlank()) {
                                put("generationId", entry.generationId)
                            }
                        }
                    )
                }
            }
            val payload = JSONObject().apply {
                put("action", "pull_and_merge")
                put("entries", entriesArray)
            }

            val builder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .header("Accept", "application/json")
            if (authToken.isNotBlank()) {
                builder.header("Authorization", "Bearer ${authToken.trim()}")
            }

            client.newCall(builder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404 || response.code == 405) {
                    // Fallback to GET /api/v1/memory
                    val getReq = Request.Builder().url("$base/api/v1/memory").get()
                    if (authToken.isNotBlank()) {
                        getReq.header("Authorization", "Bearer ${authToken.trim()}")
                    }
                    return@use client.newCall(getReq.build()).execute().use { getResp ->
                        val getBody = getResp.body?.string().orEmpty()
                        if (!getResp.isSuccessful) {
                            throw IllegalStateException("На ПК не найден endpoint /api/v1/memory/sync (HTTP ${response.code})")
                        }
                        parseRemoteMemoryEntries(getBody)
                    }
                }
                if (!response.isSuccessful) {
                    val errMsg = extractErrorMessage(body) ?: "HTTP ${response.code} ${response.message}"
                    throw IllegalStateException("Memory sync error: $errMsg")
                }
                parseRemoteMemoryEntries(body)
            }
        }
    }

    suspend fun commitMemoryToPc(
        pcHost: String,
        authToken: String,
        mergedEntries: List<MemoryEntry>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val base = normalizeHostBase(pcHost)
            val url = "$base/api/v1/memory/sync"
            val entriesArray = JSONArray().apply {
                mergedEntries.forEach { entry ->
                    put(
                        JSONObject().apply {
                            put("id", entry.id)
                            put("title", entry.title)
                            put("content", entry.content)
                            put("fact", entry.content)
                            put("source", entry.source)
                            put("timestamp", entry.timestamp)
                            put("updatedAt", entry.updatedAt)
                            put("status", entry.status)
                            put("confidence", entry.confidence)
                            put("expiresAt", entry.expiresAt)
                            if (!entry.generationId.isNullOrBlank()) {
                                put("generationId", entry.generationId)
                            }
                        }
                    )
                }
            }
            val payload = JSONObject().apply {
                put("action", "commit")
                put("commit", true)
                put("entries", entriesArray)
            }

            val builder = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .header("Accept", "application/json")
            if (authToken.isNotBlank()) {
                builder.header("Authorization", "Bearer ${authToken.trim()}")
            }

            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val errMsg = extractErrorMessage(body) ?: "HTTP ${response.code} ${response.message}"
                    throw IllegalStateException("Memory commit error: $errMsg")
                }
            }
        }
    }

    private fun parseRemoteMemoryEntries(raw: String): List<MemoryEntry> {
        if (raw.isBlank()) return emptyList()
        val root = JSONObject(raw)
        val arr = root.optJSONArray("entries")
            ?: root.optJSONArray("records")
            ?: root.optJSONArray("facts")
            ?: JSONArray()
        val list = mutableListOf<MemoryEntry>()
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            when (item) {
                is JSONObject -> {
                    val content = item.optString("content").ifBlank { item.optString("fact") }
                    if (content.isBlank()) continue
                    val id = item.optString("id").ifBlank {
                        "pc_${content.trim().lowercase().hashCode()}"
                    }
                    val ts = parseTimestamp(item.opt("timestamp") ?: item.opt("created_at"))
                    val updated = parseTimestamp(item.opt("updatedAt") ?: item.opt("updated_at"), ts)
                    val rawStatus = item.optString("status", "").trim().lowercase()
                    val status = when (rawStatus) {
                        MemoryEntry.STATUS_STAGING -> MemoryEntry.STATUS_STAGING
                        MemoryEntry.STATUS_VERIFIED -> MemoryEntry.STATUS_VERIFIED
                        else -> MemoryEntry.STATUS_VERIFIED
                    }
                    val defaultConf = if (status == MemoryEntry.STATUS_STAGING) {
                        MemoryEntry.DEFAULT_STAGING_CONFIDENCE
                    } else {
                        MemoryEntry.DEFAULT_VERIFIED_CONFIDENCE
                    }
                    val confidence = if (item.has("confidence") && !item.isNull("confidence")) {
                        item.optDouble("confidence", defaultConf).coerceIn(0.0, 1.0)
                    } else {
                        defaultConf
                    }
                    val expiresAt = when {
                        item.has("expiresAt") && !item.isNull("expiresAt") -> item.optLong("expiresAt", 0L)
                        item.has("expires_at") && !item.isNull("expires_at") -> item.optLong("expires_at", 0L)
                        else -> 0L
                    }
                    val generationId = item.optString("generationId", item.optString("generation_id", ""))
                        .takeIf { it.isNotBlank() }
                    list.add(
                        MemoryEntry(
                            id = id,
                            title = item.optString("title").ifBlank { "PC Fact" },
                            content = content,
                            source = item.optString("source").ifBlank { "PC" },
                            timestamp = ts,
                            updatedAt = updated,
                            status = status,
                            confidence = confidence,
                            expiresAt = expiresAt,
                            generationId = generationId
                        )
                    )
                }
                is JSONArray -> {
                    val fact = item.optString(0)
                    if (fact.isBlank()) continue
                    val ts = parseTimestamp(item.opt(1))
                    list.add(
                        MemoryEntry(
                            id = "pc_${fact.trim().lowercase().hashCode()}",
                            title = "PC Fact",
                            content = fact,
                            source = "PC",
                            timestamp = ts,
                            updatedAt = ts
                        )
                    )
                }
            }
        }
        return list
    }

    private fun parseTimestamp(raw: Any?, fallback: Long = System.currentTimeMillis()): Long {
        return when (raw) {
            is Number -> raw.toLong()
            is String -> raw.toLongOrNull() ?: runCatching {
                java.time.Instant.parse(raw).toEpochMilli()
            }.getOrDefault(fallback)
            else -> fallback
        }
    }

    fun buildPcCommandUrl(pcHost: String): String {
        val trimmed = pcHost.trim().ifBlank { "127.0.0.1:8000" }
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val clean = withScheme.trimEnd('/')
        return if (clean.endsWith("/api/v1/command")) {
            clean
        } else {
            "$clean/api/v1/command"
        }
    }

    private fun normalizeHostBase(pcHost: String): String {
        val trimmed = pcHost.trim().ifBlank { "127.0.0.1:8000" }
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
        return withScheme.trimEnd('/').removeSuffix("/api/v1/command")
    }

    private fun parseOpenAiResponse(raw: String): String {
        if (raw.isBlank()) return "(пустой ответ от Termux LLM)"
        return runCatching {
            val root = JSONObject(raw)
            val choices = root.optJSONArray("choices")
            if (choices != null && choices.length() > 0) {
                val first = choices.getJSONObject(0)
                val message = first.optJSONObject("message")
                val content = message?.optString("content")
                if (!content.isNullOrBlank()) return@runCatching content.trim()

                val text = first.optString("text")
                if (text.isNotBlank()) return@runCatching text.trim()
            }
            for (key in listOf("reply", "content", "response", "output", "result", "message")) {
                val value = root.optString(key)
                if (value.isNotBlank()) return@runCatching value.trim()
            }
            root.toString(2)
        }.getOrElse { raw.trim() }
    }

    private fun parsePcAgentResponse(raw: String): String =
        parsePcAgentStructured(raw, is27bOffload = false).text

    private fun extractSseText(rawSse: String): String = buildString {
        for (rawLine in rawSse.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("data:")) continue
            val data = line.removePrefix("data:").trim()
            if (data == "[DONE]" || data.isEmpty()) break
            parseSseDeltaOrText(data)?.let { append(it) }
        }
    }.trim()

    private fun parseSseDeltaOrText(data: String): String? = runCatching {
        val obj = JSONObject(data)
        obj.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("delta")
            ?.optString("content", "")
            ?.takeIf { it.isNotEmpty() }
            ?: obj.optString("reply_text", "").takeIf { it.isNotEmpty() }
            ?: obj.optString("delta", "").takeIf { it.isNotEmpty() }
            ?: obj.optString("token", "").takeIf { it.isNotEmpty() }
            ?: obj.optString("stdout", "").takeIf { it.isNotEmpty() }
    }.getOrElse { data }

    private fun extractErrorMessage(raw: String): String? {
        if (raw.isBlank()) return null
        return runCatching {
            val root = JSONObject(raw)
            val errorObj = root.optJSONObject("error")
            errorObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: root.optString("detail").takeIf { it.isNotBlank() }
                ?: root.optString("message").takeIf { it.isNotBlank() }
                ?: root.optString("error").takeIf { it.isNotBlank() }
        }.getOrNull() ?: raw.take(300)
    }

    companion object {
        /**
         * Ensures history starts with "user", strictly alternates user -> assistant -> user -> assistant,
         * merges consecutive same-role messages, and ends on "assistant" so appending the new "user" turn
         * satisfies strict Jinja chat templates (e.g., Gemma 3).
         */
        fun sanitizeAlternatingHistory(
            history: List<ChatMessage>,
            maxTurns: Int = 8
        ): List<Pair<String, String>> {
            val merged = mutableListOf<Pair<String, String>>()
            history
                .filter {
                    !it.isError &&
                        it.content.isNotBlank() &&
                        (it.role == "user" || it.role == "assistant")
                }
                .takeLast(maxTurns * 2)
                .forEach { msg ->
                    val text = msg.content.trim()
                    if (merged.isEmpty()) {
                        if (msg.role == "user") {
                            merged.add(msg.role to text)
                        }
                    } else {
                        val last = merged.last()
                        if (last.first == msg.role) {
                            merged[merged.lastIndex] = last.first to "${last.second}\n$text"
                        } else {
                            merged.add(msg.role to text)
                        }
                    }
                }
            while (merged.isNotEmpty() && merged.last().first != "assistant") {
                merged.removeAt(merged.lastIndex)
            }
            return merged.takeLast(maxTurns)
        }

        fun buildEffectiveSystemPrompt(
            basePrompt: String,
            mode: ShellMode,
            memoryFacts: List<MemoryEntry>,
            agentsMdRules: String = ""
        ): String = buildString {
            if (basePrompt.isNotBlank()) {
                append(basePrompt.trim())
            }
            if (agentsMdRules.isNotBlank()) {
                if (isNotEmpty()) append("\n\n")
                append("AGENTS.md rules (follow strictly):\n")
                append(agentsMdRules.trim().take(2400))
            }
            when (mode) {
                ShellMode.CHAT -> Unit
                ShellMode.VISION -> {
                    if (isNotEmpty()) append("\n")
                    append("Mode: Vision & multimodal analysis. Describe and answer precisely about the attached image.")
                }
                ShellMode.CODE -> {
                    if (isNotEmpty()) append("\n")
                    append("Mode: Code assistant. Provide clean, accurate code.")
                }
            }
            if (memoryFacts.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append("Known facts from user memory (SQLite memory.db):\n")
                memoryFacts.take(12).forEach { entry ->
                    append("- ").append(entry.content.trim().take(240)).append("\n")
                }
            }
        }

        const val MIN_PC_AGENT_VERSION = "1.0.8"

        fun parsePcAgentStructured(
            raw: String,
            is27bOffload: Boolean = false
        ): PcCommandResponse {
            val defaultBadge = if (is27bOffload) "PC AGENT • 27B" else "PC AGENT"
            if (raw.isBlank()) return PcCommandResponse("(пустой ответ от PC Agent)", badge = defaultBadge)
            return runCatching {
                val root = JSONObject(raw)
                val modelHint = root.optString("model") + " " + root.optString("route")
                val resolvedBadge = if (is27bOffload || modelHint.contains("27b", ignoreCase = true)) {
                    "PC AGENT • 27B"
                } else {
                    "PC AGENT"
                }

                val replyText = root.optString("reply_text").ifBlank { root.optString("reply") }
                if (replyText.isNotBlank()) {
                    return@runCatching PcCommandResponse(
                        text = replyText.trim(),
                        badge = resolvedBadge,
                        isStdout = false
                    )
                }

                val stdout = root.optString("stdout")
                val stderr = root.optString("stderr")
                if (stdout.isNotBlank() || stderr.isNotBlank()) {
                    val combined = buildString {
                        if (stdout.isNotBlank()) append(stdout.trim())
                        if (stderr.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append("[stderr] ").append(stderr.trim())
                        }
                    }
                    return@runCatching PcCommandResponse(
                        text = combined,
                        badge = "PC STDOUT",
                        isStdout = true
                    )
                }

                for (key in listOf("output", "result", "response", "message", "data", "status")) {
                    val value = root.optString(key)
                    if (value.isNotBlank()) {
                        return@runCatching PcCommandResponse(
                            text = value.trim(),
                            badge = resolvedBadge,
                            isStdout = false
                        )
                    }
                }
                PcCommandResponse(root.toString(2), badge = resolvedBadge, isStdout = false)
            }.getOrElse {
                PcCommandResponse(raw.trim(), badge = defaultBadge, isStdout = false)
            }
        }

        fun parsePcHealthInfo(httpCode: Int, rawBody: String): PcHealthInfo {
            val reachable = httpCode in 200..299
            if (rawBody.isBlank()) {
                return PcHealthInfo(reachable = reachable, httpCode = httpCode, supportsWhitelist = false)
            }
            return runCatching {
                val root = JSONObject(rawBody)
                val agentVer = root.optString("agent_version")
                    .ifBlank { root.optString("version") }
                    .takeIf { it.isNotBlank() }
                val protoVer = root.optString("protocol_version")
                    .ifBlank { root.optString("protocol") }
                    .takeIf { it.isNotBlank() }
                val whitelistOk = agentVer != null && compareSemVer(agentVer, MIN_PC_AGENT_VERSION) >= 0
                PcHealthInfo(
                    reachable = reachable,
                    httpCode = httpCode,
                    agentVersion = agentVer,
                    protocolVersion = protoVer,
                    supportsWhitelist = whitelistOk
                )
            }.getOrElse {
                PcHealthInfo(reachable = reachable, httpCode = httpCode, supportsWhitelist = false)
            }
        }

        fun compareSemVer(a: String, b: String): Int {
            val pa = a.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val pb = b.trim().removePrefix("v").removePrefix("V")
                .substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(pa.size, pb.size)
            for (i in 0 until maxLen) {
                val av = pa.getOrElse(i) { 0 }
                val bv = pb.getOrElse(i) { 0 }
                if (av != bv) return av.compareTo(bv)
            }
            return 0
        }
    }
}
