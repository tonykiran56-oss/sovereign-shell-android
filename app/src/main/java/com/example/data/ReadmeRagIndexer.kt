package com.example.data

import com.example.model.MemoryEntry
import java.util.Locale

/**
 * Splits Markdown, plain text, and code into concise, searchable chunks for SQLite `memory.db`:
 *  - Splits Markdown on headings (`^#+ `) first, keeping fenced code blocks intact (`source = "code"`).
 *  - Splits regular prose paragraphs on blank lines (`\n\n`).
 *  - Supports per-document sources: `"readme"`, `"commands"`, `"notes"`, `"code"`, `"file:<name>"`.
 */
object ReadmeRagIndexer {

    const val README_SOURCE = "readme"
    const val COMMANDS_SOURCE = "commands"
    const val NOTES_SOURCE = "notes"
    const val CODE_SOURCE = "code"
    const val FILE_SOURCE_PREFIX = "file:"

    fun isRagSource(source: String): Boolean {
        val lower = source.trim().lowercase(Locale.ROOT)
        return lower == README_SOURCE ||
            lower == COMMANDS_SOURCE ||
            lower == NOTES_SOURCE ||
            lower == CODE_SOURCE ||
            lower.startsWith(FILE_SOURCE_PREFIX)
    }

    fun sourceDisplayName(source: String): String {
        val clean = source.trim()
        val lower = clean.lowercase(Locale.ROOT)
        return when {
            lower == README_SOURCE -> "README.md"
            lower == COMMANDS_SOURCE -> "commands"
            lower == NOTES_SOURCE -> "notes"
            lower == CODE_SOURCE -> "Блоки кода (```)"
            lower.startsWith(FILE_SOURCE_PREFIX) -> clean.substring(FILE_SOURCE_PREFIX.length).ifBlank { clean }
            else -> clean
        }
    }

    fun sourceSortOrder(source: String): Int {
        val lower = source.trim().lowercase(Locale.ROOT)
        return when {
            lower == README_SOURCE -> 0
            lower == COMMANDS_SOURCE -> 1
            lower == NOTES_SOURCE -> 2
            lower == CODE_SOURCE -> 3
            lower.startsWith(FILE_SOURCE_PREFIX) -> 4
            else -> 5
        }
    }

