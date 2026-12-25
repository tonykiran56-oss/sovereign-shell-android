package com.example.actions

import com.example.model.MemoryEntry
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class StructuredNotificationRecord(
    val kind: String, // "finance", "delivery", "calendar", "info"
    val amount: String = "",
    val currency: String = "",
    val date: String = "",
    val trackNumber: String = "",
    val merchant: String = "",
    val summary: String = ""
) {
    fun toJsonString(): String = JSONObject().apply {
        put("kind", kind)
        if (amount.isNotBlank()) put("amount", amount)
        if (currency.isNotBlank()) put("currency", currency)
        if (date.isNotBlank()) put("date", date)
        if (trackNumber.isNotBlank()) put("track_number", trackNumber)
        if (merchant.isNotBlank()) put("merchant", merchant)
        put("summary", summary)
    }.toString()
}

data class StructuredTodoItem(
    val task: String,
    val priority: String = "medium", // "high", "medium", "low"
    val tags: List<String> = emptyList(),
    val due: String = ""
)

data class StructuredTodoList(
    val title: String,
    val items: List<StructuredTodoItem>
) {
    fun toJsonString(): String = JSONObject().apply {
        put("title", title)
        put("items", JSONArray().apply {
            items.forEach { item ->
                put(
                    JSONObject().apply {
                        put("task", item.task)
                        put("priority", item.priority)
                        put("tags", JSONArray(item.tags))
                        if (item.due.isNotBlank()) put("due", item.due)
                    }
                )
            }
        })
    }.toString()
}

/**
 * Structured Output (v10.3 — "JSON из хаоса"):
 *  - Builds strict compact JSON prompts for small local Qwen 2.5/3 models
 *  - Parses strict JSON replies (stripping `<think>` and Markdown fences)
 *  - Provides deterministic regex/heuristic extraction fallback for zero-RAM SMS/receipt/delivery parsing (manual text/clipboard input — no background NotificationListenerService)
 *  - Converts parsed records into `MemoryEntry` objects saved locally in SQLite `memory.db`
 */
object StructuredOutputParser {

    const val SOURCE_SMS_JSON = "sms_json"
    const val SOURCE_TODO_JSON = "todo_json"

    private val TODO_TRIGGERS = listOf(
        "список дел:", "задачи:", "todo:", "туду:", "распиши задачи", "сделай todo", "в json задачи"
    )
    private val NOTIFICATION_PARSE_TRIGGERS = listOf(
        "смс:", "sms:", "чек:", "уведомление:", "доставка:", "разбери смс:", "разбери sms:"
    )

    private val AMOUNT_REGEX = Regex(
        "(\\d{1,3}(?:[\\s\\u00A0]\\d{3})*(?:[.,]\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)\\s*(₽|руб\\.?|rub|р\\.|usd|\\$|eur|€)",
        RegexOption.IGNORE_CASE
    )
    private val DATE_REGEX = Regex(
        "(\\b\\d{1,2}[./]\\d{1,2}(?:[./]\\d{2,4})?\\b|\\bсегодня\\b|\\bзавтра\\b|\\bпослезавтра\\b)",
        RegexOption.IGNORE_CASE
    )
    private val TRACK_REGEX = Regex(
        "(?:трек(?:[-\\s]?номер)?|track(?:ing)?|№\\s*заказа|заказ\\s*№?|отправление)\\s*[:#№-]?\\s*([A-Z0-9-]{6,22})",
        RegexOption.IGNORE_CASE
    )
    private val INTERNATIONAL_TRACK_REGEX = Regex("\\b([A-Z]{2}\\d{9}[A-Z]{2})\\b")

    private val FINANCE_HINTS = listOf(
        "списание", "покупка", "перевод", "зачисление", "оплата", "баланс", "пополнение",
        "чек", "возврат", "счёт", "счет", "карта", "mir", "visa", "mastercard", "сбп"
    )
    private val DELIVERY_HINTS = listOf(
        "доставка", "заказ", "трек", "track", "посылка", "пункт выдачи", "пвз", "курьер",
        "почта", "сдэк", "cdek", "ozon", "wildberries", "яндекс маркет", "выдачи"
    )
    private val CALENDAR_HINTS = listOf(
        "встреча", "созвон", "напоминание", "приём", "прием", "запись", "дедлайн", "deadline"
    )

    fun isTodoExtractionCommand(rawInput: String): Boolean {
        val lower = rawInput.trim().lowercase(Locale.ROOT)
        return TODO_TRIGGERS.any { lower.startsWith(it) || lower.contains(" $it") }
    }

    fun stripTodoPrefix(rawInput: String): String {
        val trimmed = rawInput.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        for (prefix in TODO_TRIGGERS) {
            if (lower.startsWith(prefix)) {
                return trimmed.substring(prefix.length).trim().ifBlank { trimmed }
            }
        }
        return trimmed
    }

    fun isNotificationParseCommand(rawInput: String): Boolean {
        val lower = rawInput.trim().lowercase(Locale.ROOT)
        return NOTIFICATION_PARSE_TRIGGERS.any { lower.startsWith(it) }
    }

