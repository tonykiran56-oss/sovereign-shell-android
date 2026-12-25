package com.example

import com.example.ambient.AmbientActionType
import com.example.ambient.AmbientNoticeKind
import com.example.ambient.ProactivePolicyEngine
import com.example.model.TargetBackend
import com.example.telemetry.ThermalLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProactivePolicyEngineTest {

    @Test
    fun dischargeThresholdsAnnouncedOnceAndNoBounceSpam() {
        val engine = ProactivePolicyEngine()
        val t = 1_000_000L

        assertNull(engine.evaluateBattery(50, isCharging = false, isQuiet = false, nowMs = t))

        val n35 = engine.evaluateBattery(35, isCharging = false, isQuiet = false, nowMs = t + 1000)
        assertEquals(AmbientNoticeKind.BATTERY_LOW_35, n35?.kind)
        // Bouncing 36 -> 35 must not repeat
        assertNull(engine.evaluateBattery(36, isCharging = false, isQuiet = false, nowMs = t + 2000))
        assertNull(engine.evaluateBattery(35, isCharging = false, isQuiet = false, nowMs = t + 3000))
        assertFalse(engine.state.ecoModeActive)

        val n20 = engine.evaluateBattery(20, isCharging = false, isQuiet = false, nowMs = t + 4000)
        assertEquals(AmbientNoticeKind.BATTERY_ECO_20, n20?.kind)
        assertTrue(engine.state.ecoModeActive)
        assertFalse(engine.state.heavyModelsBlocked)
        assertNull(engine.evaluateBattery(21, isCharging = false, isQuiet = false, nowMs = t + 5000))
        assertNull(engine.evaluateBattery(20, isCharging = false, isQuiet = false, nowMs = t + 6000))

        val n15 = engine.evaluateBattery(15, isCharging = false, isQuiet = false, nowMs = t + 7000)
        assertEquals(AmbientNoticeKind.BATTERY_BLOCK_15, n15?.kind)
        assertTrue(engine.state.ecoModeActive)
        assertTrue(engine.state.heavyModelsBlocked)
        assertNull(engine.evaluateBattery(14, isCharging = false, isQuiet = false, nowMs = t + 8000))
    }

    @Test
    fun chargeThresholdsAndCycleResetWork() {
        val engine = ProactivePolicyEngine()
        val t = 2_000_000L

        // Drop to 15% first
        assertNotNull(engine.evaluateBattery(15, isCharging = false, isQuiet = false, nowMs = t))
        assertTrue(engine.state.heavyModelsBlocked)

        // Plug in -> lifts eco/block flags immediately
        assertNull(engine.evaluateBattery(50, isCharging = true, isQuiet = false, nowMs = t + 1000))
        assertFalse(engine.state.ecoModeActive)
        assertFalse(engine.state.heavyModelsBlocked)

        val opt = engine.evaluateBattery(78, isCharging = true, isQuiet = false, nowMs = t + 2000)
        assertEquals(AmbientNoticeKind.BATTERY_OPT_80, opt?.kind)
        assertNull(engine.evaluateBattery(80, isCharging = true, isQuiet = false, nowMs = t + 3000))

        val full = engine.evaluateBattery(100, isCharging = true, isQuiet = false, nowMs = t + 4000)
        assertEquals(AmbientNoticeKind.BATTERY_FULL_100, full?.kind)
        assertNull(engine.evaluateBattery(100, isCharging = true, isQuiet = false, nowMs = t + 5000))

        // Unplug and discharge again -> 35% fires again in the new cycle
        assertNull(engine.evaluateBattery(90, isCharging = false, isQuiet = false, nowMs = t + 6000))
        val n35Again = engine.evaluateBattery(34, isCharging = false, isQuiet = false, nowMs = t + 7000)
        assertEquals(AmbientNoticeKind.BATTERY_LOW_35, n35Again?.kind)
    }

    @Test
    fun thermalGateWarnsBlocksAndRespectsCooldown() {
        val engine = ProactivePolicyEngine()
        val t = 10_000_000L

        val warn = engine.evaluateThermal(ThermalLevel.ELEVATED, 40.2f, isQuiet = false, nowMs = t)
        assertEquals(AmbientNoticeKind.THERMAL_WARN, warn?.kind)
        assertFalse(engine.state.thermalBlocked)

        // Inside 5-min cooldown: suppressed, though critical flag still flips
        assertNull(engine.evaluateThermal(ThermalLevel.CRITICAL, 46.0f, isQuiet = false, nowMs = t + 60_000L))
        assertTrue(engine.state.thermalBlocked)

        // After cooldown: fires critical alert
        val crit = engine.evaluateThermal(
            ThermalLevel.CRITICAL,
            46.5f,
            isQuiet = false,
            nowMs = t + ProactivePolicyEngine.THERMAL_COOLDOWN_MS + 1000L
        )
        assertEquals(AmbientNoticeKind.THERMAL_CRITICAL, crit?.kind)

        // Back to normal clears block
        assertNull(engine.evaluateThermal(ThermalLevel.NORMAL, 34.0f, isQuiet = false, nowMs = t + 400_000L))
        assertFalse(engine.state.thermalBlocked)
    }

    @Test
    fun heavyModelDetectionCoversSizesAndParamTags() {
        assertTrue(ProactivePolicyEngine.isHeavyGgufModel("qwen2.5-3b-instruct-q4.gguf", 1_900_000_000L))
        assertTrue(ProactivePolicyEngine.isHeavyGgufModel("llama-8b.gguf", 500_000_000L))
        assertTrue(ProactivePolicyEngine.isHeavyGgufModel("custom-quant.gguf", 1_250_000_000L))
        assertFalse(ProactivePolicyEngine.isHeavyGgufModel("qwen2.5-0.5b-q4_k_m.gguf", 380_000_000L))
        assertFalse(ProactivePolicyEngine.isHeavyGgufModel("tiny-1.5b-q4.gguf", 980_000_000L))
    }

    @Test
    fun welcomeBackRequiresPauseAndRespectsCooldown() {
        val engine = ProactivePolicyEngine()
        val t = 100_000_000L

        assertNull(engine.evaluateUserPresent(20L * 60_000L, "Купить кабель", isQuiet = false, nowMs = t))
        val welcome = engine.evaluateUserPresent(52L * 60_000L, "Купить кабель", isQuiet = false, nowMs = t + 1000)
        assertEquals(AmbientNoticeKind.WELCOME_BACK, welcome?.kind)
        assertTrue(welcome?.message?.contains("Купить кабель") == true)

        // Repeat within 60-min cooldown suppressed
        assertNull(engine.evaluateUserPresent(90L * 60_000L, "Задача", isQuiet = false, nowMs = t + 15L * 60_000L))

        // After 60 min fires again
        val second = engine.evaluateUserPresent(
            90L * 60_000L,
            null,
            isQuiet = true,
            nowMs = t + ProactivePolicyEngine.WELCOME_BACK_COOLDOWN_MS + 5000L
        )
        assertEquals(AmbientNoticeKind.WELCOME_BACK, second?.kind)
        assertTrue(second?.isSilent == true)
    }

    @Test
    fun pcConnectivityProposesSwitchOnlineAndWarnsOffline() {
        val engine = ProactivePolicyEngine()
        val t = 50_000_000L

        val avail = engine.evaluatePcConnectivity(
            isOnline = true,
            agentVersion = "1.0.8",
            activeBackend = TargetBackend.LOCAL_JNI,
            isQuiet = false,
            nowMs = t
        )
        assertEquals(AmbientNoticeKind.PC_AVAILABLE, avail?.kind)
        assertEquals(AmbientActionType.SWITCH_TO_PC, avail?.actionType)

        // Same online state does not repeat
        assertNull(
            engine.evaluatePcConnectivity(
                isOnline = true,
                agentVersion = "1.0.8",
                activeBackend = TargetBackend.LOCAL_JNI,
                isQuiet = false,
                nowMs = t + 20_000L
            )
        )

        // Drop while on PC_AGENT warns preemptively
        val lost = engine.evaluatePcConnectivity(
            isOnline = false,
            agentVersion = null,
            activeBackend = TargetBackend.PC_AGENT,
            isQuiet = false,
            nowMs = t + 30_000L
        )
        assertEquals(AmbientNoticeKind.PC_LOST, lost?.kind)
        assertEquals(AmbientActionType.SWITCH_TO_LOCAL_JNI, lost?.actionType)
    }

    @Test
    fun contextHygieneTriggersAbove85AndResetsAt75() {
        val engine = ProactivePolicyEngine()
        val t = 80_000_000L

        assertNull(engine.evaluateContextHygiene(85, isPcBackend = false, isQuiet = false, nowMs = t))
        assertNull(engine.evaluateContextHygiene(95, isPcBackend = true, isQuiet = false, nowMs = t))

        val warn = engine.evaluateContextHygiene(86, isPcBackend = false, isQuiet = false, nowMs = t + 1000)
        assertEquals(AmbientNoticeKind.CTX_HYGIENE_85, warn?.kind)
        assertEquals(AmbientActionType.SAVE_SUMMARY_AND_CLEAR, warn?.actionType)

        // Still latched above 75
        assertNull(engine.evaluateContextHygiene(92, isPcBackend = false, isQuiet = false, nowMs = t + 300_000L))
        assertNull(engine.evaluateContextHygiene(78, isPcBackend = false, isQuiet = false, nowMs = t + 310_000L))

        // Reset at 75
        assertNull(engine.evaluateContextHygiene(75, isPcBackend = false, isQuiet = false, nowMs = t + 320_000L))

        // After cooldown can trigger again
        val warnAgain = engine.evaluateContextHygiene(
            88,
            isPcBackend = false,
            isQuiet = true,
            nowMs = t + ProactivePolicyEngine.CTX_HYGIENE_COOLDOWN_MS + 5000L
        )
        assertEquals(AmbientNoticeKind.CTX_HYGIENE_85, warnAgain?.kind)
        assertTrue(warnAgain?.isSilent == true)
    }

    @Test
    fun quietModeRespectsNightHoursAndLowLight() {
        val engine = ProactivePolicyEngine()
        assertTrue(engine.isQuietModeActive(hourOfDay = 23, ambientLux = 500f))
        assertTrue(engine.isQuietModeActive(hourOfDay = 3, ambientLux = 500f))
        assertTrue(engine.isQuietModeActive(hourOfDay = 7, ambientLux = 500f))
        assertFalse(engine.isQuietModeActive(hourOfDay = 8, ambientLux = 500f))
        assertFalse(engine.isQuietModeActive(hourOfDay = 14, ambientLux = null))
        assertFalse(engine.isQuietModeActive(hourOfDay = 14, ambientLux = 25f))
        assertTrue(engine.isQuietModeActive(hourOfDay = 14, ambientLux = 3f))
        assertTrue(engine.isQuietModeActive(hourOfDay = 14, ambientLux = 5f))
    }
}
