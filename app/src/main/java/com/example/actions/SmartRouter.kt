package com.example.actions

import com.example.model.TargetBackend
import org.json.JSONObject
import java.util.Locale

enum class RouteDestination(val badgeLabel: String) {
    LOCAL_ACTION("LOCAL ACTION"),
    LOCAL_LLM("LOCAL LLM"),
    PC_AGENT("PC AGENT • ROUTE"),
    PC_OFFLOAD_27B("PC 27B • OFFLOAD")
}

data class RouteDecision(
    val destination: RouteDestination,
    val reason: String,
    val toolCallJson: String? = null
)

sealed class ParsedToolCall {
    data class EscalateToPcAgent(val command: String, val reason: String) : ParsedToolCall()
    data class OffloadTo27b(val prompt: String, val reason: String) : ParsedToolCall()
    data class SetFlashlight(val enable: Boolean?) : ParsedToolCall()
    data class SetTimer(val minutes: Int?) : ParsedToolCall()
    data class SaveNote(val text: String) : ParsedToolCall()
    data class SaveTodoJson(val rawJson: String) : ParsedToolCall()
}

/**
 * Smart Dispatcher (v10.3):
 * Routes user prompts between:
 *  1) Local native actions (flashlight, timer, note, etc.)
 *  2) Local LLM (LOCAL JNI / TERMUX)
 *  3) PC Agent (:8765 — backup, GPU ops, scripts, PC control)
 *  4) Large PC model (27B Smart Offload) for complex reasoning / architecture / long analysis
 */
object SmartRouter {

    private val PC_AGENT_KEYWORDS = listOf(
        "бэкап", "резервн", "backup",
        "видеокарт", " gpu", "gpu ", "cuda", "vram", "nvidia",
        "на пк", "на компьютер", "запусти скрипт", "python скрипт", "скрипт на пк",
        "выключи пк", "перезагрузи пк", "статус пк", "процессы на пк",
        "docker", "mini_pc_agent", "pc agent", "диск на пк", "папка на пк",
        "синхронизируй с пк", "run script", "pc status"
    )

    private val OFFLOAD_27B_KEYWORDS = listOf(
        "27b", "большую модель", "большой модели", "на мощной модели", "мощную модель",
        "smart offload", "эскалируй", "отправь на 27",
        "спроектируй архитектуру", "подробный аудит", "полный аудит",
        "глубокий анализ", "пошаговое доказательство", "докажи теорему",
        "сравни подробно", "полный рефакторинг", "оптимизируй весь",
        "architecture design", "deep analysis", "full refactor"
    )

    private val COMPLEX_TASK_VERBS = listOf(
        "архитектур", "проанализируй", "рефакторинг", "оптимизируй",
        "составь подробный план", "напиши полный", "сравни", "разбери детально",
        "объясни подробно", "перепиши модуль", "диагностируй"
    )

    private val FENCED_JSON_REGEX = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

    fun route(
        rawText: String,
        currentTarget: TargetBackend,
        smartRoutingEnabled: Boolean,
        smartOffload27bEnabled: Boolean,
        hasAttachedImage: Boolean = false,
        hasAttachedFile: Boolean = false
    ): RouteDecision {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return RouteDecision(
                destination = if (currentTarget == TargetBackend.PC_AGENT) RouteDestination.PC_AGENT else RouteDestination.LOCAL_LLM,
                reason = "empty"
            )
        }

        if (!smartRoutingEnabled) {
            return RouteDecision(
                destination = if (currentTarget == TargetBackend.PC_AGENT) RouteDestination.PC_AGENT else RouteDestination.LOCAL_LLM,
                reason = "manual_target"
            )
        }

        val lower = " ${trimmed.lowercase(Locale.ROOT)} "

        // 1) Explicit Smart Offload to 27B model on PC
        if (smartOffload27bEnabled) {
            val matchedOffload = OFFLOAD_27B_KEYWORDS.firstOrNull { lower.contains(it) }
            if (matchedOffload != null) {
                return RouteDecision(
                    destination = RouteDestination.PC_OFFLOAD_27B,
                    reason = "Сложная задача ($matchedOffload) → 27B на ПК",
                    toolCallJson = buildToolCallJson("pc_offload_27b", trimmed, matchedOffload)
                )
            }
            val isLongAnalytical = trimmed.length >= 420 && COMPLEX_TASK_VERBS.any { lower.contains(it) }
            if (isLongAnalytical) {
                return RouteDecision(
                    destination = RouteDestination.PC_OFFLOAD_27B,
                    reason = "Длинный аналитический запрос (${trimmed.length} симв.) → 27B на ПК",
                    toolCallJson = buildToolCallJson("pc_offload_27b", trimmed, "long_complex_prompt")
                )
            }
            if (hasAttachedFile && COMPLEX_TASK_VERBS.any { lower.contains(it) } && trimmed.length >= 120) {
                return RouteDecision(
                    destination = RouteDestination.PC_OFFLOAD_27B,
                    reason = "Сложный разбор файла → 27B на ПК",
                    toolCallJson = buildToolCallJson("pc_offload_27b", trimmed, "complex_file_analysis")
                )
            }
        }