    fun stripNotificationPrefix(rawInput: String): String {
        val trimmed = rawInput.trim()
        val lower = trimmed.lowercase(Locale.ROOT)
        for (prefix in NOTIFICATION_PARSE_TRIGGERS) {
            if (lower.startsWith(prefix)) {
                return trimmed.substring(prefix.length).trim().ifBlank { trimmed }
            }
        }
        return trimmed
    }

    fun isRelevantNotification(title: String, text: String): Boolean {
        val combined = "$title $text".trim().lowercase(Locale.ROOT)
        if (combined.length < 8) return false
        return AMOUNT_REGEX.containsMatchIn(combined) ||
            TRACK_REGEX.containsMatchIn(combined) ||
            INTERNATIONAL_TRACK_REGEX.containsMatchIn("$title $text") ||
            FINANCE_HINTS.any { combined.contains(it) } ||
            DELIVERY_HINTS.any { combined.contains(it) } ||
            CALENDAR_HINTS.any { combined.contains(it) }
    }

    fun buildNotificationExtractionPrompt(appLabel: String, title: String, body: String): String = """
        Верни ТОЛЬКО валидный JSON без пояснений по схеме:
        {"kind":"finance|delivery|calendar|info","amount":"","currency":"","date":"","track_number":"","merchant":"","summary":""}

        Уведомление [$appLabel]
        Заголовок: $title
        Текст: $body
    """.trimIndent()

    fun buildTodoExtractionPrompt(rawVoiceNote: String): String = """
        Преобразуй текст в ТОЛЬКО валидный JSON без пояснений по схеме:
        {"title":"Задачи","items":[{"task":"","priority":"high|medium|low","tags":["тег"],"due":""}]}

        Текст: $rawVoiceNote
    """.trimIndent()

    fun parseNotificationJson(rawModelOutput: String): StructuredNotificationRecord? {
        val jsonStr = SmartRouter.extractJsonObjectString(rawModelOutput) ?: return null
        val obj = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return null
        val kind = obj.optString("kind", "info").ifBlank { "info" }.lowercase(Locale.ROOT)
        val summary = obj.optString("summary", "").trim()
        val amount = obj.optString("amount", "").trim()
        val currency = obj.optString("currency", "").trim()
        val date = obj.optString("date", "").trim()
        val track = obj.optString("track_number", "").trim()
        val merchant = obj.optString("merchant", "").trim()
        if (summary.isBlank() && amount.isBlank() && track.isBlank()) return null
        return StructuredNotificationRecord(
            kind = kind,
            amount = amount,
            currency = currency,
            date = date,
            trackNumber = track,
            merchant = merchant,
            summary = summary.ifBlank { listOf(merchant, amount, currency, track).filter { it.isNotBlank() }.joinToString(" ") }
        )
    }

    fun parseTodoJson(rawModelOutput: String): StructuredTodoList? {
        val jsonStr = SmartRouter.extractJsonObjectString(rawModelOutput) ?: return null
        val obj = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return null
        val arr = obj.optJSONArray("items") ?: return null
        val title = obj.optString("title", "TODO").ifBlank { "TODO" }.trim()
        val items = mutableListOf<StructuredTodoItem>()
        for (i in 0 until arr.length()) {
            val it = arr.optJSONObject(i) ?: continue
            val task = it.optString("task", "").trim()
            if (task.isEmpty()) continue
            val prio = it.optString("priority", "medium").lowercase(Locale.ROOT)
                .let { p -> if (p in setOf("high", "medium", "low")) p else "medium" }
            val due = it.optString("due", "").trim()
            val tagsArr = it.optJSONArray("tags")
            val tags = if (tagsArr != null) {
                List(tagsArr.length()) { idx -> tagsArr.optString(idx).trim() }.filter { it.isNotBlank() }
            } else {
                emptyList()
            }
            items.add(StructuredTodoItem(task = task, priority = prio, tags = tags, due = due))
        }
        return if (items.isNotEmpty()) StructuredTodoList(title = title, items = items) else null
    }

    /**
     * Lightweight zero-RAM extraction for pasted SMS/receipt/delivery text (works without loading GGUF or NotificationListenerService).
     */
    fun extractNotificationHeuristic(
        appLabel: String,
        title: String,
        body: String,
        nowMs: Long = System.currentTimeMillis()
    ): StructuredNotificationRecord {
        val full = "$title. $body".trim()
        val lower = full.lowercase(Locale.ROOT)

        val amountMatch = AMOUNT_REGEX.find(full)
        val rawAmount = amountMatch?.groupValues?.get(1)?.replace('\u00A0', ' ')?.trim().orEmpty()
        val rawCurrency = when (amountMatch?.groupValues?.get(2)?.lowercase(Locale.ROOT)?.trim('.')) {
            "₽", "руб", "rub", "р" -> "RUB"
            "$", "usd" -> "USD"
            "€", "eur" -> "EUR"
            else -> amountMatch?.groupValues?.get(2).orEmpty().uppercase(Locale.ROOT)
        }

        val trackMatch = TRACK_REGEX.find(full) ?: INTERNATIONAL_TRACK_REGEX.find(full)
        val trackNumber = trackMatch?.groupValues?.get(1)?.trim().orEmpty()

        val dateMatch = DATE_REGEX.find(full)
        val dateStr = dateMatch?.groupValues?.get(1)?.trim()
            ?: SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date(nowMs))

