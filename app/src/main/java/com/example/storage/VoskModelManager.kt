package com.example.storage

import android.content.Context
import com.example.model.DownloadProgressState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Downloads, verifies (streaming SHA-256), safely unpacks (Zip Slip protected),
 * and manages the offline Vosk Russian STT model (`vosk-model-small-ru-0.22`).
 */
object VoskModelManager {

    const val VOSK_MODEL_ID = "vosk-model-small-ru-0.22"
    const val VOSK_MODEL_NAME = "Vosk Small RU 0.22"
    const val VOSK_MODEL_URL = "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip"
    const val VOSK_MODEL_SHA256 =
        "961d5ff98a17f4aa6de69864d0aa71fa5bac682301d2b5d17a3f24c5c99a46d4"
    const val VOSK_SIZE_LABEL = "~45 МБ"
    const val VOSK_ARCHIVE_ROOT_PREFIX = "vosk-model-small-ru-0.22/"
    private const val STREAM_BUFFER_SIZE = 64 * 1024
    private const val MAX_EXTRACTED_BYTES = 250L * 1024L * 1024L // 250 MB safety limit for ~45 MB archive

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getInstallDir(context: Context): File {
        return File(File(context.filesDir, "vosk_models"), VOSK_MODEL_ID)
    }

    fun isModelInstalled(dir: File): Boolean {
        return dir.isDirectory &&
            File(dir, "am").isDirectory &&
            File(dir, "conf").isDirectory
    }

    fun isModelInstalled(context: Context): Boolean {
        return isModelInstalled(getInstallDir(context))
    }

    fun deleteInstalledModel(context: Context): Boolean {
        val targetDir = getInstallDir(context)
        return if (targetDir.exists()) targetDir.deleteRecursively() else true
    }

    suspend fun downloadAndInstall(
        context: Context,
        onProgress: (DownloadProgressState) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val targetDir = getInstallDir(context)
        val parentDir = targetDir.parentFile ?: context.filesDir
        parentDir.mkdirs()
        val tempZip = File(context.cacheDir, "$VOSK_MODEL_ID.zip.tmp")
        val stagingDir = File(parentDir, ".${VOSK_MODEL_ID}_staging")

        try {
            if (tempZip.exists()) tempZip.delete()
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            onProgress(
                DownloadProgressState(
                    modelId = VOSK_MODEL_ID,
                    bytesRead = 0L,
                    totalBytes = -1L,
                    statusText = "Подключение к alphacephei.com..."
                )
            )

            val request = Request.Builder()
                .url(VOSK_MODEL_URL)
                .header("User-Agent", "SovereignShell-Android/8.1")
                .build()

            val computedSha = downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}: ${response.message}")
                }
                val body = response.body ?: throw IllegalStateException("Пустой ответ от сервера")
                val totalBytes = body.contentLength()
                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(STREAM_BUFFER_SIZE)
                var bytesReadTotal = 0L
                var lastUpdateMs = 0L

