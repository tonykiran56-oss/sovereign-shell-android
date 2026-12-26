package com.example.storage

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.ReadmeRagIndexer
import com.example.model.AttachedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

/**
 * Safely reads user-selected documents via SAF for:
 *  - Scenario 1: Active temporary chat context (truncated to ~2800 chars for 3B models)
 *  - Scenario 2: Persistent README/docs RAG indexing
 *  - Scenario 3: Forwarding heavy binary files (.pdf, .docx, .xlsx, .zip) to PC Agent /api/v1/file
 */
object FileAttachmentHelper {

    const val ACTIVE_FILE_MAX_CHARS = 2800
    const val MAX_ACTIVE_FILE_RAW_CHARS = 24000 // Safe upper bound before ContextBudgetManager trims to n_ctx
    const val MAX_LOCAL_TEXT_BYTES = 1024 * 1024 // 1 MB safety cap for local UTF-8 read
    const val MAX_PC_UPLOAD_BYTES = 12 * 1024 * 1024 // 12 MB upload cap for PC Agent

    private val LOCAL_TEXT_EXTENSIONS = setOf(
        "md", "markdown", "txt", "py", "json", "yaml", "yml",
        "kt", "java", "js", "ts", "sh", "csv", "log", "xml",
        "toml", "ini", "cfg", "sql"
    )

    private val PC_ONLY_EXTENSIONS = setOf(
        "pdf", "docx", "doc", "xlsx", "xls", "pptx", "zip"
    )

    fun extensionOf(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        return if (dot in 0 until fileName.lastIndex) {
            fileName.substring(dot + 1).lowercase(Locale.ROOT)
        } else {
            ""
        }
    }

    fun isLocalTextFile(fileName: String): Boolean {
        val ext = extensionOf(fileName)
        return ext.isEmpty() || ext in LOCAL_TEXT_EXTENSIONS
    }

    fun requiresPcParser(fileName: String): Boolean {
        return extensionOf(fileName) in PC_ONLY_EXTENSIONS
    }

    fun guessMimeType(fileName: String): String = when (extensionOf(fileName)) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "zip" -> "application/zip"
        "md", "markdown" -> "text/markdown"
        "py" -> "text/x-python"
        "json" -> "application/json"
        else -> "text/plain"
    }

    fun queryDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)?.trim()
                        if (!name.isNullOrBlank()) return sanitizeFileName(name)
                    }
                }
            }
        }
        val fallback = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')
        return sanitizeFileName(fallback.orEmpty().ifBlank { "document.txt" })
    }

    fun sanitizeFileName(raw: String): String {
        val base = raw
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .trim()
        return base.ifBlank { "document.txt" }.take(80)
    }

    fun sanitizeRagSourceFromFileName(fileName: String): String {
        val clean = sanitizeFileName(fileName)
        val lower = clean.lowercase(Locale.ROOT)
        val stem = lower.substringBeforeLast('.')
        return when {
            lower == "readme.md" || lower == "readme.txt" || stem == "readme" -> ReadmeRagIndexer.README_SOURCE
            stem == "commands" || stem == "command" -> ReadmeRagIndexer.COMMANDS_SOURCE
            stem == "notes" || stem == "note" -> ReadmeRagIndexer.NOTES_SOURCE
            else -> {
                val safeTag = lower.replace(Regex("[^a-zа-яё0-9._-]+"), "_").trim('_').ifBlank { "doc" }
                "${ReadmeRagIndexer.FILE_SOURCE_PREFIX}$safeTag"
            }
        }
    }

    fun truncateForActiveContext(
        fileName: String,
        rawText: String,
        maxChars: Int = MAX_ACTIVE_FILE_RAW_CHARS,
        parsedViaPc: Boolean = false,
        estimatedTokens: Int = com.example.model.ContextBudgetManager.estimateTokens(rawText.take(maxChars)),
        contextPercent: Int = 0
    ): AttachedFile {
        val normalized = rawText.replace("\r\n", "\n").trim()
        val limit = maxChars.coerceAtLeast(256)
        val truncated = normalized.length > limit
        val finalText = if (truncated) normalized.take(limit).trimEnd() else normalized
        val actualTokens = if (truncated) {
            com.example.model.ContextBudgetManager.estimateTokens(finalText)
        } else {
            estimatedTokens.coerceAtLeast(com.example.model.ContextBudgetManager.estimateTokens(finalText))
        }
        return AttachedFile(
            fileName = sanitizeFileName(fileName),
            text = finalText,
            originalLength = normalized.length,
            truncated = truncated,
            parsedViaPc = parsedViaPc,
            estimatedTokens = actualTokens,
            contextPercent = contextPercent
        )
    }

    fun formatActiveFilePromptBlock(file: AttachedFile): String = buildString {
        append("Контекст из файла ")
        append(file.fileName)
        if (file.truncated) {
            append(" (первые ")
            append(file.text.length)
            append(" из ")
            append(file.originalLength)
            append(" симв.)")
        }
        append(":\n")
        append(file.text)
    }

    suspend fun readBytesWithLimit(
        context: Context,
        uri: Uri,
        maxBytes: Int = MAX_PC_UPLOAD_BYTES
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Не удалось открыть файл")
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        val mb = maxBytes / (1024 * 1024)
                        throw IllegalArgumentException("Файл превышает лимит $mb МБ")
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
        }
    }

    suspend fun readTextFull(
        context: Context,
        uri: Uri,
        maxBytes: Int = MAX_LOCAL_TEXT_BYTES
    ): Result<String> = withContext(Dispatchers.IO) {
        readBytesWithLimit(context, uri, maxBytes).map { bytes ->
            bytes.toString(Charsets.UTF_8).replace("\r\n", "\n")
        }
    }

    suspend fun readTextTruncated(
        context: Context,
        uri: Uri,
        fileName: String,
        maxChars: Int = ACTIVE_FILE_MAX_CHARS
    ): Result<AttachedFile> = withContext(Dispatchers.IO) {
        readTextFull(context, uri, MAX_LOCAL_TEXT_BYTES).map { text ->
            if (text.isBlank()) {
                throw IllegalStateException("Файл пустой")
            }
            truncateForActiveContext(
                fileName = fileName,
                rawText = text,
                maxChars = maxChars,
                parsedViaPc = false
            )
        }
    }
}
