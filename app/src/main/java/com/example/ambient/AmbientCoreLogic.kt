package com.example.ambient

import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

data class AfterthoughtResult(
    val fact: String,
    val intent: String
)

/**
 * Pure deterministic helpers for Sovereign Shell v11.3 Ambient Core:
 * - Temporal Anchor injection before System Prompt
 * - Afterthought ("Послесвечение") Hard Gate & JSON parsing
 * - Background reflection thread budgeting
 * - Deep Sleep battery temperature gate
 */
object AmbientCoreLogic {

    const val AFTERTHOUGHT_MICRO_PROMPT =
        "Сформируй 1 JSON-объект {\"fact\": \"...\", \"intent\": \"...\"} о сути диалога. Максимум 90 токенов, без пояснений."

    const val CONSOLIDATION_MAX_TOKENS = 180
    const val AFTERTHOUGHT_MAX_TOKENS = 100
    const val MIN_AFTERTHOUGHT_RESPONSE_LENGTH = 12
    const val MAX_SLEEP_BATTERY_TEMP_C = 38.0f

    private val STOP_MARKERS = listOf(
        "ошибка",
        "недостаточно данных",
        "не могу выполнить"
    )

    fun reflectionThreadsFor(maxThreads: Int): Int {
        return (maxThreads - 2).coerceIn(1, 6)
    }

    fun isBatteryCoolEnoughForSleep(tempC: Float?): Boolean {
        if (tempC == null) return true
        return tempC < MAX_SLEEP_BATTERY_TEMP_C
    }

    /**
     * Hard Gate checked BEFORE starting micro-reflection ("Послесвечение").
     */
    fun shouldRunAfterthought(
        isAborted: Boolean,
        isQuickActionOrSmallTalk: Boolean,
        responseText: String,
        isError: Boolean = false
    ): Boolean {
        if (isAborted || isQuickActionOrSmallTalk || isError) return false
        val cleaned = responseText.trim()
        if (cleaned.length < MIN_AFTERTHOUGHT_RESPONSE_LENGTH) return false
        val lower = cleaned.lowercase(Locale.ROOT)
        if (STOP_MARKERS.any { lower.contains(it) }) return false
        if (lower.startsWith("[jni") || lower.startsWith("ошибка (")) return false
        return true
    }

    /**
     * Heuristic check for brief greetings, confirmations, or device quick actions that should not
     * trigger LLM afterthought reflection.
     */
    fun isQuickActionOrSmallTalkText(userText: String, interceptedQuickAction: Boolean): Boolean {
        if (interceptedQuickAction) return true
        val cleaned = userText.trim().lowercase(Locale.ROOT).trimEnd('!', '.', '?', ',')
        if (cleaned.isEmpty() || cleaned.length <= 3) return true
        return cleaned in SMALL_TALK_PHRASES
    }

    /**
     * Blocks model-initiated memory write tool calls whenever untrusted external content
     * (attached file, Vision image, or pasted clipboard/SMS/notification text) is present.
     */
    fun isMemoryToolCallBlockedByExternalContext(
        hasAttachedFile: Boolean,
        hasAttachedImage: Boolean,
        hasClipboardOrNotificationText: Boolean
    ): Boolean = hasAttachedFile || hasAttachedImage || hasClipboardOrNotificationText

    private val SMALL_TALK_PHRASES = setOf(
        "привет", "здравствуй", "здравствуйте", "хай", "ку", "доброе утро", "добрый день", "добрый вечер",
        "спасибо", "благодарю", "ок", "окей", "понял", "ясно", "хорошо", "ладно", "да", "нет", "стоп",
        "пока", "до свидания", "спокойной ночи", "как дела", "что нового", "тест", "проверка",
        "hi", "hello", "hey", "thanks", "thank you", "ok", "okay", "yes", "no", "bye", "ping"
    )

