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
        "Сформируй 1 JSON-объект {\"fact\": \"...\", \"intent\": \"...\"} о сути диалога. Максимум 40 токенов, без пояснений."

    const val CONSOLIDATION_MAX_TOKENS = 180
    const val AFTERTHOUGHT_MAX_TOKENS = 45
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
        if (cleaned.length < 8) return false
        val lower = cleaned.lowercase(Locale.ROOT)
        if (STOP_MARKERS.any { lower.contains(it) }) return false
        if (lower.startsWith("[jni") || lower.startsWith("ошибка (")) return false
        return true
    }

    /**
     * Parses {"fact": "...", "intent": "..."} even when wrapped in markdown fences or brief text.
     */
    fun parseAfterthoughtJson(raw: String): AfterthoughtResult? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val jsonSlice = trimmed.substring(start, end + 1)
        return runCatching {
            val obj = JSONObject(jsonSlice)
            val fact = obj.optString("fact", "").trim()
            val intent = obj.optString("intent", "").trim()
            if (fact.isBlank() && intent.isBlank()) null
            else AfterthoughtResult(
                fact = fact.take(240),
                intent = intent.take(120)
            )
        }.getOrNull()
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