        val kind = when {
            FINANCE_HINTS.any { lower.contains(it) } || rawAmount.isNotBlank() -> "finance"
            DELIVERY_HINTS.any { lower.contains(it) } || trackNumber.isNotBlank() -> "delivery"
            CALENDAR_HINTS.any { lower.contains(it) } -> "calendar"
            else -> "info"
        }

        val merchant = appLabel.trim().ifBlank { title.take(32) }
        val summary = body.replace(Regex("\\s+"), " ").trim().take(180)
        return StructuredNotificationRecord(
            kind = kind,
            amount = rawAmount,
            currency = rawCurrency,
            date = dateStr,
            trackNumber = trackNumber,
            merchant = merchant,
            summary = summary
        )
    }

    /**
     * Deterministic fallback TODO extractor from voice notes / messy text.
     */
    fun extractTodoHeuristic(rawVoiceNote: String): StructuredTodoList {
        val body = stripTodoPrefix(rawVoiceNote)
        val parts = body
            .split(Regex("(?:\\n+|;|,\\s+(?=купить|позвонить|сделать|написать|отправить|проверить|оплатить|забрать))", RegexOption.IGNORE_CASE))
            .map { it.trim().trimStart('-', '*', '•', ' ') }
            .filter { it.length >= 3 }
        val finalParts = if (parts.isEmpty()) listOf(body.trim()) else parts

        val items = finalParts.map { task ->
            val l = task.lowercase(Locale.ROOT)
            val priority = when {
                l.contains("срочн") || l.contains("важн") || l.contains("сегодня") || l.contains("asap") -> "high"
                l.contains("потом") || l.contains("не срочн") || l.contains("когда-нибудь") -> "low"
                else -> "medium"
            }
            val due = DATE_REGEX.find(l)?.groupValues?.get(1).orEmpty()
            val tags = mutableListOf<String>()
            if (l.contains("куп") || l.contains("магаз")) tags.add("покупки")
            if (l.contains("позвон") || l.contains("встреч") || l.contains("напис")) tags.add("связь")
            if (l.contains("код") || l.contains("сервер") || l.contains("пк") || l.contains("бэкап")) tags.add("dev")
            if (l.contains("оплат") || l.contains("счет") || l.contains("банк")) tags.add("финансы")
            if (tags.isEmpty()) tags.add("общее")

            StructuredTodoItem(task = task, priority = priority, tags = tags, due = due)
        }
        return StructuredTodoList(title = "TODO", items = items)
    }

    fun toMemoryEntry(record: StructuredNotificationRecord, nowMs: Long = System.currentTimeMillis()): MemoryEntry {
        val badge = when (record.kind) {
            "finance" -> "💳 Финансы"
            "delivery" -> "📦 Доставка"
            "calendar" -> "📅 Событие"
            else -> "🔔 Уведомление"
        }
        val title = buildString {
            append(badge)
            if (record.amount.isNotBlank()) {
                append(": ").append(record.amount)
                if (record.currency.isNotBlank()) append(' ').append(record.currency)
            } else if (record.trackNumber.isNotBlank()) {
                append(": ").append(record.trackNumber)
            } else if (record.merchant.isNotBlank()) {
                append(": ").append(record.merchant.take(28))
            }
        }
        val content = buildString {
            append(record.summary)
            append("\nJSON: ").append(record.toJsonString())
        }
        return MemoryEntry(
            id = "sms_${UUID.randomUUID().toString().take(8)}",
            title = title.take(64),
            content = content,
            source = SOURCE_SMS_JSON,
            timestamp = nowMs,
            updatedAt = nowMs
        )
    }

    fun toMemoryEntry(todo: StructuredTodoList, nowMs: Long = System.currentTimeMillis()): MemoryEntry {
        val readable = todo.items.joinToString("\n") { item ->
            val tagsStr = if (item.tags.isNotEmpty()) " [${item.tags.joinToString(", ")}]" else ""
            val dueStr = if (item.due.isNotBlank()) " (до ${item.due})" else ""
            val prioMark = when (item.priority) {
                "high" -> "!"
                "low" -> "·"
                else -> "-"
            }
            "$prioMark ${item.task}$dueStr$tagsStr"
        }
        return MemoryEntry(
            id = "todo_${UUID.randomUUID().toString().take(8)}",
            title = "TODO (${todo.items.size})".take(64),
            content = "$readable\nJSON: ${todo.toJsonString()}",
            source = SOURCE_TODO_JSON,
            timestamp = nowMs,
            updatedAt = nowMs
        )
    }
}