    fun chunkIdPrefixForSource(source: String): String {
        val safe = source.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-zа-яё0-9]+"), "_")
            .trim('_')
            .ifBlank { "doc" }
        return safe.take(40)
    }

    /**
     * Smart Markdown chunking:
     *  1. Strips large ` ```text ` directory trees (preserves prompt budget).
     *  2. Splits by Markdown headings (`^#+ `) and horizontal rules (`---`).
     *  3. Extracts fenced code blocks (```` ```lang ... ``` ````) intact as separate chunks (`source = "code"`).
     *  4. Splits prose sections by blank lines (`\n\n`) under the given [source].
     */
    fun chunkMarkdown(
        markdown: String,
        maxChunkChars: Int = 520,
        nowMs: Long = System.currentTimeMillis(),
        source: String = README_SOURCE,
        idPrefix: String = chunkIdPrefixForSource(source),
        maxCodeChunkChars: Int = 1100
    ): List<MemoryEntry> {
        if (markdown.isBlank()) return emptyList()

        val normalized = markdown
            .replace("\r\n", "\n")
            .replace(Regex("```text[\\s\\S]*?```"), "")

        val headingRegex = Regex("^#{1,6}\\s+.*$")
        val fenceOpenRegex = Regex("^```([a-zA-Z0-9_+-]*).*$")

        val entries = mutableListOf<MemoryEntry>()
        var textChunkIndex = 0
        var codeChunkIndex = 0

        var currentHeading = sourceDisplayName(source)
        val textBuf = StringBuilder()
        val codeBuf = StringBuilder()
        var inCodeBlock = false
        var currentCodeLang = ""

        fun flushTextSection() {
            val rawSection = textBuf.toString().trim()
            textBuf.setLength(0)
            if (rawSection.length < 24) return

            val paragraphs = rawSection
                .split(Regex("\n\\s*\n"))
                .map { cleanParagraph(it) }
                .filter { it.length >= 20 }

            val acc = StringBuilder()
            fun emitAcc() {
                val text = acc.toString().trim()
                acc.setLength(0)
                if (text.length < 20) return
                textChunkIndex += 1
                entries.add(
                    MemoryEntry(
                        id = "${idPrefix}_${textChunkIndex.toString().padStart(3, '0')}",
                        title = currentHeading.take(64),
                        content = text,
                        source = source,
                        timestamp = nowMs,
                        updatedAt = nowMs
                    )
                )
            }

            for (para in paragraphs) {
                if (acc.isNotEmpty() && acc.length + para.length + 1 > maxChunkChars) {
                    emitAcc()
                }
                if (para.length > maxChunkChars) {
                    val pieces = splitByLinesOrSize(para, maxChunkChars)
                    for (piece in pieces) {
                        if (acc.isNotEmpty()) emitAcc()
                        acc.append(piece.trim())
                        emitAcc()
                    }
                } else {
                    if (acc.isNotEmpty()) acc.append('\n')
                    acc.append(para)
                }
            }
            emitAcc()
        }

        fun flushCodeBlock() {
            val rawCode = codeBuf.toString().trim()
            codeBuf.setLength(0)
            val lang = currentCodeLang
            currentCodeLang = ""
            if (rawCode.length < 12) return

            val label = if (lang.isNotBlank()) "$currentHeading [$lang]" else "$currentHeading [code]"
            val pieces = if (rawCode.length > maxCodeChunkChars) {
                splitByLinesOrSize(rawCode, maxCodeChunkChars)
            } else {
                listOf(rawCode)
            }
            for (piece in pieces) {
                codeChunkIndex += 1
                val wrapped = if (lang.isNotBlank()) "```$lang\n$piece\n```" else "```\n$piece\n```"
                entries.add(
                    MemoryEntry(
                        id = "${idPrefix}_code_${codeChunkIndex.toString().padStart(3, '0')}",
                        title = label.take(64),
                        content = wrapped,
                        source = CODE_SOURCE,
                        timestamp = nowMs,
                        updatedAt = nowMs
                    )
                )
            }
        }

        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trimEnd()
            val trimmed = line.trim()

            if (!inCodeBlock) {
                val fenceMatch = fenceOpenRegex.matchEntire(trimmed)
                if (fenceMatch != null) {
                    flushTextSection()
                    inCodeBlock = true
                    currentCodeLang = fenceMatch.groupValues[1].trim()
                    continue
                }
                if (headingRegex.matches(trimmed)) {
                    flushTextSection()
                    currentHeading = trimmed.trimStart('#', ' ').trim().ifBlank { sourceDisplayName(source) }
                    continue
                }
                if (trimmed == "---") {
                    flushTextSection()
                    continue
                }
                textBuf.append(line).append('\n')
            } else {
                if (trimmed == "```") {
                    inCodeBlock = false
                    flushCodeBlock()
                } else {
                    codeBuf.append(line).append('\n')
                }
            }
        }

        if (inCodeBlock) {
            flushCodeBlock()
        } else {
            flushTextSection()
        }

        return entries
    }

    /**
     * Chunks raw code files (e.g., `.py`) without breaking top-level functions/classes when possible.
     */
    fun chunkCodeFile(
        code: String,
        fileName: String,
        source: String,
        maxChunkChars: Int = 900,
        nowMs: Long = System.currentTimeMillis()
    ): List<MemoryEntry> {
        if (code.isBlank()) return emptyList()
        val idPrefix = chunkIdPrefixForSource(source)
        val normalized = code.replace("\r\n", "\n").trim()
        val boundaryRegex = Regex("^(def |async def |class |fun |object )", RegexOption.MULTILINE)

        val blocks = mutableListOf<String>()
        val acc = StringBuilder()
        for (line in normalized.lineSequence()) {
            val isBoundary = boundaryRegex.containsMatchIn(line) && acc.isNotEmpty()
            if (isBoundary && acc.length >= 40) {
                blocks.add(acc.toString().trimEnd())
                acc.setLength(0)
            }
            if (acc.isNotEmpty()) acc.append('\n')
            acc.append(line)
        }
        if (acc.isNotEmpty()) blocks.add(acc.toString().trimEnd())

        val entries = mutableListOf<MemoryEntry>()
        var idx = 0
        for (block in blocks) {
            val pieces = if (block.length > maxChunkChars) {
                splitByLinesOrSize(block, maxChunkChars)
            } else {
                listOf(block)
            }
            for (piece in pieces) {
                val trimmed = piece.trim()
                if (trimmed.length < 16) continue
                idx += 1
                val firstSig = trimmed.lineSequence().firstOrNull()?.trim()?.take(40).orEmpty()
                val title = if (firstSig.isNotBlank()) "$fileName: $firstSig" else fileName
                entries.add(
                    MemoryEntry(
                        id = "${idPrefix}_code_${idx.toString().padStart(3, '0')}",
                        title = title.take(64),
                        content = trimmed,
                        source = source,
                        timestamp = nowMs,
                        updatedAt = nowMs
                    )
                )
            }
        }
        return entries
    }

    private fun splitByLinesOrSize(text: String, maxChars: Int): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        for (line in text.lineSequence()) {
            if (line.length > maxChars) {
                if (current.isNotEmpty()) {
                    result.add(current.toString().trimEnd())
                    current.setLength(0)
                }
                result.addAll(line.chunked(maxChars))
                continue
            }
            if (current.isNotEmpty() && current.length + line.length + 1 > maxChars) {
                result.add(current.toString().trimEnd())
                current.setLength(0)
            }
            if (current.isNotEmpty()) current.append('\n')
            current.append(line)
        }
        if (current.isNotEmpty()) {
            result.add(current.toString().trimEnd())
        }
        return result
    }

    private fun cleanParagraph(raw: String): String {
        return raw
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("^\\s*\\|\\s*[-:| ]+\\|\\s*$", RegexOption.MULTILINE), "")
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
            .trim()
    }
}
