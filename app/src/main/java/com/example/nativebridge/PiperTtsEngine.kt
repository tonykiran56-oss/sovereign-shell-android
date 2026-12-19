package com.example.nativebridge

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

data class PiperCapabilities(
    val jniLoaded: Boolean = false,
    val onnxLinked: Boolean = false,
    val voiceLoaded: Boolean = false,
    val loadedVoicePath: String = "",
    val sampleRate: Int = 22050,
    val loadError: String? = null
)

data class PiperVoiceConfig(
    val sampleRate: Int = 22050,
    val noiseScale: Float = 0.667f,
    val lengthScale: Float = 1.0f,
    val noiseW: Float = 0.8f,
    val phonemeIdMap: Map<String, LongArray> = emptyMap()
)

object PiperTtsEngine {

    private var libraryLoaded = false
    private var loadErrorMessage: String? = null
    private var currentConfig: PiperVoiceConfig = PiperVoiceConfig()
    private val stopRequested = AtomicBoolean(false)
    @Volatile
    private var activeTrack: AudioTrack? = null

    init {
        try {
            System.loadLibrary("sovereign_piper")
            libraryLoaded = true
        } catch (t: Throwable) {
            libraryLoaded = false
            loadErrorMessage = t.message ?: "Failed to load libsovereign_piper.so"
        }
    }

    private external fun nativeGetPiperCapabilities(): String
    private external fun nativeLoadVoice(onnxPath: String, sampleRate: Int): Boolean
    private external fun nativeUnloadVoice()
    private external fun nativeSynthesizePcm(
        phonemeIds: LongArray,
        lengthScale: Float,
        noiseScale: Float,
        noiseW: Float,
        speakerId: Long
    ): ShortArray

    fun getCapabilities(): PiperCapabilities {
        if (!libraryLoaded) {
            return PiperCapabilities(
                jniLoaded = false,
                loadError = loadErrorMessage
            )
        }
        return runCatching {
            val json = JSONObject(nativeGetPiperCapabilities())
            PiperCapabilities(
                jniLoaded = json.optBoolean("jniLoaded", true),
                onnxLinked = json.optBoolean("onnxLinked", false),
                voiceLoaded = json.optBoolean("voiceLoaded", false),
                loadedVoicePath = json.optString("loadedVoicePath", ""),
                sampleRate = json.optInt("sampleRate", 22050)
            )
        }.getOrElse { err ->
            PiperCapabilities(jniLoaded = libraryLoaded, loadError = err.message)
        }
    }

