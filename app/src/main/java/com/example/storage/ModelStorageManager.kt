package com.example.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.DownloadProgressState
import com.example.model.GgufModelInfo
import com.example.model.LocalModelFile
import com.example.model.LocalVoiceModelFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class ModelStorageManager(private val context: Context) {

    private val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun persistTreePermission(uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
    }

    fun hasValidTreePermission(treeUriString: String?): Boolean {
        if (treeUriString.isNullOrBlank()) return false
        val uri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return false
        val persisted = context.contentResolver.persistedUriPermissions
        return persisted.any { it.uri == uri && it.isReadPermission && it.isWritePermission }
    }

    fun getFolderDisplayName(treeUriString: String?): String {
        if (treeUriString.isNullOrBlank()) return "Папка не выбрана"
        return runCatching {
            val uri = Uri.parse(treeUriString)
            val docId = DocumentsContract.getTreeDocumentId(uri)
            val cleaned = docId.substringAfter(':', docId)
            cleaned.ifBlank { docId }
        }.getOrElse { treeUriString }
    }

    suspend fun listGgufFiles(treeUriString: String): List<LocalModelFile> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            val results = mutableListOf<LocalModelFile>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val name = cursor.getString(nameIdx) ?: continue
                    if (!name.endsWith(".gguf", ignoreCase = true)) continue
                    val docId = cursor.getString(idIdx)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                    results.add(
                        LocalModelFile(
                            name = name,
                            uriString = docUri.toString(),
                            sizeBytes = size
                        )
                    )
                }
            }
            results.sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    suspend fun listVoiceOnnxFiles(treeUriString: String): List<LocalVoiceModelFile> = withContext(Dispatchers.IO) {
        runCatching {
            val treeUri = Uri.parse(treeUriString)
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            val allDocs = mutableListOf<Triple<String, Uri, Long>>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_SIZE)
                val mimeIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val name = cursor.getString(nameIdx) ?: continue
                    val docId = cursor.getString(idIdx)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                    val size = if (cursor.isNull(sizeIdx)) 0L else cursor.getLong(sizeIdx)
                    allDocs.add(Triple(name, docUri, size))
                }
            }

            val jsonByName = allDocs
                .filter { it.first.endsWith(".onnx.json", ignoreCase = true) || it.first.endsWith(".json", ignoreCase = true) }
                .associate { it.first.lowercase() to it.second.toString() }

            allDocs.filter { it.first.endsWith(".onnx", ignoreCase = true) }
                .map { (name, uri, size) ->
                    val configUri = jsonByName["${name.lowercase()}.json"]
                        ?: jsonByName["${name.substringBeforeLast('.').lowercase()}.json"]
                    LocalVoiceModelFile(
                        name = name,
                        onnxUriString = uri.toString(),
                        configUriString = configUri,
                        sizeBytes = size
                    )
                }
                .sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    suspend fun downloadGgufWithSha256(
        treeUriString: String,
        model: GgufModelInfo,
        onProgress: (DownloadProgressState) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        var createdDocUri: Uri? = null
        try {
            val treeUri = Uri.parse(treeUriString)
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

            onProgress(
                DownloadProgressState(
                    modelId = model.id,
                    bytesRead = 0L,
                    totalBytes = -1L,
                    statusText = "Подключение к серверу..."
                )
            )

            val request = Request.Builder()
                .url(model.url.trim())
                .header("User-Agent", "SovereignShell-Android/1.0")
                .build()

            val call = downloadClient.newCall(request)
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}: ${response.message}")
                }
                val body = response.body ?: throw IllegalStateException("Пустой ответ от сервера")
                val totalBytes = body.contentLength()

                // HuggingFace LFS returns exact 64-hex SHA256 in X-Linked-Etag or ETag
                val headerSha256 = extractSha256Header(
                    response.header("X-Linked-Etag"),
                    response.header("ETag")
                )
                val expectedSha = model.expectedSha256.trim().lowercase().ifBlank {
                    headerSha256.orEmpty()
                }

                // Remove pre-existing file with same display name so SAF doesn't create " (1).gguf"
                deleteIfExists(treeUri, treeDocId, model.fileName)

                val targetUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    "application/octet-stream",
                    model.fileName
                ) ?: throw IllegalStateException("Не удалось создать файл в выбранной папке SAF")
                createdDocUri = targetUri
                val buffer = ByteArray(64 * 1024)
                var bytesReadTotal = 0L
                var lastUpdateMs = 0L

                context.contentResolver.openOutputStream(targetUri, "w")?.use { outStream ->
                    body.byteStream().use { inStream ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = inStream.read(buffer)
                            if (read == -1) break
                            outStream.write(buffer, 0, read)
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
                                        modelId = model.id,
                                        bytesRead = bytesReadTotal,
                                        totalBytes = totalBytes,
                                        statusText = status
                                    )
                                )
                            }
                        }
                        outStream.flush()
                    }
                } ?: throw IllegalStateException("Не удалось открыть поток записи для SAF-файла")

                onProgress(
                    DownloadProgressState(
                        modelId = model.id,
                        bytesRead = bytesReadTotal,
                        totalBytes = totalBytes,
                        statusText = "Проверка SHA256..."
                    )
                )

                val actualSha256 = computeUriSha256(targetUri)

                if (expectedSha.isNotBlank() && !actualSha256.equals(expectedSha, ignoreCase = true)) {
                    runCatching { DocumentsContract.deleteDocument(context.contentResolver, targetUri) }
                    throw SecurityException(
                        "Ошибка SHA256!\nОжидался: ${expectedSha.take(16)}...\nПолучен: ${actualSha256.take(16)}..."
                    )
                }

                onProgress(
                    DownloadProgressState(
                        modelId = model.id,
                        bytesRead = bytesReadTotal,
                        totalBytes = if (totalBytes > 0L) totalBytes else bytesReadTotal,
                        statusText = if (expectedSha.isNotBlank()) {
                            "SHA256 подтверждён (${actualSha256.take(12)}...)"
                        } else {
                            "Скачано, SHA256: ${actualSha256.take(12)}..."
                        },
                        isRunning = false,
                        isComplete = true,
                        verifiedSha256 = actualSha256
                    )
                )
                Result.success(actualSha256)
            }
        } catch (t: Throwable) {
            createdDocUri?.let { uri ->
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }
            }
            Result.failure(t)
        }
    }

    suspend fun computeExistingFileSha256(uriString: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            computeUriSha256(Uri.parse(uriString))
        }
    }

    private suspend fun computeUriSha256(uri: Uri): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        context.contentResolver.openInputStream(uri)?.use { input ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        } ?: throw IllegalStateException("Не удалось прочитать файл для расчёта SHA256")
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun deleteIfExists(treeUri: Uri, treeDocId: String, fileName: String) {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (cursor.getString(nameIdx) == fileName) {
                        val existingId = cursor.getString(idIdx)
                        val existingUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, existingId)
                        DocumentsContract.deleteDocument(context.contentResolver, existingUri)
                    }
                }
            }
        }
    }

    private fun extractSha256Header(vararg headers: String?): String? {
        for (raw in headers) {
            if (raw.isNullOrBlank()) continue
            val cleaned = raw.trim()
                .removePrefix("W/")
                .trim('"')
                .lowercase()
            if (cleaned.length == 64 && cleaned.all { it in '0'..'9' || it in 'a'..'f' }) {
                return cleaned
            }
        }
        return null
    }
}
