package com.example.nativebridge

import org.json.JSONObject

data class VoskCapabilities(
    val jniLoaded: Boolean = false,
    val voskLinked: Boolean = false,
    val modelLoaded: Boolean = false,
    val loadedModelPath: String = "",
    val loadError: String? = null
)

object VoskSttEngine {

    private var libraryLoaded = false
    private var loadErrorMessage: String? = null

    init {
        runCatching { System.loadLibrary("vosk") }
        try {
            System.loadLibrary("sovereign_vosk")
            libraryLoaded = true
        } catch (t: Throwable) {
            libraryLoaded = false
            loadErrorMessage = t.message ?: "Failed to load libsovereign_vosk.so"
        }
    }

    private external fun nativeGetCapabilities(): String
    private external fun nativeLoadModel(modelDir: String, sampleRate: Float): Boolean
    private external fun nativeAcceptWaveform(pcm: ShortArray, length: Int): String
    private external fun nativeFinalResult(): String
    private external fun nativeUnload()

    fun getCapabilities(): VoskCapabilities {
        if (!libraryLoaded) {
            return VoskCapabilities(jniLoaded = false, loadError = loadErrorMessage)
        }
        return runCatching {
            val json = JSONObject(nativeGetCapabilities())
            VoskCapabilities(
                jniLoaded = json.optBoolean("jniLoaded", true),
                voskLinked = json.optBoolean("voskLinked", false),
                modelLoaded = json.optBoolean("modelLoaded", false),
                loadedModelPath = json.optString("loadedModelPath", "")
            )
        }.getOrElse { err ->
            VoskCapabilities(jniLoaded = libraryLoaded, loadError = err.message)
        }
    }

    fun loadModel(modelDir: String, sampleRate: Float = 16000f): Boolean {
        if (!libraryLoaded) return false
        return runCatching { nativeLoadModel(modelDir, sampleRate) }.getOrDefault(false)
    }

    fun acceptWaveform(pcm: ShortArray, length: Int): String {
        if (!libraryLoaded) return ""
        return runCatching { nativeAcceptWaveform(pcm, length) }.getOrDefault("")
    }

    fun finalResult(): String {
        if (!libraryLoaded) return ""
        return runCatching { nativeFinalResult() }.getOrDefault("")
    }

    fun unload() {
        if (libraryLoaded) {
            runCatching { nativeUnload() }
        }
    }
}
