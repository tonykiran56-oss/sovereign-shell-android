package com.example

import com.example.model.ChatMessage
import com.example.model.ContextBudgetManager
import com.example.model.MemoryEntry
import com.example.model.OverflowStage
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

    @Test
    fun `hard cap 100 percent protects system and sets trimmedForNCtx`() {
        val systemPrompt = "CORE SYSTEM INSTRUCTIONS"
        val agentsMd = "STRICT RULES"
        val massiveFile = "a".repeat(12000)

        val result = ContextBudgetManager.allocate(
            nCtx = 2048,
            systemPrompt = systemPrompt,
            agentsMdRules = agentsMd,
            ragEntries = listOf(MemoryEntry("r1", "t", "rag", "readme")),
            historyEntries = listOf(
                ChatMessage("1", "user", "hi", ShellMode.CHAT, TargetBackend.LOCAL_JNI),
                ChatMessage("2", "assistant", "hello", ShellMode.CHAT, TargetBackend.LOCAL_JNI)
            ),
            attachedFileText = massiveFile
        )

        assertEquals(OverflowStage.HARD_CAP_100, result.overflowStage)
        assertTrue(result.trimmedForNCtx)
        assertEquals(systemPrompt, result.systemPrompt)
        assertEquals(agentsMd, result.agentsMdRules)
        assertTrue(result.selectedHistory.isEmpty())
        assertTrue(result.selectedRagEntries.isEmpty())
        assertTrue(result.usedTokens <= 2048 - 512)
    }

    @Test
    fun `soft trim at 75 percent caps RAG to 2 and history to 1 pair`() {
        val rag = (1..5).map { MemoryEntry("r$it", "T$it", "fact $it short", "readme") }
        val history = listOf(
            ChatMessage("1", "user", "old1", ShellMode.CHAT, TargetBackend.LOCAL_JNI),
            ChatMessage("2", "assistant", "old2", ShellMode.CHAT, TargetBackend.LOCAL_JNI),
            ChatMessage("3", "user", "last user", ShellMode.CHAT, TargetBackend.LOCAL_JNI),
            ChatMessage("4", "assistant", "last assistant", ShellMode.CHAT, TargetBackend.LOCAL_JNI)
        )
        // nCtx = 4096, reserved = 512, available = 3584; ~2820 tokens is ~78.7% of available
        val fileApprox2820 = "a".repeat(9000)

        val result = ContextBudgetManager.allocate(
            nCtx = 4096,
            systemPrompt = "Sys",
            agentsMdRules = "Rules",
            ragEntries = rag,
            historyEntries = history,
            attachedFileText = fileApprox2820
        )

        assertEquals(OverflowStage.SOFT_TRIM_75, result.overflowStage)
        assertTrue("RAG must be capped to <= 2 at 75%", result.selectedRagEntries.size <= 2)
        assertTrue("History must be capped to <= 2 messages (1 pair) at 75%", result.selectedHistory.size <= 2)
    }

    @Test
    fun `core protect at 90 percent drops history while preserving system and agents`() {
        val systemPrompt = "CORE SYSTEM"
        val agentsMd = "AGENTS RULES"
        val history = listOf(
            ChatMessage("1", "user", "old question", ShellMode.CHAT, TargetBackend.LOCAL_JNI),
            ChatMessage("2", "assistant", "old answer", ShellMode.CHAT, TargetBackend.LOCAL_JNI)
        )
        // nCtx = 4096, available = 3584; ~3310 tokens is ~92.3% of available
        val fileApprox3310 = "a".repeat(10600)

        val result = ContextBudgetManager.allocate(
            nCtx = 4096,
            systemPrompt = systemPrompt,
            agentsMdRules = agentsMd,
            ragEntries = listOf(MemoryEntry("r1", "T", "some fact", "readme")),
            historyEntries = history,
            attachedFileText = fileApprox3310
        )

        assertEquals(OverflowStage.CORE_PROTECT_90, result.overflowStage)
        assertEquals(systemPrompt, result.systemPrompt)
        assertEquals(agentsMd, result.agentsMdRules)
        assertTrue("History must be excluded at >= 90%", result.selectedHistory.isEmpty())
    }
}
