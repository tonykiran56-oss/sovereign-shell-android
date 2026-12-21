package com.example

import com.example.actions.InterceptedVoiceCommand
import com.example.actions.VoiceCommandInterceptor
import com.example.actions.VolumeAction
import com.example.data.ReadmeRagIndexer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadmeRagAndVoiceTest {

    @Test
    fun chunkMarkdown_extractsSearchableFlashlightChunkAndStripsTextTrees() {
        val sample = """
            # Sovereign Shell v7.0

            ## Фонарик
            Фонарик — Quick Action на вкладке Chat или мгновенная голосовая команда «включи фонарик».

            ```text
            app/
              src/main/java/
            ```

            ## Синхронизация памяти
            Синхронизация памяти с ПК выполняется через POST /api/v1/memory/sync на порту 8765.
        """.trimIndent()

        val chunks = ReadmeRagIndexer.chunkMarkdown(sample)
        assertTrue(chunks.isNotEmpty())
        assertTrue(chunks.all { it.source == ReadmeRagIndexer.README_SOURCE })

        val flashlight = chunks.firstOrNull { it.content.contains("Quick Action") && it.title.contains("Фонарик") }
        assertNotNull("Expected searchable flashlight chunk", flashlight)
        assertTrue("Expected directory tree stripped", chunks.none { it.content.contains("src/main/java/") })
    }

    @Test
    fun voiceInterceptor_handlesInstantCommands() {
        assertEquals(InterceptedVoiceCommand.Stop, VoiceCommandInterceptor.parse("стоп"))
        assertEquals(InterceptedVoiceCommand.Stop, VoiceCommandInterceptor.parse("Остановись!"))
        assertEquals(InterceptedVoiceCommand.Retry, VoiceCommandInterceptor.parse("повтори"))
        assertEquals(InterceptedVoiceCommand.TellTime, VoiceCommandInterceptor.parse("сколько времени?"))

        assertEquals(
            InterceptedVoiceCommand.SetFlashlight(true),
            VoiceCommandInterceptor.parse("включи фонарик")
        )
        assertEquals(
            InterceptedVoiceCommand.SetFlashlight(false),
            VoiceCommandInterceptor.parse("выключи фонарик")
        )
        assertEquals(
            InterceptedVoiceCommand.SaveNote("купить молоко"),
            VoiceCommandInterceptor.parse("запиши купить молоко")
        )
        assertEquals(
            InterceptedVoiceCommand.SetTimer(15),
            VoiceCommandInterceptor.parse("таймер на 15 минут")
        )
        assertEquals(
            InterceptedVoiceCommand.SetAlarm(7, 30),
            VoiceCommandInterceptor.parse("будильник на 7:30")
        )
        assertEquals(
            InterceptedVoiceCommand.OpenCalculator,
            VoiceCommandInterceptor.parse("открой калькулятор")
        )
        assertEquals(
            InterceptedVoiceCommand.AdjustVolume(VolumeAction.UP),
            VoiceCommandInterceptor.parse("сделай громче")
        )
        assertEquals(
            InterceptedVoiceCommand.AdjustVolume(VolumeAction.DOWN),
            VoiceCommandInterceptor.parse("тише")
        )
        assertEquals(
            InterceptedVoiceCommand.AdjustVolume(VolumeAction.MUTE),
            VoiceCommandInterceptor.parse("без звука")
        )
    }

    @Test
    fun voiceInterceptor_passesInformationalQuestionsToReadmeRag() {
        assertNull(VoiceCommandInterceptor.parse("как включить фонарик?"))
        assertNull(VoiceCommandInterceptor.parse("как синхронизировать память?"))
        assertNull(VoiceCommandInterceptor.parse("расскажи про таймер и будильник"))
        assertNull(VoiceCommandInterceptor.parse("где находится калькулятор?"))
        assertNull(VoiceCommandInterceptor.parse("как выбрать модель?"))
    }
}
