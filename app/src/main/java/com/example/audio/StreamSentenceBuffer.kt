package com.example.audio

/**
 * Incremental streaming text filter and sentence splitter for real-time TTS.
 * - Strips <think>...</think> reasoning blocks even when split across token chunks.
 * - Strips bracketed system tags like [...] and special LLM control tokens.
 * - Emits complete sentences on '.', '!', '?', or '\n' while guarding against
 *   abbreviations (т.е., e.g., др., стр.) and decimals/times (10.00, 3.14).
 */
class StreamSentenceBuffer(
    private val minSentenceChars: Int = 6
) {
    private val rawAccum = StringBuilder()
    private val sentenceBuf = StringBuilder()

    private var insideThink = false
    private var insideBracketTag = false

    private val commonAbbreviations = setOf(
        "т.е", "т.д", "т.п", "т.к", "др", "пр", "см", "стр", "г", "гг",
        "ул", "д", "кв", "руб", "коп", "мин", "сек", "ч", "ср", "в", "н",
        "e.g", "i.e", "etc", "vs", "mr", "mrs", "ms", "dr", "prof", "fig",
        "no", "st", "approx", "vol"
    )

    fun append(chunk: String): List<String> {
        if (chunk.isEmpty()) return emptyList()
        rawAccum.append(chunk)
        val emitted = mutableListOf<String>()

        var i = 0
        while (i < rawAccum.length) {
            if (insideThink) {
                val closeIdx = rawAccum.indexOf(THINK_CLOSE, startIndex = i)
                if (closeIdx >= 0) {
                    insideThink = false
                    i = closeIdx + THINK_CLOSE.length
                    continue
                }
                // Keep trailing tail in case </think> is split across chunks
                val keepFrom = maxOf(i, rawAccum.length - (THINK_CLOSE.length - 1))
                val tail = rawAccum.substring(keepFrom)
                rawAccum.setLength(0)
                rawAccum.append(tail)
                return emitted
            }

            if (insideBracketTag) {
                val closeIdx = rawAccum.indexOf(']', startIndex = i)
                if (closeIdx >= 0) {
                    insideBracketTag = false
                    i = closeIdx + 1
                    continue
                }
                rawAccum.setLength(0)
                return emitted
            }

            val ch = rawAccum[i]
            if (ch == '<') {
                // Check for <think> or special LLM stop/turn tokens
                val remaining = rawAccum.substring(i)
                val matchedSpecial = SPECIAL_TOKENS.firstOrNull { remaining.startsWith(it, ignoreCase = true) }
                if (matchedSpecial != null) {
                    if (matchedSpecial.equals(THINK_OPEN, ignoreCase = true)) {
                        insideThink = true
                    }
                    i += matchedSpecial.length
                    continue
                }
                // If remaining could be a partial prefix of a special token, wait for more chars
                if (SPECIAL_TOKENS.any { token ->
                        token.length > remaining.length && token.startsWith(remaining, ignoreCase = true)
                    }
                ) {
                    rawAccum.setLength(0)
                    rawAccum.append(remaining)
                    return emitted
                }
            }

            if (ch == '[') {
                insideBracketTag = true
                i += 1
                continue
            }

            sentenceBuf.append(ch)
            i += 1

            if (ch == '\n') {
                emitIfReady(emitted, force = true)
            } else if (ch == '!' || ch == '?') {
                // Peek if another delimiter follows immediately (e.g. "?!", "!!")
                if (i < rawAccum.length && rawAccum[i] !in charArrayOf('!', '?', '.')) {
                    emitIfReady(emitted, force = false)
                }
            } else if (ch == '.') {
                // Wait for next character to distinguish decimals ("10.00"), ellipsis ("..."), and abbreviations
                if (i >= rawAccum.length) {
                    // Keep the dot in rawAccum tail so the next chunk can disambiguate
                    sentenceBuf.deleteCharAt(sentenceBuf.length - 1)
                    rawAccum.setLength(0)
                    rawAccum.append('.')
                    return emitted
                }
                val next = rawAccum[i]
                if (next.isWhitespace()) {
                    if (!isAbbreviationOrInitial(sentenceBuf) && !isDecimalBeforeDot(sentenceBuf, next)) {
                        emitIfReady(emitted, force = false)
                    }
                }
            }
        }

        rawAccum.setLength(0)
        return emitted
    }

    fun flush(): String? {
        if (rawAccum.isNotEmpty() && !insideThink && !insideBracketTag) {
            val tail = rawAccum.toString()
            rawAccum.setLength(0)
            if (tail == "." || !SPECIAL_TOKENS.any { tail.equals(it, ignoreCase = true) }) {
                sentenceBuf.append(tail)
            }
        } else {
            rawAccum.setLength(0)
        }
        val cleaned = normalizeWhitespace(sentenceBuf.toString())
        sentenceBuf.setLength(0)
        return cleaned.takeIf { it.isNotBlank() }
    }

    fun reset() {
        rawAccum.setLength(0)
        sentenceBuf.setLength(0)
        insideThink = false
        insideBracketTag = false
    }

    private fun emitIfReady(out: MutableList<String>, force: Boolean) {
        val cleaned = normalizeWhitespace(sentenceBuf.toString())
        if (cleaned.isEmpty()) {
            sentenceBuf.setLength(0)
            return
        }
        if (force || cleaned.length >= minSentenceChars) {
            out.add(cleaned)
            sentenceBuf.setLength(0)
        }
    }

    private fun isDecimalBeforeDot(buf: StringBuilder, next: Char): Boolean {
        if (buf.length < 2) return false
        val beforeDot = buf[buf.length - 2]
        return beforeDot.isDigit() && next.isDigit()
    }

    private fun isAbbreviationOrInitial(buf: StringBuilder): Boolean {
        // buf ends with '.'
        if (buf.length < 2) return true
        // Ellipsis "..."
        if (buf.length >= 3 && buf[buf.length - 2] == '.' && buf[buf.length - 3] == '.') {
            return false
        }
        // Extract the last token before the trailing dot
        var start = buf.length - 2
        while (start >= 0 && !buf[start].isWhitespace() && buf[start] !in charArrayOf('(', '"', '«', '—', '-')) {
            start -= 1
        }
        val token = buf.substring(start + 1, buf.length - 1).lowercase()
        if (token.isEmpty()) return true
        // Single uppercase/cyrillic initial like "А." or "J."
        if (token.length == 1 && token[0].isLetter()) return true
        // Numeric list item like "1." or "10."
        if (token.all { it.isDigit() }) return true
        // Multi-part abbreviation like "т.е" or "e.g"
        if (token in commonAbbreviations) return true
        if (token.contains('.') && token.split('.').all { it.length <= 2 }) return true
        return false
    }

    private fun normalizeWhitespace(input: String): String {
        return input
            .replace(Regex("[\\t\\r\\n]+"), " ")
            .replace(Regex(" {2,}"), " ")
            .trim()
    }

    companion object {
        private const val THINK_OPEN = "<think>"
        private const val THINK_CLOSE = "</think>"

        private val SPECIAL_TOKENS = listOf(
            "<think>",
            "</think>",
            "<end_of_turn>",
            "<start_of_turn>",
            "<|im_end|>",
            "<|im_start|>",
            "<|eot_id|>",
            "</s>"
        )
    }
}
