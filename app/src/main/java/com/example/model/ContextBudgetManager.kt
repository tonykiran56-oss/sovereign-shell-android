package com.example.model

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Result of dynamic context window budgeting for local llama.cpp / Termux LLM prompts.
 * Strict priority order:
 *  1. System Prompt + active AGENTS.md (100% guaranteed)
 *  2. RAG chunks from memory.db (up to 25% of post-system remainder)
 *  3. Recent conversation history — last 2 messages (up to 20% of post-system remainder)
 *  4. Active attached file (all remaining tokens after P1–P3)
 */
data class ContextBudgetResult(
    val nCtx: Int,
    val reservedOutputTokens: Int,
    val availableCtxTokens: Int,
    val systemPrompt: String,
    val agentsMdRules: String,
    val selectedRagEntries: List<MemoryEntry>,
    val selectedHistory: List<ChatMessage>,
    val activeFileText: String,
    val activeFileTruncated: Boolean,
    val systemTokens: Int,
    val ragTokens: Int,
    val historyTokens: Int,
    val fileTokens: Int
) {
    val usedTokens: Int
        get() = systemTokens + ragTokens + historyTokens + fileTokens

    val usagePercent: Int
        get() = ((usedTokens * 100f) / nCtx.coerceAtLeast(1)).roundToInt().coerceIn(0, 100)
}

/**
 * Snapshot of live context usage displayed in the top telemetry strip (`CTX 42%` / `1720/4096t`).
 */
data class ContextUsageSnapshot(
    val usedTokens: Int = 0,
    val maxTokens: Int = 2048
) {
    val percent: Int
        get() = ((usedTokens * 100f) / maxTokens.coerceAtLeast(1)).roundToInt().coerceIn(0, 100)
}

object ContextBudgetManager {

    const val DEFAULT_RESERVED_OUTPUT_TOKENS = 512
    const val MIN_CONTEXT_WINDOW = 1024
    const val RAG_REMAINDER_SHARE = 0.25f
    const val HISTORY_REMAINDER_SHARE = 0.20f

    /**
     * Weighted token estimator tuned for Russian Cyrillic, code, and English prose.
     *  - Cyrillic letters & code punctuation/symbols: ~2.2 chars per token
     *  - ASCII letters/digits/spaces: ~3.2 chars per token
     */
    fun estimateTokens(text: String): Int {
        if (text.isBlank()) return 0
        var denseChars = 0 // Cyrillic + code symbols/newlines
        var lightChars = 0 // ASCII alphanumeric + spaces
        for (ch in text) {
            when {
                ch in '\u0400'..'\u04FF' || ch == 'ё' || ch == 'Ё' -> denseChars++
                ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == ' ' -> lightChars++
                else -> denseChars++
            }
        }
        val estimated = (denseChars / 2.2) + (lightChars / 3.2)
        return ceil(estimated).toInt().coerceAtLeast(1)
    }

