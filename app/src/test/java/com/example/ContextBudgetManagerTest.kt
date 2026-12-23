package com.example

import com.example.model.ChatMessage
import com.example.model.ContextBudgetManager
import com.example.model.MemoryEntry
import com.example.model.ShellMode
import com.example.model.TargetBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContextBudgetManagerTest {

    @Test
    fun `estimateTokens weights cyrillic and code heavier than ascii prose`() {
        val ascii = "hello world simple sentence for testing"
        val cyrillic = "привет мир это тестовое предложение для проверки"
        val asciiTokens = ContextBudgetManager.estimateTokens(ascii)
        val cyrillicTokens = ContextBudgetManager.estimateTokens(cyrillic)
        assertTrue("Expected cyrillic/dense text to consume more tokens than similar ASCII length", cyrillicTokens > asciiTokens)
    }

    @Test
    fun `n_ctx 2048 protects 100 percent of system prompt and agents rules when attaching huge file`() {
        val systemPrompt = "Ты — Sovereign Shell, локальный терминал. Никогда не выдумывай команды."
        val agentsMd = "Правило 1: отвечай кратко.\nПравило 2: проверяй команды через whitelist."
        val rag = listOf(
            MemoryEntry("r1", "Фонарик", "Фонарик включается через CameraManager. " + "текст ".repeat(80), "readme"),
            MemoryEntry("r2", "Бэкап", "Синхронизация памяти выполняется через /api/v1/memory/sync. " + "данные ".repeat(80), "readme")
        )
        val history = listOf(
            ChatMessage("1", "user", "Привет, напомни настройки Termux", ShellMode.CHAT, TargetBackend.LOCAL_JNI),
            ChatMessage("2", "assistant", "Открой Settings и укажи 127.0.0.1:8080 " + "инфо ".repeat(80), ShellMode.CHAT, TargetBackend.LOCAL_JNI),
            ChatMessage("3", "user", "Старое сообщение вне окна", ShellMode.CHAT, TargetBackend.LOCAL_JNI)
        )
        val largePyFile = buildString {
            repeat(280) { i ->
                append("def handler_$i(payload: dict) -> str:\n")
                append("    return f\"status={payload.get('ok', True)} idx=$i\"\n")
            }
        }

        val result = ContextBudgetManager.allocate(
            nCtx = 2048,
            systemPrompt = systemPrompt,
            agentsMdRules = agentsMd,
            ragEntries = rag,
            historyEntries = history,
            attachedFileText = largePyFile
        )

        assertEquals(systemPrompt, result.systemPrompt)
        assertEquals(agentsMd, result.agentsMdRules)
        assertTrue(result.activeFileTruncated)
        assertTrue("Allocated tokens must fit inside n_ctx - 512", result.usedTokens <= 2048 - 512)
        assertTrue("File should still receive remaining buffer", result.fileTokens > 0)
        assertTrue("RAG budget should stay within ~25% of post-system remainder", result.ragTokens <= ((2048 - 512) - result.systemTokens) * 0.25 + 8)
    }

    @Test
    fun `n_ctx 4096 allows significantly more active file context than n_ctx 2048`() {
        val systemPrompt = "Sovereign Shell system instruction."
        val hugeFile = (1..250).joinToString("\n") { "print('line number $it with telemetry payload ok')" }

        val small = ContextBudgetManager.allocate(
            nCtx = 2048,
            systemPrompt = systemPrompt,
            agentsMdRules = "",
            ragEntries = emptyList(),
            historyEntries = emptyList(),
            attachedFileText = hugeFile
        )
        val large = ContextBudgetManager.allocate(
            nCtx = 4096,
            systemPrompt = systemPrompt,
            agentsMdRules = "",
            ragEntries = emptyList(),
            historyEntries = emptyList(),
            attachedFileText = hugeFile
        )

        assertTrue("4096 ctx should keep more active file text than 2048 ctx", large.activeFileText.length > small.activeFileText.length)
        assertTrue(large.usedTokens <= 4096 - 512)
        assertFalse(large.fileTokens == 0)
    }

    @Test
    fun `trimToTokenBudget snaps cleanly on newline or space without crashing`() {
        val sample = "line one\nline two\nline three\nline four\nline five\nline six"
        val (trimmed, wasTrimmed) = ContextBudgetManager.trimToTokenBudget(sample, 10)
        assertTrue(wasTrimmed)
        assertTrue(trimmed.isNotEmpty())
        assertTrue(ContextBudgetManager.estimateTokens(trimmed) <= 10)
    }

    @Test
    fun `estimateLiveUsage returns bounded percentage for top telemetry bar`() {
        val snap = ContextBudgetManager.estimateLiveUsage(
            nCtx = 2048,
            systemPrompt = "Короткий системный промпт",
            agentsMdRules = "Правила агента",
            agentsMdEnabled = true,
            historyMessages = emptyList(),
            attachedFileText = "x".repeat(400),
            injectMemoryContext = true
        )
        assertEquals(2048, snap.maxTokens)
        assertTrue(snap.usedTokens > 0)
        assertTrue(snap.percent in 1..100)
    }
}
