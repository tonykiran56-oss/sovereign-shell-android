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