                FileOutputStream(tempZip).use { out ->
                    body.byteStream().use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            bytesReadTotal += read

                            val now = System.currentTimeMillis()
                            if (now - lastUpdateMs >= 150L) {
                                lastUpdateMs = now
                                val mbRead = bytesReadTotal / (1024.0 * 1024.0)
                                val status = if (totalBytes > 0L) {
                                    val mbTotal = totalBytes / (1024.0 * 1024.0)
                                    val pct = ((bytesReadTotal * 100L) / totalBytes).toInt()
                                    String.format("Скачивание: %.1f / %.1f МБ (%d%%)", mbRead, mbTotal, pct)
                                } else {
                                    String.format("Скачивание: %.1f МБ", mbRead)
                                }
                                onProgress(
                                    DownloadProgressState(
                                        modelId = VOSK_MODEL_ID,
                                        bytesRead = bytesReadTotal,
                                        totalBytes = totalBytes,
                                        statusText = status
                                    )
                                )
                            }
                        }
                        out.flush()
                    }
                }
                digest.digest().joinToString("") { "%02x".format(it) }
            }

            currentCoroutineContext().ensureActive()

            onProgress(
                DownloadProgressState(
                    modelId = VOSK_MODEL_ID,
                    bytesRead = tempZip.length(),
                    totalBytes = tempZip.length(),
                    statusText = "Проверка SHA-256 архива..."
                )
            )

            if (!computedSha.equals(VOSK_MODEL_SHA256, ignoreCase = true)) {
                tempZip.delete()
                throw SecurityException(
                    "Ошибка SHA-256 архива Vosk! Ожидался: ${VOSK_MODEL_SHA256.take(16)}..., получен: ${computedSha.take(16)}..."
                )
            }

            onProgress(
                DownloadProgressState(
                    modelId = VOSK_MODEL_ID,
                    bytesRead = tempZip.length(),
                    totalBytes = tempZip.length(),
                    statusText = "Распаковка модели (am, conf, graph, ivector)..."
                )
            )

            extractZipSafely(
                zipFile = tempZip,
                targetDir = stagingDir,
                stripRootPrefix = VOSK_ARCHIVE_ROOT_PREFIX
            )

            if (!isModelInstalled(stagingDir)) {
                throw IllegalStateException("Архив распакован некорректно: не найдены папки am и conf")
            }

            if (targetDir.exists()) {
                targetDir.deleteRecursively()
            }
            if (!stagingDir.renameTo(targetDir)) {
                stagingDir.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()
            }

            onProgress(
                DownloadProgressState(
                    modelId = VOSK_MODEL_ID,
                    bytesRead = tempZip.length(),
                    totalBytes = tempZip.length(),
                    statusText = "Установлено • SHA-256 подтверждён (${computedSha.take(12)}...)",
                    isRunning = false,
                    isComplete = true,
                    verifiedSha256 = computedSha
                )
            )
            Result.success(computedSha)
        } catch (t: Throwable) {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            Result.failure(t)
        } finally {
            if (tempZip.exists()) {
                tempZip.delete()
            }
        }
    }

    /**
     * Streams SHA-256 computation for a local file without loading the full file into RAM.
     */
    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(STREAM_BUFFER_SIZE)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Safely extracts a ZIP archive using ZipInputStream with strict Zip Slip protection
     * and strips the single archive root folder (e.g. `vosk-model-small-ru-0.22/`).
     */
    fun extractZipSafely(
        zipFile: File,
        targetDir: File,
        stripRootPrefix: String = VOSK_ARCHIVE_ROOT_PREFIX,
        maxExtractedBytes: Long = MAX_EXTRACTED_BYTES
    ) {
        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }
        val targetCanonical = targetDir.canonicalPath
        val targetCanonicalPrefix = if (targetCanonical.endsWith(File.separator)) {
            targetCanonical
        } else {
            targetCanonical + File.separator
        }

        val normalizedStrip = stripRootPrefix.trimStart('/', '\\')
        var totalWritten = 0L
        val buffer = ByteArray(STREAM_BUFFER_SIZE)

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                try {
                    val rawName = entry.name.replace('\\', '/')
                    if (rawName.startsWith("__MACOSX/")) {
                        continue
                    }

                    // Validate against absolute paths or raw traversal before stripping
                    if (rawName.startsWith("/")) {
                        throw SecurityException("Небезопасный абсолютный путь в архиве: ${entry.name}")
                    }

                    val relativeName = if (normalizedStrip.isNotEmpty() && rawName.startsWith(normalizedStrip)) {
                        rawName.removePrefix(normalizedStrip)
                    } else {
                        rawName
                    }

                    if (relativeName.isBlank() || relativeName == "./" || relativeName == ".") {
                        continue
                    }

                    val outFile = File(targetDir, relativeName)
                    val outCanonical = outFile.canonicalPath
                    if (outCanonical != targetCanonical && !outCanonical.startsWith(targetCanonicalPrefix)) {
                        throw SecurityException("Обнаружен небезопасный путь в архиве (Zip Slip): ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        if (!outFile.exists() && !outFile.mkdirs()) {
                            throw IllegalStateException("Не удалось создать директорию: ${outFile.name}")
                        }
                    } else {
                        val parent = outFile.parentFile
                        if (parent != null && !parent.exists() && !parent.mkdirs()) {
                            throw IllegalStateException("Не удалось создать директорию: ${parent.name}")
                        }
                        FileOutputStream(outFile).use { fos ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read == -1) break
                                totalWritten += read
                                if (totalWritten > maxExtractedBytes) {
                                    throw SecurityException("Превышен безопасный лимит размера распакованного архива")
                                }
                                fos.write(buffer, 0, read)
                            }
                            fos.flush()
                        }
                    }
                } finally {
                    zis.closeEntry()
                }
            }
        }
    }
}