    /**
     * Trims [text] cleanly so its estimated token count does not exceed [maxTokens].
     * Prefers cutting at a newline or space boundary to preserve readable context.
     */
    fun trimToTokenBudget(text: String, maxTokens: Int): Pair<String, Boolean> {
        val normalized = text.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return "" to false
        if (maxTokens <= 0) return "" to true
        if (estimateTokens(normalized) <= maxTokens) return normalized to false

        var low = 0
        var high = normalized.length
        var best = 0
        while (low <= high) {
            val mid = (low + high) / 2
            val slice = normalized.substring(0, mid)
            if (estimateTokens(slice) <= maxTokens) {
                best = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (best <= 0) return "" to true

        // Snap backward slightly to a clean newline/space if within the last 12% of the slice
        val minSnap = (best * 0.88f).toInt()
        val lastNewline = normalized.lastIndexOf('\n', startIndex = (best - 1).coerceAtLeast(0))
        val cutIndex = if (lastNewline >= minSnap) {
            lastNewline
        } else {
            val lastSpace = normalized.lastIndexOf(' ', startIndex = (best - 1).coerceAtLeast(0))
            if (lastSpace >= minSnap) lastSpace else best
        }
        return normalized.substring(0, cutIndex).trimEnd() to true
    }

    /**
     * Allocates prompt context tokens across System/AGENTS, RAG, recent History, and Active File.
     * System Prompt + AGENTS.md always receive 100% priority and are never dropped for lower tiers.
     */
    fun allocate(
        nCtx: Int,
        systemPrompt: String,
        agentsMdRules: String,
        ragEntries: List<MemoryEntry>,
        historyEntries: List<ChatMessage>,
        attachedFileText: String = "",
        reservedOutputTokens: Int = DEFAULT_RESERVED_OUTPUT_TOKENS
    ): ContextBudgetResult {
        val safeCtx = nCtx.coerceAtLeast(MIN_CONTEXT_WINDOW)
        val safeReserved = reservedOutputTokens.coerceIn(128, safeCtx / 2)
        val available = (safeCtx - safeReserved).coerceAtLeast(256)

        // Priority 1 (100%): System Prompt + active AGENTS.md
        val cleanSystem = systemPrompt.trim()
        val cleanAgents = agentsMdRules.trim()
        val sysTokens = estimateTokens(cleanSystem) + estimateTokens(cleanAgents)

        val postSystem = (available - sysTokens).coerceAtLeast(0)

        // Priority 2 (up to 25% of post-system remainder): RAG chunks from memory.db
        val ragBudget = (postSystem * RAG_REMAINDER_SHARE).toInt()
        val chosenRag = mutableListOf<MemoryEntry>()
        var ragTokens = 0
        if (ragBudget >= 16) {
            for (entry in ragEntries) {
                val content = entry.content.trim()
                if (content.isEmpty()) continue
                val t = estimateTokens(content) + 4 // bullet overhead
                if (ragTokens + t <= ragBudget) {
                    chosenRag.add(entry)
                    ragTokens += t
                } else {
                    val left = ragBudget - ragTokens - 4
                    if (left >= 28 && chosenRag.isEmpty()) {
                        val (trimmed, _) = trimToTokenBudget(content, left)
                        if (trimmed.isNotBlank()) {
                            chosenRag.add(entry.copy(content = trimmed))
                            ragTokens += estimateTokens(trimmed) + 4
                        }
                    }
                    break
                }
            }
        }

        // Priority 3 (up to 20% of post-system remainder): last 2 messages of history
        val historyBudget = (postSystem * HISTORY_REMAINDER_SHARE).toInt()
        val recentTwo = historyEntries
            .filter { !it.isError && it.content.isNotBlank() && (it.role == "user" || it.role == "assistant") }
            .takeLast(2)
        val chosenHistory = mutableListOf<ChatMessage>()
        var historyTokens = 0
        if (historyBudget >= 16) {
            for (msg in recentTwo.asReversed()) {
                val t = estimateTokens(msg.content) + 6 // role wrapper overhead
                if (historyTokens + t <= historyBudget) {
                    chosenHistory.add(0, msg)
                    historyTokens += t
                } else {
                    val left = historyBudget - historyTokens - 6
                    if (left >= 24 && chosenHistory.isEmpty()) {
                        val (trimmed, _) = trimToTokenBudget(msg.content, left)
                        if (trimmed.isNotBlank()) {
                            chosenHistory.add(0, msg.copy(content = trimmed))
                            historyTokens += estimateTokens(trimmed) + 6
                        }
                    }
                    break
                }
            }
        }

        // Priority 4 (all remaining buffer): Active attached file (📎)
        val fileBudget = (available - sysTokens - ragTokens - historyTokens).coerceAtLeast(0)
        val (finalFileText, fileTruncated) = if (attachedFileText.isBlank()) {
            "" to false
        } else {
            trimToTokenBudget(attachedFileText, fileBudget)
        }
        val fileTokens = if (finalFileText.isNotEmpty()) estimateTokens(finalFileText) else 0

        return ContextBudgetResult(
            nCtx = safeCtx,
            reservedOutputTokens = safeReserved,
            availableCtxTokens = available,
            systemPrompt = cleanSystem,
            agentsMdRules = cleanAgents,
            selectedRagEntries = chosenRag,
            selectedHistory = chosenHistory,
            activeFileText = finalFileText,
            activeFileTruncated = fileTruncated,
            systemTokens = sysTokens,
            ragTokens = ragTokens,
            historyTokens = historyTokens,
            fileTokens = fileTokens
        )
    }

    /**
     * Fast live usage estimate for the top telemetry indicator (`CTX 42%` / `1720/4096t`).
     */
    fun estimateLiveUsage(
        nCtx: Int,
        systemPrompt: String,
        agentsMdRules: String,
        agentsMdEnabled: Boolean,
        historyMessages: List<ChatMessage>,
        attachedFileText: String,
        injectMemoryContext: Boolean,
        estimatedRagTokens: Int = if (injectMemoryContext) 120 else 0
    ): ContextUsageSnapshot {
        val safeCtx = nCtx.coerceAtLeast(MIN_CONTEXT_WINDOW)
        val sys = estimateTokens(systemPrompt) + if (agentsMdEnabled) estimateTokens(agentsMdRules) else 0
        val hist = historyMessages
            .filter { !it.isError && it.content.isNotBlank() }
            .takeLast(2)
            .sumOf { estimateTokens(it.content) + 6 }
        val fileTok = estimateTokens(attachedFileText)
        val total = (sys + estimatedRagTokens + hist + fileTok).coerceAtLeast(0)
        return ContextUsageSnapshot(usedTokens = total, maxTokens = safeCtx)
    }
}
