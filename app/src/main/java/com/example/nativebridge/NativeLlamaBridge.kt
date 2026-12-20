package com.example.nativebridge

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class JniCapabilities(
    val jniLoaded: Boolean = false,
    val llamaCppLinked: Boolean = false,
    val abi: String = "unavailable",
    val modelLoaded: Boolean = false,
    val loadedModelPath: String = "",
    val nCtx: Int = 2048,
    val nBatch: Int = 512,
    val nThreads: Int = 4,
    val kvCacheQ8: Boolean = true,
    val mmapEnabled: Boolean = true,
    val loadError: String? = null
)

object NativeLlamaBridge {

    interface TokenCallback {
        fun onToken(token: String)
    }

    private var libraryLoaded = false
    private var loadErrorMessage: String? = null

    init {
        try {
            System.loadLibrary("sovereign_llama")
            libraryLoaded = true
        } catch (t: Throwable) {
            libraryLoaded = false
            loadErrorMessage = t.message ?: "Failed to load libsovereign_llama.so"
        }
    }

    private external fun nativeGetCapabilities(): String
    private external fun nativeLoadModel(
        modelPath: String,
        nCtx: Int,
        nBatch: Int,
        nThreads: Int,
        enableKvCacheQ8: Boolean,
        enableMmap: Boolean
    ): Boolean
    private external fun nativeUnloadModel()
    private external fun nativeStopGeneration()
    private external fun nativeGenerate(
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        callback: TokenCallback?
    ): String

    fun getCapabilities(): JniCapabilities {
        if (!libraryLoaded) {
            return JniCapabilities(
                jniLoaded = false,
                llamaCppLinked = false,
                abi = "unavailable",
                loadError = loadErrorMessage
            )
        }
        return runCatching {
            val json = JSONObject(nativeGetCapabilities())
            JniCapabilities(
                jniLoaded = json.optBoolean("jniLoaded", true),
                llamaCppLinked = json.optBoolean("llamaCppLinked", false),
                abi = json.optString("abi", "unknown"),
                modelLoaded = json.optBoolean("modelLoaded", false),
                loadedModelPath = json.optString("loadedModelPath", ""),
                nCtx = json.optInt("nCtx", 2048),
                nBatch = json.optInt("nBatch", 512),
                nThreads = json.optInt("nThreads", 4),
                kvCacheQ8 = json.optBoolean("kvCacheQ8", true),
                mmapEnabled = json.optBoolean("mmapEnabled", true),
                loadError = json.optString("lastError").takeIf { it.isNotBlank() }
            )
        }.getOrElse { err ->
            JniCapabilities(
                jniLoaded = libraryLoaded,
                loadError = err.message
            )
        }
    }

    suspend fun loadModel(
        modelPath: String,
        nCtx: Int = 2048,
        nBatch: Int = 512,
        nThreads: Int = 4,
        enableKvCacheQ8: Boolean = true,
        enableMmap: Boolean = true
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!libraryLoaded) return@withContext false
            nativeLoadModel(modelPath, nCtx, nBatch, nThreads, enableKvCacheQ8, enableMmap)
        }

    fun unloadModel() {
        if (libraryLoaded) {
            nativeUnloadModel()
        }
    }

    fun stopGeneration() {
        if (libraryLoaded) {
            nativeStopGeneration()
        }
    }

    suspend fun generate(
        prompt: String,
        maxTokens: Int = 256,
        temperature: Float = 0.7f,
        onToken: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        if (!libraryLoaded) {
            return@withContext "[JNI Unavailable] libsovereign_llama.so не загружена: ${loadErrorMessage ?: "неизвестная ошибка"}"
        }
        nativeGenerate(
            prompt = prompt,
            maxTokens = maxTokens,
            temperature = temperature,
            callback = object : TokenCallback {
                override fun onToken(token: String) {
                    onToken(token)
                }
            }
        )
    }

    /**
     * Streams generated tokens as a Flow<String> on Dispatchers.IO so UI and
     * StreamSentenceBuffer/Android TTS can process sentences immediately.
     */
    fun generateFlow(
        prompt: String,
        maxTokens: Int = 384,
        temperature: Float = 0.7f
    ): Flow<String> = callbackFlow {
        if (!libraryLoaded) {
            trySend("[JNI Unavailable] libsovereign_llama.so не загружена: ${loadErrorMessage ?: "неизвестная ошибка"}")
            close()
            return@callbackFlow
        }
        val result = nativeGenerate(
            prompt = prompt,
            maxTokens = maxTokens,
            temperature = temperature,
            callback = object : TokenCallback {
                override fun onToken(token: String) {
                    if (token.isNotEmpty()) {
                        trySend(token)
                    }
                }
            }
        )
        if (result.startsWith("[JNI")) {
            trySend(result)
        }
        close()
        awaitClose {
            stopGeneration()
        }
    }.flowOn(Dispatchers.IO)

    suspend fun stageSafModelToInternalDir(
        context: Context,
        safUri: Uri,
        fileName: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val modelsDir = File(context.filesDir, "gguf_models").apply { mkdirs() }
            val targetFile = File(modelsDir, fileName)

            val expectedSize = queryDocumentSize(context, safUri)
            if (targetFile.exists() && expectedSize > 0L && targetFile.length() == expectedSize) {
                return@runCatching targetFile
            }

            context.contentResolver.openInputStream(safUri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Не удалось открыть SAF-файл для чтения")

            targetFile
        }
    }

    private fun queryDocumentSize(context: Context, uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                    } else -1L
                } ?: -1L
        }.getOrDefault(-1L)
    }
}