    suspend fun loadVoiceFromSaf(
        context: Context,
        onnxUri: Uri,
        onnxFileName: String,
        configJsonUri: Uri?
    ): Result<PiperCapabilities> = withContext(Dispatchers.IO) {
        runCatching {
            val voicesDir = File(context.filesDir, "piper_voices").apply { mkdirs() }
            val onnxFile = File(voicesDir, onnxFileName)
            context.contentResolver.openInputStream(onnxUri)?.use { input ->
                onnxFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Не удалось прочитать файл голоса .onnx")

            val parsedConfig = if (configJsonUri != null) {
                val rawJson = context.contentResolver.openInputStream(configJsonUri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                parsePiperConfig(rawJson)
            } else {
                PiperVoiceConfig()
            }
            currentConfig = parsedConfig

            if (libraryLoaded) {
                val loaded = nativeLoadVoice(onnxFile.absolutePath, parsedConfig.sampleRate)
                if (!loaded) {
                    throw IllegalStateException("ONNX Runtime не смог загрузить модель $onnxFileName")
                }
            }
            getCapabilities()
        }
    }

    fun unloadVoice() {
        if (libraryLoaded) {
            nativeUnloadVoice()
        }
    }

    fun stopPlayback() {
        stopRequested.set(true)
        val track = activeTrack
        if (track != null) {
            runCatching { track.pause() }
            runCatching { track.flush() }
            runCatching { track.stop() }
        }
    }

    suspend fun synthesizeAndPlay(
        text: String,
        speechRate: Float,
        speakerId: Int,
        onAmplitude: (Float) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        stopRequested.set(false)
        val caps = getCapabilities()
        if (!caps.jniLoaded || !caps.onnxLinked || !caps.voiceLoaded) {
            return@withContext false
        }

        val ids = textToPhonemeIds(text, currentConfig.phonemeIdMap)
        if (ids.isEmpty() || stopRequested.get()) return@withContext false

        val effectiveLengthScale = (currentConfig.lengthScale / speechRate.coerceIn(0.6f, 1.8f))
            .coerceIn(0.45f, 1.8f)

        val pcm = nativeSynthesizePcm(
            phonemeIds = ids,
            lengthScale = effectiveLengthScale,
            noiseScale = currentConfig.noiseScale,
            noiseW = currentConfig.noiseW,
            speakerId = speakerId.toLong()
        )
        if (pcm.isEmpty() || stopRequested.get()) return@withContext false

        playPcmAudio(pcm, currentConfig.sampleRate, onAmplitude)
        true
    }

    private fun playPcmAudio(
        pcm: ShortArray,
        sampleRate: Int,
        onAmplitude: (Float) -> Unit
    ) {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        activeTrack = track
        try {
            track.play()
            val chunkSize = 1024
            var offset = 0
            while (offset < pcm.size && !stopRequested.get()) {
                val count = minOf(chunkSize, pcm.size - offset)
                val written = track.write(pcm, offset, count)
                if (written < 0) break
                var peak = 0
                for (i in offset until offset + count) {
                    val sample = abs(pcm[i].toInt())
                    if (sample > peak) peak = sample
                }
                onAmplitude((peak / 32767f).coerceIn(0f, 1f))
                offset += count
            }
            onAmplitude(0f)
        } finally {
            if (activeTrack === track) activeTrack = null
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun parsePiperConfig(rawJson: String): PiperVoiceConfig {
        if (rawJson.isBlank()) return PiperVoiceConfig()
        return runCatching {
            val root = JSONObject(rawJson)
            val audio = root.optJSONObject("audio")
            val inference = root.optJSONObject("inference")
            val phonemeMapObj = root.optJSONObject("phoneme_id_map")

            val map = mutableMapOf<String, LongArray>()
            if (phonemeMapObj != null) {
                val keys = phonemeMapObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = phonemeMapObj.optJSONArray(key) ?: continue
                    val ids = LongArray(arr.length()) { idx -> arr.optLong(idx, 0L) }
                    map[key] = ids
                }
            }

            PiperVoiceConfig(
                sampleRate = audio?.optInt("sample_rate", 22050) ?: 22050,
                noiseScale = inference?.optDouble("noise_scale", 0.667)?.toFloat() ?: 0.667f,
                lengthScale = inference?.optDouble("length_scale", 1.0)?.toFloat() ?: 1.0f,
                noiseW = inference?.optDouble("noise_w", 0.8)?.toFloat() ?: 0.8f,
                phonemeIdMap = map
            )
        }.getOrDefault(PiperVoiceConfig())
    }

    private fun textToPhonemeIds(text: String, phonemeMap: Map<String, LongArray>): LongArray {
        val result = mutableListOf<Long>()
        val bos = phonemeMap["^"]?.firstOrNull() ?: 1L
        val pad = phonemeMap["_"]?.firstOrNull() ?: 0L
        val eos = phonemeMap["$"]?.firstOrNull() ?: 2L

        result.add(bos)
        result.add(pad)
        for (ch in text.lowercase()) {
            val key = ch.toString()
            val mapped = phonemeMap[key] ?: phonemeMap[cyrillicApprox(ch)]
            if (mapped != null) {
                for (id in mapped) {
                    result.add(id)
                    result.add(pad)
                }
            } else if (ch == ' ') {
                val spaceId = phonemeMap[" "]?.firstOrNull() ?: 3L
                result.add(spaceId)
                result.add(pad)
            }
        }
        result.add(eos)
        return result.toLongArray()
    }

    private fun cyrillicApprox(ch: Char): String = when (ch) {
        'а' -> "a"
        'б' -> "b"
        'в' -> "v"
        'г' -> "ɡ"
        'д' -> "d"
        'е', 'э' -> "e"
        'ё' -> "o"
        'ж' -> "ʐ"
        'з' -> "z"
        'и', 'ы' -> "i"
        'й' -> "j"
        'к' -> "k"
        'л' -> "l"
        'м' -> "m"
        'н' -> "n"
        'о' -> "o"
        'п' -> "p"
        'р' -> "r"
        'с' -> "s"
        'т' -> "t"
        'у' -> "u"
        'ф' -> "f"
        'х' -> "x"
        'ц' -> "t"
        'ч' -> "t"
        'ш', 'щ' -> "ʂ"
        else -> ch.toString()
    }
}
