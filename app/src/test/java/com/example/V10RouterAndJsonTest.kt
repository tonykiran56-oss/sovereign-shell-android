package com.example

import com.example.actions.ParsedToolCall
import com.example.actions.RouteDestination
import com.example.actions.SmartRouter
import com.example.actions.StructuredOutputParser
import com.example.model.TargetBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class V10RouterAndJsonTest {

    @Test
    fun smartRouter_routesPcTasksAndOffload27b() {
        val backup = SmartRouter.route(
            rawText = "сделай бэкап проекта на ПК",
            currentTarget = TargetBackend.LOCAL_JNI,
            smartRoutingEnabled = true,
            smartOffload27bEnabled = true
        )
        assertEquals(RouteDestination.PC_AGENT, backup.destination)

        val gpu = SmartRouter.route(
            rawText = "проверь загрузку GPU",
            currentTarget = TargetBackend.LOCAL_JNI,
            smartRoutingEnabled = true,
            smartOffload27bEnabled = true
        )
        assertEquals(RouteDestination.PC_AGENT, gpu.destination)

        val offload = SmartRouter.route(
            rawText = "спроектируй архитектуру микросервиса через большую модель 27B",
            currentTarget = TargetBackend.LOCAL_JNI,
            smartRoutingEnabled = true,
            smartOffload27bEnabled = true
        )
        assertEquals(RouteDestination.PC_OFFLOAD_27B, offload.destination)

        val local = SmartRouter.route(
            rawText = "объясни разницу между val и var в Kotlin",
            currentTarget = TargetBackend.LOCAL_JNI,
            smartRoutingEnabled = true,
            smartOffload27bEnabled = true
        )
        assertEquals(RouteDestination.LOCAL_LLM, local.destination)
    }

    @Test
    fun smartRouter_parsesModelFunctionCallJsonWithThinkTags() {
        val modelOut = """
            <think>Нужно отправить на большую модель ПК.</think>
            ```json
            {"tool":"pc_offload_27b","prompt":"Сделай полный аудит кода","reason":"complex"}
            ```
        """.trimIndent()
        val call = SmartRouter.parseFunctionCallJson(modelOut)
        assertTrue(call is ParsedToolCall.OffloadTo27b)
        assertEquals("Сделай полный аудит кода", (call as ParsedToolCall.OffloadTo27b).prompt)
    }

    @Test
    fun structuredOutput_extractsFinanceAndDeliveryNotifications() {
        val finance = StructuredOutputParser.extractNotificationHeuristic(
            appLabel = "Банк",
            title = "Покупка",
            body = "Списание 1 250,50 ₽ 20.12.2026 Магазин Продукты"
        )
        assertEquals("finance", finance.kind)
        assertEquals("1 250,50", finance.amount)
        assertEquals("RUB", finance.currency)
        assertEquals("20.12.2026", finance.date)

        val delivery = StructuredOutputParser.extractNotificationHeuristic(
            appLabel = "Почта",
            title = "Посылка",
            body = "Заказ в пути. Трек-номер: AB123456789RU доставка завтра"
        )
        assertEquals("delivery", delivery.kind)
        assertEquals("AB123456789RU", delivery.trackNumber)
        assertTrue(StructuredOutputParser.isRelevantNotification("Покупка", "Списание 500 ₽"))
        assertFalse(StructuredOutputParser.isRelevantNotification("Погода", "Ясно"))
    }

    @Test
    fun structuredOutput_extractsTodoListAndParsesStrictJson() {
        assertTrue(StructuredOutputParser.isTodoExtractionCommand("задачи: срочно оплатить интернет; купить молоко"))
        val todo = StructuredOutputParser.extractTodoHeuristic("задачи: срочно оплатить интернет; купить молоко")
        assertEquals(2, todo.items.size)
        assertEquals("high", todo.items[0].priority)
        assertTrue(todo.items[0].tags.contains("финансы"))
        assertTrue(todo.items[1].tags.contains("покупки"))

        val entry = StructuredOutputParser.toMemoryEntry(todo)
        assertEquals(StructuredOutputParser.SOURCE_TODO_JSON, entry.source)
        assertTrue(entry.content.contains("JSON:"))

        val parsed = StructuredOutputParser.parseTodoJson("""{"title":"План","items":[{"task":"Тест","priority":"high","tags":["dev"],"due":"завтра"}]}""")
        assertNotNull(parsed)
        assertEquals(1, parsed?.items?.size)
        assertEquals("high", parsed?.items?.first()?.priority)
    }

    @Test
    fun structuredOutput_supportsManualSmsPrefixAndOptInDefaults() {
        assertTrue(StructuredOutputParser.isNotificationParseCommand("смс: Списание 450 ₽"))
        assertTrue(StructuredOutputParser.isNotificationParseCommand("SMS: Track AB123456789RU"))
        assertFalse(StructuredOutputParser.isNotificationParseCommand("Привет, как дела?"))
        assertEquals(
            "Списание 450 ₽",
            StructuredOutputParser.stripNotificationPrefix("смс: Списание 450 ₽")
        )
        val defaults = com.example.model.AppSettingsState()
        assertFalse(defaults.smartRoutingEnabled)
        assertFalse(defaults.smartOffload27bEnabled)
    }
}
