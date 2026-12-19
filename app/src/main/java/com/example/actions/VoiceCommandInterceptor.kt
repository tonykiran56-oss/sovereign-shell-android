package com.example.actions

/**
 * Instant Zero-Trust voice/text command interceptor.
 * Handles trivial system actions natively (~0.1s) bypassing LLM and RAG entirely,
 * working even when no GGUF model is loaded.
 */
sealed class InterceptedVoiceCommand {
    data object Stop : InterceptedVoiceCommand()
    data object Retry : InterceptedVoiceCommand()
    data object TellTime : InterceptedVoiceCommand()
    data class SetFlashlight(val enable: Boolean?) : InterceptedVoiceCommand() // null = toggle
    data class SaveNote(val text: String) : InterceptedVoiceCommand()
    data class SetTimer(val minutes: Int?) : InterceptedVoiceCommand()
    data class SetAlarm(val hour: Int, val minute: Int) : InterceptedVoiceCommand()
    data object OpenCalculator : InterceptedVoiceCommand()
    data class AdjustVolume(val action: VolumeAction) : InterceptedVoiceCommand()
}

enum class VolumeAction {
    UP, DOWN, MUTE
}

object VoiceCommandInterceptor {

    private val STOP_WORDS = setOf("стоп", "остановись", "хватит", "stop", "отмена")
    private val RETRY_WORDS = setOf("повтори", "повтор", "заново", "ещё раз", "еще раз", "retry")

    private val TIMER_MIN_REGEX = Regex("(?:таймер|поставь таймер|засеки)\\s*(?:на\\s*)?(\\d{1,3})\\s*(?:мин|минут|минуту|минуты|м)?")
    private val ALARM_REGEX = Regex("(?:будильник|поставь будильник)\\s*(?:на\\s*)?(\\d{1,2})(?:[:.](\\d{2}))?")
    private val NOTE_PREFIX_REGEX = Regex("^(?:заметка|запиши|сохрани заметку|запомни заметку)\\s*[:,-]?\\s+(.+)$", RegexOption.IGNORE_CASE)

    private val QUESTION_PREFIXES = listOf(
        "как ", "где ", "зачем ", "почему ", "что такое", "что умеет", "что может",
        "подскажи", "расскажи", "объясни", "покажи справк", "инструкц", "справк",
        "можно ли", "как мне", "how ", "where ", "why ", "what is"
    )

    fun parse(rawInput: String): InterceptedVoiceCommand? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val rawLower = trimmed.lowercase()
        val lower = rawLower.trimEnd('.', '!', '?', ' ')

        if (lower in STOP_WORDS) return InterceptedVoiceCommand.Stop
        if (lower in RETRY_WORDS) return InterceptedVoiceCommand.Retry

        // Time / Date questions are explicitly informational instant commands
        if (lower == "время" ||
            lower.contains("сколько времен") ||
            lower.contains("который час") ||
            lower.contains("какое время") ||
            lower.contains("какая дата") ||
            lower.contains("какое сегодня число") ||
            lower.contains("какой сегодня день")
        ) {
            return InterceptedVoiceCommand.TellTime
        }

        // Quick Note -> memory.db (source = "note")
        NOTE_PREFIX_REGEX.find(trimmed)?.let { match ->
            val noteBody = match.groupValues[1].trim()
            if (noteBody.isNotEmpty()) {
                return InterceptedVoiceCommand.SaveNote(noteBody)
            }
        }

        // Let informational questions (e.g. "как включить фонарик?", "как настроить таймер?")
        // pass through to README RAG / LLM instead of firing instant system actions.
        val isQuestion = QUESTION_PREFIXES.any { rawLower.startsWith(it) || rawLower.contains(" $it") } ||
            (rawLower.endsWith("?") && lower.split(Regex("\\s+")).size >= 3)
        if (isQuestion) return null

        // Flashlight (zero-trust instant toggle, never sent to LLM)
        if (lower.contains("фонарик") || lower.contains("вспышк")) {
            return when {
                lower.contains("выкл") || lower.contains("погас") || lower.contains("убер") || lower.contains("off") ->
                    InterceptedVoiceCommand.SetFlashlight(false)
                lower.contains("вкл") || lower.contains("зажг") || lower.contains("свет") || lower.contains("on") ->
                    InterceptedVoiceCommand.SetFlashlight(true)
                else -> InterceptedVoiceCommand.SetFlashlight(null)
            }
        }

        // Timer
        if (lower.contains("таймер") || lower.startsWith("засеки")) {
            val mins = TIMER_MIN_REGEX.find(lower)?.groupValues?.get(1)?.toIntOrNull()
            return InterceptedVoiceCommand.SetTimer(mins)
        }

        // Alarm
        if (lower.contains("будильник")) {
            val match = ALARM_REGEX.find(lower)
            if (match != null) {
                val h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: 7
                val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                return InterceptedVoiceCommand.SetAlarm(h, m)
            }
        }

        // Calculator
        if (lower == "калькулятор" || lower.contains("открой калькулятор") || lower.contains("запусти калькулятор")) {
            return InterceptedVoiceCommand.OpenCalculator
        }

        // Volume
        if (lower == "громче" || lower.contains("сделай громче") || lower.contains("прибавь звук")) {
            return InterceptedVoiceCommand.AdjustVolume(VolumeAction.UP)
        }
        if (lower == "тише" || lower.contains("сделай тише") || lower.contains("убавь звук")) {
            return InterceptedVoiceCommand.AdjustVolume(VolumeAction.DOWN)
        }
        if (lower == "без звука" || lower == "выключи звук" || lower == "mute" || lower == "мут") {
            return InterceptedVoiceCommand.AdjustVolume(VolumeAction.MUTE)
        }

        return null
    }
}
