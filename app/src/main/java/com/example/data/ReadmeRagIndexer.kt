package com.example.data

import com.example.model.MemoryEntry

/**
 * Splits a Markdown README into concise, searchable chunks (`source = "readme"`)
 * suitable for lightweight keyword RAG in SQLite `memory.db` without bloating prompts.
 */
object ReadmeRagIndexer {

    const val README_SOURCE = "readme"

    fun chunkMarkdown(
        markdown: String,
        maxChunkChars: Int = 520,
        nowMs: Long = System.currentTimeMillis()
    ): List<MemoryEntry> {
        if (markdown.isBlank()) return emptyList()

        // Strip large ascii directory trees / bash code blocks only partially: keep short snippets useful
        val normalized = markdown
            .replace("\r\n", "\n")
            .replace(Regex("```text[\\s\\S]*?```"), "")

        val sections = mutableListOf<Pair<String, String>>()
        var currentHeading = "Sovereign Shell"
        val bodyBuf = StringBuilder()

        fun flushSection() {
            val text = bodyBuf.toString().trim()
            bodyBuf.setLength(0)
            if (text.length >= 24) {
                sections.add(currentHeading to text)
            }
        }

        for (rawLine in normalized.lineSequence()) {
            val line = rawLine.trimEnd()
            if (line.startsWith("#")) {
                flushSection()
                currentHeading = line.trimStart('#', ' ').trim().ifBlank { "Sovereign Shell" }
                continue
            }
            if (line.trim() == "---") {
                flushSection()
                continue
            }
            bodyBuf.append(line).append('\n')
        }
        flushSection()

        val entries = mutableListOf<MemoryEntry>()
        var chunkIndex = 0
        for ((heading, body) in sections) {
            val paragraphs = body
                .split(Regex("\n\\s*\n"))
                .map { cleanParagraph(it) }
                .filter { it.length >= 20 }

            val acc = StringBuilder()
            fun emitAcc() {
                val text = acc.toString().trim()
                acc.setLength(0)
                if (text.length < 20) return
                chunkIndex += 1
                entries.add(
                    MemoryEntry(
                        id = "readme_${chunkIndex.toString().padStart(3, '0')}",
                        title = heading.take(64),
                        content = text,
                        source = README_SOURCE,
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
                    // Break oversized paragraph cleanly by lines/sentences
                    val pieces = para.chunked(maxChunkChars)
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
        return entries
    }

    private fun cleanParagraph(raw: String): String {
        return raw
            .replace(Regex("```[a-zA-Z0-9]*"), "")
            .replace("```", "")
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
