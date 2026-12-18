package com.example.network

import com.example.model.ShellMode
import com.example.model.TargetBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class LlmNetworkClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val pingClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun sendTermuxChat(
        endpointUrl: String,
        userContent: String,
        mode: ShellMode,
        systemPrompt: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = endpointUrl.trim().ifBlank { "http://127.0.0.1:8080/v1/chat/completions" }
            val messagesArray = JSONArray()

            val effectiveSystem = buildString {
                if (systemPrompt.isNotBlank()) {
                    append(systemPrompt.trim())
                }
                when (mode) {
                    ShellMode.CHAT -> Unit
                    ShellMode.VISION -> {
                        if (isNotEmpty()) append("\n")
                        append("Mode: Vision & multimodal reasoning.")
                    }
                    ShellMode.CODE -> {
                        if (isNotEmpty()) append("\n")
                        append("Mode: Code assistant. Provide clean, accurate code.")
                    }
                    ShellMode.GENERATE -> {
                        if (isNotEmpty()) append("\n")
                        append("Mode: Creative & structured generation.")
                    }
                }
            }

            if (effectiveSystem.isNotBlank()) {
                messagesArray.put(
                    JSONObject().apply {
                        put("role", "system")
                        put("content", effectiveSystem)
                    }
                )
            }

            messagesArray.put(
                JSONObject().apply {
                    put("role", "user")
                    put("content", userContent)
                }
            )

            val payload = JSONObject().apply {
                put("model", "local")
                put("messages", messagesArray)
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
                    throw IllegalStateException("Termux LLM error: $errMsg")
                }
                parseOpenAiResponse(bodyString)
            }
        }
    }

    suspend fun sendPcCommand(
        pcHost: String,
        command: String,
        authToken: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildPcCommandUrl(pcHost)
            val payload = JSONObject().apply {
                put("command", command)
                put("args", JSONObject())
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
                if (!response.isSuccessful) {
                    val errMsg = extractErrorMessage(bodyString)
                        ?: "HTTP ${response.code} ${response.message}"
                    throw IllegalStateException("PC Agent error: $errMsg")
                }
                parsePcAgentResponse(bodyString)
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
                "HTTP ${response.code} (${checkUrl})"
            }
        }
    }

    suspend fun syncMemoryWithPc(
        pcHost: String,
        authToken: String,
        localEntries: List<com.example.model.MemoryEntry>
    ): Result<List<com.example.model.MemoryEntry>> = withContext(Dispatchers.IO) {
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
        mergedEntries: List<com.example.model.MemoryEntry>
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

    private fun parseRemoteMemoryEntries(raw: String): List<com.example.model.MemoryEntry> {
        if (raw.isBlank()) return emptyList()
        val root = JSONObject(raw)
        val arr = root.optJSONArray("entries")
            ?: root.optJSONArray("records")
            ?: root.optJSONArray("facts")
            ?: JSONArray()
        val list = mutableListOf<com.example.model.MemoryEntry>()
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
                    list.add(
                        com.example.model.MemoryEntry(
                            id = id,
                            title = item.optString("title").ifBlank { "PC Fact" },
                            content = content,
                            source = item.optString("source").ifBlank { "PC" },
                            timestamp = ts,
                            updatedAt = updated
                        )
                    )
                }
                is JSONArray -> {
                    // Compatibility with [fact, created_at] tuple format from sync_to_phone.py
                    val fact = item.optString(0)
                    if (fact.isBlank()) continue
                    val ts = parseTimestamp(item.opt(1))
                    list.add(
                        com.example.model.MemoryEntry(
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
            for (key in listOf("content", "response", "reply", "output", "result", "message")) {
                val value = root.optString(key)
                if (value.isNotBlank()) return@runCatching value.trim()
            }
            root.toString(2)
        }.getOrElse { raw.trim() }
    }

    private fun parsePcAgentResponse(raw: String): String {
        if (raw.isBlank()) return "(пустой ответ от PC Agent)"
        return runCatching {
            val root = JSONObject(raw)
            val stdout = root.optString("stdout")
            val stderr = root.optString("stderr")
            if (stdout.isNotBlank() || stderr.isNotBlank()) {
                return@runCatching buildString {
                    if (stdout.isNotBlank()) append(stdout.trim())
                    if (stderr.isNotBlank()) {
                        if (isNotEmpty()) append("\n")
                        append("[stderr] ").append(stderr.trim())
                    }
                }
            }
            for (key in listOf("output", "result", "response", "reply", "message", "data", "status")) {
                val value = root.optString(key)
                if (value.isNotBlank()) return@runCatching value.trim()
            }
            root.toString(2)
        }.getOrElse { raw.trim() }
    }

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
}