        // 2) PC Agent system operations (backup, GPU, scripts)
        val matchedPc = PC_AGENT_KEYWORDS.firstOrNull { lower.contains(it) }
        if (matchedPc != null) {
            // Let informational questions ("как сделать бэкап?") stay on local RAG/LLM
            val isHowTo = lower.trim().startsWith("как ") || lower.trim().startsWith("что такое ") || lower.trim().startsWith("зачем ")
            if (!isHowTo) {
                return RouteDecision(
                    destination = RouteDestination.PC_AGENT,
                    reason = "Задача ПК (${matchedPc.trim()}) → PC Agent",
                    toolCallJson = buildToolCallJson("pc_agent", trimmed, matchedPc.trim())
                )
            }
        }

        // 3) Vision image with user currently on PC Agent stays on PC Agent
        if (hasAttachedImage && currentTarget == TargetBackend.PC_AGENT) {
            return RouteDecision(
                destination = RouteDestination.PC_AGENT,
                reason = "Vision → PC Agent"
            )
        }

        // 4) Default: keep on user's selected backend
        return if (currentTarget == TargetBackend.PC_AGENT) {
            RouteDecision(RouteDestination.PC_AGENT, "Текущий режим: PC AGENT")
        } else {
            RouteDecision(RouteDestination.LOCAL_LLM, "Локальная обработка")
        }
    }

    /**
     * Parses optional tool-call JSON emitted by a small local LLM (Qwen 2.5/3),
     * enabling model-initiated function calling and Smart Offload escalation to PC.
     */
    fun parseFunctionCallJson(rawModelOutput: String): ParsedToolCall? {
        val candidate = extractJsonObjectString(rawModelOutput) ?: return null
        val obj = runCatching { JSONObject(candidate) }.getOrNull() ?: return null
        val tool = obj.optString("tool", "").ifBlank { obj.optString("function", "") }
            .trim()
            .lowercase(Locale.ROOT)
        if (tool.isBlank()) return null

        val args = obj.optJSONObject("args") ?: obj
        val reason = obj.optString("reason", "Эскалация от локальной модели").ifBlank { "model_tool_call" }

        return when (tool) {
            "pc_offload_27b", "offload_27b", "pc_27b" -> {
                val prompt = args.optString("prompt", "").ifBlank { args.optString("query", "") }.trim()
                ParsedToolCall.OffloadTo27b(prompt = prompt, reason = reason)
            }
            "pc_agent", "pc_command" -> {
                val cmd = args.optString("command", "").ifBlank { args.optString("action", "") }.trim()
                if (cmd.isNotEmpty()) ParsedToolCall.EscalateToPcAgent(command = cmd, reason = reason) else null
            }
            "flashlight" -> {
                val enable = if (args.has("enable")) args.optBoolean("enable") else null
                ParsedToolCall.SetFlashlight(enable)
            }
            "timer" -> {
                val mins = if (args.has("minutes")) args.optInt("minutes").takeIf { it > 0 } else null
                ParsedToolCall.SetTimer(mins)
            }
            "note" -> {
                val text = args.optString("text", "").trim()
                if (text.isNotEmpty()) ParsedToolCall.SaveNote(text) else null
            }
            "todo" -> {
                if (args.has("items")) ParsedToolCall.SaveTodoJson(obj.toString()) else null
            }
            else -> null
        }
    }

    fun extractJsonObjectString(raw: String): String? {
        if (raw.isBlank()) return null
        val cleaned = raw.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "").trim()
        FENCED_JSON_REGEX.find(cleaned)?.let { match ->
            val inside = match.groupValues[1].trim()
            if (inside.startsWith("{") && inside.endsWith("}")) {
                return inside
            }
        }
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return cleaned.substring(start, end + 1).trim()
        }
        return null
    }

    private fun buildToolCallJson(tool: String, query: String, reason: String): String {
        return JSONObject().apply {
            put("tool", tool)
            put("reason", reason)
            put("query", query.take(240))
        }.toString()
    }
}
