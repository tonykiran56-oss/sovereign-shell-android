package com.example

import com.example.ambient.AmbientCoreLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AmbientCoreLogicTest {

    @Test
    fun afterthoughtHardGateRejectsAbortErrorsAndStopMarkers() {
        assertFalse(AmbientCoreLogic.shouldRunAfterthought(isAborted = true, isQuickActionOrSmallTalk = false, responseText = "Нормальный длинный ответ."))
        assertFalse(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = true, responseText = "Фонарик включён."))
        assertFalse(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = false, responseText = "Произошла ошибка сети."))
        assertFalse(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = false, responseText = "Недостаточно данных для ответа."))
        assertFalse(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = false, responseText = "К сожалению, не могу выполнить эту команду."))
        assertFalse(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = false, responseText = "Ответ", isError = true))
        assertFalse(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = false, responseText = "Понял, ок."))
        assertFalse(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = false, responseText = "[JNI Error] модель не загружена"))
        assertTrue(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = false, responseText = "Готово, записал."))
        assertTrue(AmbientCoreLogic.shouldRunAfterthought(isAborted = false, isQuickActionOrSmallTalk = false, responseText = "Пользователь планирует обновить локальную модель завтра утром."))
        assertEquals(100, AmbientCoreLogic.AFTERTHOUGHT_MAX_TOKENS)
    }

    @Test
    fun parseAfterthoughtJsonHandlesFencesAndPartialNoise() {
        val raw = "```json\n{\"fact\": \"Любит Qwen 2.5 3B\", \"intent\": \"выбор модели\"}\n```"
        val parsed = AmbientCoreLogic.parseAfterthoughtJson(raw)
        assertNotNull(parsed)
        assertEquals("Любит Qwen 2.5 3B", parsed?.fact)
        assertEquals("выбор модели", parsed?.intent)

        val withProse = "Итог диалога:\n```json\n{\"fact\": \"Использует Sovereign Shell\", \"intent\": \"проверка памяти\"}\n```\nГотово."
        val parsedProse = AmbientCoreLogic.parseAfterthoughtJson(withProse)
        assertNotNull(parsedProse)
        assertEquals("Использует Sovereign Shell", parsedProse?.fact)
        assertEquals("проверка памяти", parsedProse?.intent)

        val truncatedBoth = "```json\n{\"fact\": \"Планирует обновить модель до 3B\", \"intent\": \"обновлен"
        val parsedTruncatedBoth = AmbientCoreLogic.parseAfterthoughtJson(truncatedBoth)
        assertNotNull(parsedTruncatedBoth)
        assertEquals("Планирует обновить модель до 3B", parsedTruncatedBoth?.fact)
        assertEquals("обновлен", parsedTruncatedBoth?.intent)

        val truncatedFactOnly = "{\"fact\": \"Проверяет карантин \\\"staging\\\" на Android"
        val parsedTruncatedFact = AmbientCoreLogic.parseAfterthoughtJson(truncatedFactOnly)
        assertNotNull(parsedTruncatedFact)
        assertEquals("Проверяет карантин \"staging\" на Android", parsedTruncatedFact?.fact)
        assertEquals("", parsedTruncatedFact?.intent)

        assertNull(AmbientCoreLogic.parseAfterthoughtJson("Без JSON ответа"))
        assertNull(AmbientCoreLogic.parseAfterthoughtJson("{\"other\": \"value\"}"))
        assertNull(AmbientCoreLogic.parseAfterthoughtJson("{\"fact\": \"\", \"intent\": \"\"}"))
    }

    @Test
    fun temporalAnchorFormatsElapsedAndTimeOfDay() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 35)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis
        val twoHoursTenMinAgo = now - ((2L * 60L + 10L) * 60_000L)
        val anchor = AmbientCoreLogic.buildTemporalAnchor(now, twoHoursTenMinAgo)
        assertEquals("[Системное время: 14:35 (день). Прошло 2 ч. 10 мин. с последнего контакта.]", anchor)

        assertEquals("утро", AmbientCoreLogic.formatTimeOfDayRu(8))
        assertEquals("день", AmbientCoreLogic.formatTimeOfDayRu(15))
        assertEquals("вечер", AmbientCoreLogic.formatTimeOfDayRu(20))
        assertEquals("ночь", AmbientCoreLogic.formatTimeOfDayRu(2))
        assertEquals("ночь", AmbientCoreLogic.formatTimeOfDayRu(23))
    }

    @Test
    fun reflectionThreadsAndSleepTempGateAreBounded() {
        assertEquals(6, AmbientCoreLogic.reflectionThreadsFor(8))
        assertEquals(4, AmbientCoreLogic.reflectionThreadsFor(6))
        assertEquals(2, AmbientCoreLogic.reflectionThreadsFor(4))
        assertEquals(1, AmbientCoreLogic.reflectionThreadsFor(2))

        assertTrue(AmbientCoreLogic.isBatteryCoolEnoughForSleep(37.9f))
        assertFalse(AmbientCoreLogic.isBatteryCoolEnoughForSleep(38.0f))
        assertFalse(AmbientCoreLogic.isBatteryCoolEnoughForSleep(41.2f))
        assertTrue(AmbientCoreLogic.isBatteryCoolEnoughForSleep(null))
    }
}