    /**
     * Parses {"fact": "...", "intent": "..."} even when wrapped in markdown fences,
     * surrounded by brief prose, or truncated before closing quotes/braces by token limit.
     */
    fun parseAfterthoughtJson(raw: String): AfterthoughtResult? {
        val unfenced = stripMarkdownFences(raw)
        if (unfenced.isEmpty()) return null
        val start = unfenced.indexOf('{')
        if (start < 0) return null
        val fromBrace = unfenced.substring(start)
        val end = fromBrace.lastIndexOf('}')

        if (end > 0) {
            val jsonSlice = fromBrace.substring(0, end + 1)
            val strictParsed = runCatching {
                val obj = JSONObject(jsonSlice)
                val fact = obj.optString("fact", "").trim()
                val intent = obj.optString("intent", "").trim()
                if (fact.isBlank() && intent.isBlank()) null
                else AfterthoughtResult(
                    fact = fact.take(240),
                    intent = intent.take(120)
                )
            }.getOrNull()
            if (strictParsed != null) return strictParsed
            // If valid JSON existed with both keys empty, do not recover empty values.
            val hasOnlyEmptyFields = runCatching {
                val obj = JSONObject(jsonSlice)
                obj.optString("fact", "").isBlank() && obj.optString("intent", "").isBlank()
            }.getOrDefault(false)
            if (hasOnlyEmptyFields) return null
        }

        // Soft recovery for truncated JSON starting with '{' and containing "fact" or "intent"
        return recoverTruncatedAfterthoughtJson(fromBrace)
    }

    private fun stripMarkdownFences(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withoutOpeningFence = trimmed.replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
        return withoutOpeningFence.replace(Regex("\\s*```\\s*$"), "").trim()
    }

    private fun recoverTruncatedAfterthoughtJson(candidate: String): AfterthoughtResult? {
        if (!candidate.startsWith("{")) return null
        val hasFactKey = Regex("\"fact\"\\s*:").containsMatchIn(candidate)
        val hasIntentKey = Regex("\"intent\"\\s*:").containsMatchIn(candidate)
        if (!hasFactKey && !hasIntentKey) return null

        val fact = extractJsonStringValue(candidate, "fact").orEmpty().trim()
        val intent = extractJsonStringValue(candidate, "intent").orEmpty().trim()
        if (fact.isBlank() && intent.isBlank()) return null

        return AfterthoughtResult(
            fact = fact.take(240),
            intent = intent.take(120)
        )
    }

    private fun extractJsonStringValue(input: String, key: String): String? {
        val match = Regex("\"${Regex.escape(key)}\"\\s*:\\s*\"").find(input) ?: return null
        var idx = match.range.last + 1
        val sb = StringBuilder()
        var escaped = false
        while (idx < input.length) {
            val ch = input[idx]
            if (escaped) {
                when (ch) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'u' -> {
                        if (idx + 4 < input.length) {
                            val hex = input.substring(idx + 1, idx + 5)
                            hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                            idx += 4
                        }
                    }
                    else -> sb.append(ch)
                }
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == '"') {
                break
            } else {
                sb.append(ch)
            }
            idx++
        }
        return sb.toString().trim()
    }

    fun formatTimeOfDayRu(hourOfDay: Int): String = when (hourOfDay) {
        in 5..11 -> "утро"
        in 12..17 -> "день"
        in 18..22 -> "вечер"
        else -> "ночь"
    }

    /**
     * Formats the Temporal Anchor prepended to System Prompt:
     * `[Системное время: HH:mm (время суток). Прошло X ч. Y мин. с последнего контакта.]`
     */
    fun buildTemporalAnchor(
        nowMs: Long,
        lastInteractionTs: Long
    ): String {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val hhmm = String.format(Locale.US, "%02d:%02d", hour, minute)
        val dayPart = formatTimeOfDayRu(hour)

        val elapsedPart = if (lastInteractionTs <= 0L || lastInteractionTs >= nowMs) {
            "0 ч. 0 мин."
        } else {
            val totalMin = ((nowMs - lastInteractionTs) / 60_000L).coerceAtLeast(0L)
            val h = totalMin / 60L
            val m = totalMin % 60L
            "$h ч. $m мин."
        }
        return "[Системное время: $hhmm ($dayPart). Прошло $elapsedPart с последнего контакта.]"
    }

    fun prependTemporalAnchor(
        systemPrompt: String,
        nowMs: Long,
        lastInteractionTs: Long
    ): String {
        val anchor = buildTemporalAnchor(nowMs, lastInteractionTs)
        return if (systemPrompt.isBlank()) anchor else "$anchor\n\n$systemPrompt"
    }
}
