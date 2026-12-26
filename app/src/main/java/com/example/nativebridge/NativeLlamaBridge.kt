package com.example.nativebridge

import android.content.Context
import android.net.Uri
import android.os.Process
import android.provider.OpenableColumns
import android.util.Log
import com.example.ambient.AmbientCoreLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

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
    private val isNativeBusy = AtomicBoolean(false)
    @Volatile
    private var cachedCapabilities = JniCapabilities()

    // Dedicated single-threaded executor for ALL JNI calls touching g_ctx / g_model.
    private val llamaExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SovereignLlamaThread").apply { isDaemon = true }
    }
    private val llamaDispatcher = llamaExecutor.asCoroutineDispatcher()

    init {
        try {
            System.loadLibrary("sovereign_llama")
            libraryLoaded = true
        } catch (t: Throwable) {
            libraryLoaded = false
            loadErrorMessage = t.message ?: "Failed to load libsovereign_llama.so"
            cachedCapabilities = JniCapabilities(
                jniLoaded = false,
                llamaCppLinked = false,
                abi = "unavailable",
                loadError = loadErrorMessage
            )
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
    private external fun nativeSetAbortFlag(abort: Boolean)
    private external fun nativeClearKvCache()
    private external fun nativeGenerate(
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        callback: TokenCallback?
    ): String
    private external fun nativeGenerateReflection(
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        reflectionThreads: Int,
        keepWarmKv: Boolean
    ): String

    private fun queryCapabilitiesInternal(): JniCapabilities {
        if (!libraryLoaded) {
            return JniCapabilities(
                jniLoaded = false,
                llamaCppLinked = false,
                abi = "unavailable",
                loadError = loadErrorMessage
            ).also { cachedCapabilities = it }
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
        }.also { cachedCapabilities = it }
    }

    /**
     * Non-blocking snapshot while SovereignLlamaThread is inside native decode/load.
     */
    fun getCapabilities(): JniCapabilities {
        if (!libraryLoaded) {
            return JniCapabilities(
                jniLoaded = false,
                llamaCppLinked = false,
                abi = "unavailable",
                loadError = loadErrorMessage
            )
        }
        if (isNativeBusy.get()) {
            return cachedCapabilities
        }
        return queryCapabilitiesInternal()
    }

    suspend fun getCapabilitiesAsync(): JniCapabilities = withContext(llamaDispatcher) {
        queryCapabilitiesInternal()
    }

    suspend fun loadModel(
        modelPath: String,
        nCtx: Int = 2048,
        nBatch: Int = 512,
        nThreads: Int = 4,
        enableKvCacheQ8: Boolean = true,
        enableMmap: Boolean = true
    ): Boolean = withContext(llamaDispatcher) {
        if (!libraryLoaded) return@withContext false
        isNativeBusy.set(true)
        try {
            val ok = nativeLoadModel(modelPath, nCtx, nBatch, nThreads, enableKvCacheQ8, enableMmap)
            queryCapabilitiesInternal()
            ok
        } finally {
            isNativeBusy.set(false)
        }
    }

    fun unloadModel() {
        if (!libraryLoaded) return
        stopGeneration()
        llamaExecutor.execute {
            isNativeBusy.set(true)
            try {
                nativeUnloadModel()
                queryCapabilitiesInternal()
            } finally {
                isNativeBusy.set(false)
            }
        }
    }

    suspend fun unloadModelAsync(): JniCapabilities = withContext(llamaDispatcher) {
        if (!libraryLoaded) return@withContext cachedCapabilities
        stopGeneration()
        isNativeBusy.set(true)
        try {
            nativeUnloadModel()
            queryCapabilitiesInternal()
        } finally {
            isNativeBusy.set(false)
        }
    }

    /**
     * Strictly non-blocking: sets std::atomic<bool> g_abort_generation & g_abort_reflection in C++ immediately.
     */
    fun stopGeneration() {
        if (libraryLoaded) {
            nativeStopGeneration()
        }
    }

    /**
     * Strictly non-blocking (< 1 ms): flips g_abort_reflection so background reflection exits immediately.
     */
    fun setAbortFlag(abort: Boolean) {
        if (libraryLoaded) {
            nativeSetAbortFlag(abort)
        }
    }

    /**
     * Clears KV-cache explicitly on SovereignLlamaThread after Deep Sleep consolidation.
     */
    suspend fun clearKvCacheAsync() = withContext(llamaDispatcher) {
        if (!libraryLoaded) return@withContext
        isNativeBusy.set(true)
        try {
            nativeClearKvCache()
        } finally {
            isNativeBusy.set(false)
        }
    }

    /**
     * Runs micro-reflection ("Послесвечение") or consolidation at THREAD_PRIORITY_BACKGROUND
     * with reduced CPU threads (`maxThreads - 2`) so Android TTS never stutters.
     */
    suspend fun runReflection(
        prompt: String,
        maxTokens: Int = AmbientCoreLogic.AFTERTHOUGHT_MAX_TOKENS,
        temperature: Float = 0.2f,
        configuredThreads: Int = 4,
        keepWarmKv: Boolean = true
    ): String = withContext(llamaDispatcher) {
        if (!libraryLoaded) {
            Log.d("Afterthought", "NativeLlamaBridge.runReflection skipped: libraryLoaded=false")
            return@withContext ""
        }
        val caps = queryCapabilitiesInternal()
        if (!caps.modelLoaded) {
            Log.d(
                "Afterthought",
                "NativeLlamaBridge.runReflection skipped: modelLoaded=false (lastError=${caps.loadError})"
            )
            return@withContext ""
        }
        val reflectionThreads = AmbientCoreLogic.reflectionThreadsFor(configuredThreads)
        val prevPriority = runCatching { Process.getThreadPriority(Process.myTid()) }.getOrNull()
        isNativeBusy.set(true)
        try {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            nativeSetAbortFlag(false)
            Log.d(
                "Afterthought",
                "NativeLlamaBridge.runReflection start: maxTokens=$maxTokens, threads=$reflectionThreads, keepWarmKv=$keepWarmKv, nCtx=${caps.nCtx}"
            )
            nativeGenerateReflection(
                prompt = prompt,
                maxTokens = maxTokens,
                temperature = temperature,
                reflectionThreads = reflectionThreads,
                keepWarmKv = keepWarmKv
            )
        } finally {
            if (prevPriority != null) {
                runCatching { Process.setThreadPriority(prevPriority) }
            }
            isNativeBusy.set(false)
        }
    }

    suspend fun generate(
        prompt: String,
        maxTokens: Int = 256,
        temperature: Float = 0.7f,
        onToken: (String) -> Unit
    ): String = withContext(llamaDispatcher) {
        if (!libraryLoaded) {
            return@withContext "[JNI Unavailable] libsovereign_llama.so не загружена: ${loadErrorMessage ?: "неизвестная ошибка"}"
        }
        isNativeBusy.set(true)
        try {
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
        } finally {
            isNativeBusy.set(false)
        }
    }

    /**
     * Streams generated tokens on the single-threaded SovereignLlamaThread so concurrent
     * cancel/restart calls can never race on llama_context or corrupt KV-cache positions.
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
        val worker = launch(llamaDispatcher) {
            isNativeBusy.set(true)
            try {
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
            } finally {
                isNativeBusy.set(false)
                close()
            }
        }
        awaitClose {
            stopGeneration()
            worker.cancel()
        }
    }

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
