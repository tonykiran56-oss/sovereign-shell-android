package com.example

import com.example.actions.InterceptedVoiceCommand
import com.example.actions.VoiceCommandInterceptor
import com.example.model.DeviceRamHelper
import com.example.model.TargetBackend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V10OptimizationsTest {

    @Test
    fun voiceInterceptor_handlesSmallTalkInstantly() {
        assertTrue(VoiceCommandInterceptor.parse("привет") is InterceptedVoiceCommand.SmallTalkReply)
        assertTrue(VoiceCommandInterceptor.parse("Спасибо!") is InterceptedVoiceCommand.SmallTalkReply)
        assertTrue(VoiceCommandInterceptor.parse("кто ты?") is InterceptedVoiceCommand.SmallTalkReply)
        assertTrue(VoiceCommandInterceptor.parse("что умеешь") is InterceptedVoiceCommand.SmallTalkReply)
        assertTrue(VoiceCommandInterceptor.parse("как дела?") is InterceptedVoiceCommand.SmallTalkReply)
        assertTrue(VoiceCommandInterceptor.parse("пока") is InterceptedVoiceCommand.SmallTalkReply)
    }

    @Test
    fun voiceInterceptor_detectsFollowUpQueries() {
        assertTrue(VoiceCommandInterceptor.isFollowUpQuery("а завтра?"))
        assertTrue(VoiceCommandInterceptor.isFollowUpQuery("а если иначе"))
        assertTrue(VoiceCommandInterceptor.isFollowUpQuery("подробнее"))
        assertTrue(VoiceCommandInterceptor.isFollowUpQuery("продолжи"))
        assertFalse(VoiceCommandInterceptor.isFollowUpQuery("как включить фонарик?"))
        assertFalse(VoiceCommandInterceptor.isFollowUpQuery("расскажи про локальную LLM"))
    }

    @Test
    fun autoContextSizeForModel_respectsRamAndModelFootprint() {
        assertEquals(1024, DeviceRamHelper.autoContextSizeForModel(3, "qwen2.5-1.5b-instruct-q4_k_m.gguf"))
        assertEquals(1024, DeviceRamHelper.autoContextSizeForModel(4, "qwen2.5-3b-instruct-q4_k_m.gguf"))
        assertEquals(2048, DeviceRamHelper.autoContextSizeForModel(4, "qwen2.5-0.5b-instruct-q4_k_m.gguf"))
        assertEquals(2048, DeviceRamHelper.autoContextSizeForModel(6, "Qwen3-4B-Q4_K_M.gguf"))
        assertEquals(3072, DeviceRamHelper.autoContextSizeForModel(6, "qwen2.5-1.5b-instruct-q4_k_m.gguf"))
        assertEquals(4096, DeviceRamHelper.autoContextSizeForModel(8, "gemma-3-4b-it-Q4_K_M.gguf"))
    }

    @Test
    fun targetBackend_autoReleaseMicAfterCommand_trueForAllBackends() {
        assertTrue(TargetBackend.LOCAL_JNI.autoReleaseMicAfterCommand)
        assertTrue(TargetBackend.TERMUX.autoReleaseMicAfterCommand)
        assertTrue(TargetBackend.PC_AGENT.autoReleaseMicAfterCommand)
    }

    @Test
    fun termuxIntentHelper_evaluatesZeroTrustSafetyLevels() {
        assertEquals(
            com.example.actions.CommandSafetyLevel.SAFE_WHITELISTED,
            com.example.actions.TermuxIntentHelper.evaluateCommandSafety("ls -la\ngit status").level
        )
        assertEquals(
            com.example.actions.CommandSafetyLevel.NEEDS_CONFIRMATION,
            com.example.actions.TermuxIntentHelper.evaluateCommandSafety("def hello():\n    print('hi')").level
        )
        assertEquals(
            com.example.actions.CommandSafetyLevel.BLOCKED_DANGEROUS,
            com.example.actions.TermuxIntentHelper.evaluateCommandSafety("rm -rf /").level
        )
        assertEquals(
            com.example.actions.CommandSafetyLevel.BLOCKED_DANGEROUS,
            com.example.actions.TermuxIntentHelper.evaluateCommandSafety("sudo reboot").level
        )
    }

    @Test
    fun spatialHud_autoExpandsOnlyForCodeOrLongOutput() {
        assertFalse(com.example.ui.components.shouldAutoExpandConsole("Привет! Всё готово."))
        assertTrue(com.example.ui.components.shouldAutoExpandConsole("Пример:\n```py\nprint(1)\n```"))
        assertTrue(com.example.ui.components.shouldAutoExpandConsole("a".repeat(420)))
        assertTrue(com.example.ui.components.shouldAutoExpandConsole((1..10).joinToString("\n") { "line $it" }))
    }
}
