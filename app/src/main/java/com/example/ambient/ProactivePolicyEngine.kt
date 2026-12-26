package com.example.ambient

import com.example.model.TargetBackend
import com.example.telemetry.ThermalLevel
import java.util.UUID

enum class AmbientNoticeKind {
    BATTERY_LOW_35,
    BATTERY_ECO_20,
    BATTERY_BLOCK_15,
    BATTERY_OPT_80,
    BATTERY_FULL_100,
    THERMAL_WARN,
    THERMAL_CRITICAL,
    WELCOME_BACK,
    PC_AVAILABLE,
    PC_LOST,
    CTX_HYGIENE_85
}

enum class AmbientActionType {
    NONE,
    SWITCH_TO_PC,
    SWITCH_TO_LOCAL_JNI,
    SAVE_SUMMARY_AND_CLEAR
}

data class AmbientNotice(
    val id: String = UUID.randomUUID().toString(),
    val kind: AmbientNoticeKind,
    val title: String,
    val message: String,
    val isSilent: Boolean,
    val actionLabel: String? = null,
    val actionType: AmbientActionType = AmbientActionType.NONE,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ProactivePolicyState(
    val lastAnnouncedDischargeLevel: Int? = null,
    val lastAnnouncedChargeLevel: Int? = null,
    val lastWasCharging: Boolean? = null,
    val ecoModeActive: Boolean = false,
    val heavyModelsBlocked: Boolean = false,
    val thermalBlocked: Boolean = false,
    val lastThermalWarnMs: Long = 0L,
    val lastWelcomeBackMs: Long = 0L,
    val lastPcAvailableMs: Long = 0L,
    val lastPcLostMs: Long = 0L,
    val lastPcOnline: Boolean? = null,
    val lastCtxHygieneMs: Long = 0L,
    val ctxHygieneWarnedAbove85: Boolean = false
)

/**
 * Pure deterministic policy engine ("Spinal Cord" / Спинной мозг) for Sovereign Shell v11.2.
 * Runs with zero LLM invocation and zero GPU/CPU inference overhead.
 * Enforces anti-spam cycle latches (`lastAnnouncedLevel`), cooldowns, thermal/battery gates,
 * and night/low-light quiet mode.
 */
class ProactivePolicyEngine {

    private var _state = ProactivePolicyState()
    val state: ProactivePolicyState get() = _state

    fun isQuietHours(hourOfDay: Int): Boolean = hourOfDay >= 23 || hourOfDay < 8

    fun isQuietModeActive(hourOfDay: Int, ambientLux: Float?): Boolean {
        if (isQuietHours(hourOfDay)) return true
        // Pitch-dark room (< 5 lux) also keeps voice initiative muted
        return ambientLux != null && ambientLux in 0f..5f
    }

    fun evaluateBattery(
        percent: Int,
        isCharging: Boolean,
        isQuiet: Boolean,
        nowMs: Long
    ): AmbientNotice? {
        val pct = percent.coerceIn(0, 100)
        val prevCharging = _state.lastWasCharging
        var next = _state

        // Reset the opposite direction latch whenever plug state flips
        if (prevCharging != null && prevCharging != isCharging) {
            next = if (isCharging) {
                next.copy(lastAnnouncedDischargeLevel = null)
            } else {
                next.copy(lastAnnouncedChargeLevel = null)
            }
        }
        next = next.copy(lastWasCharging = isCharging)

        if (isCharging) {
            next = next.copy(ecoModeActive = false, heavyModelsBlocked = false)
            return when {
                pct == 100 && next.lastAnnouncedChargeLevel != 100 -> {
                    _state = next.copy(lastAnnouncedChargeLevel = 100)
                    AmbientNotice(
                        kind = AmbientNoticeKind.BATTERY_FULL_100,
                        title = "Заряд 100%",
                        message = "Батарея полностью заряжена. Устройство готово к автономной работе.",
                        isSilent = isQuiet,
                        timestampMs = nowMs
                    )
                }
                pct in 75..80 && (next.lastAnnouncedChargeLevel == null || next.lastAnnouncedChargeLevel < 75) -> {
                    _state = next.copy(lastAnnouncedChargeLevel = 80)
                    AmbientNotice(
                        kind = AmbientNoticeKind.BATTERY_OPT_80,
                        title = "Оптимальный заряд ($pct%)",
                        message = "Достигнут оптимальный уровень 75–80% для сохранения ресурса АКБ.",
                        isSilent = isQuiet,
                        timestampMs = nowMs
                    )
                }
                else -> {
                    _state = next
                    null
                }
            }
        } else {
            return when {
                pct <= 15 -> {
                    val shouldNotify = next.lastAnnouncedDischargeLevel == null || next.lastAnnouncedDischargeLevel > 15
                    _state = next.copy(
                        ecoModeActive = true,
                        heavyModelsBlocked = true,
                        lastAnnouncedDischargeLevel = if (shouldNotify) 15 else next.lastAnnouncedDischargeLevel
                    )
                    if (shouldNotify) {
                        AmbientNotice(
                            kind = AmbientNoticeKind.BATTERY_BLOCK_15,
                            title = "Критический заряд ($pct%)",
                            message = "Запуск тяжёлых GGUF-моделей заблокирован до подключения питания.",
                            isSilent = isQuiet,
                            timestampMs = nowMs
                        )
                    } else null
                }
                pct <= 20 -> {
                    val shouldNotify = next.lastAnnouncedDischargeLevel == null || next.lastAnnouncedDischargeLevel > 20
                    _state = next.copy(
                        ecoModeActive = true,
                        heavyModelsBlocked = false,
                        lastAnnouncedDischargeLevel = if (shouldNotify) 20 else next.lastAnnouncedDischargeLevel
                    )
                    if (shouldNotify) {
                        AmbientNotice(
                            kind = AmbientNoticeKind.BATTERY_ECO_20,
                            title = "Экономный режим ($pct%)",
                            message = "Локальная модель переведена в экономный режим (ограничение длины ответа).",
                            isSilent = isQuiet,
                            timestampMs = nowMs
                        )
                    } else null
                }
                pct <= 35 -> {
                    val shouldNotify = next.lastAnnouncedDischargeLevel == null || next.lastAnnouncedDischargeLevel > 35
                    _state = next.copy(
                        ecoModeActive = false,
                        heavyModelsBlocked = false,
                        lastAnnouncedDischargeLevel = if (shouldNotify) 35 else next.lastAnnouncedDischargeLevel
                    )
                    if (shouldNotify) {
                        AmbientNotice(
                            kind = AmbientNoticeKind.BATTERY_LOW_35,
                            title = "Снижение заряда ($pct%)",
                            message = "Рекомендуется подключить зарядку перед длительными локальными задачами.",
                            isSilent = isQuiet,
                            timestampMs = nowMs
                        )
                    } else null
                }
                else -> {
                    _state = next.copy(ecoModeActive = false, heavyModelsBlocked = false)
                    null
                }
            }
        }
    }

    fun evaluateThermal(
        thermalLevel: ThermalLevel,
        tempC: Float?,
        isQuiet: Boolean,
        nowMs: Long
    ): AmbientNotice? {
        val isCritical = thermalLevel == ThermalLevel.CRITICAL
        val isElevated = thermalLevel == ThermalLevel.ELEVATED
        val cooldownPassed = (nowMs - _state.lastThermalWarnMs) >= THERMAL_COOLDOWN_MS

        _state = _state.copy(thermalBlocked = isCritical)
        if (!isCritical && !isElevated) return null
        if (!cooldownPassed) return null

        _state = _state.copy(lastThermalWarnMs = nowMs)
        val tempLabel = tempC?.let { " (${String.format("%.1f", it)}°C)" }.orEmpty()
        return if (isCritical) {
            AmbientNotice(
                kind = AmbientNoticeKind.THERMAL_CRITICAL,
                title = "Перегрев$tempLabel",
                message = "Thermal Gate: запуск тяжёлых GGUF временно приостановлен для охлаждения.",
                isSilent = isQuiet,
                timestampMs = nowMs
            )
        } else {
            AmbientNotice(
                kind = AmbientNoticeKind.THERMAL_WARN,
                title = "Повышенный нагрев$tempLabel",
                message = "Температура выше нормы — генерация ограничена для бережной работы.",
                isSilent = isQuiet,
                timestampMs = nowMs
            )
        }
    }

    fun evaluateUserPresent(
        pausedMs: Long,
        topTaskText: String?,
        isQuiet: Boolean,
        nowMs: Long
    ): AmbientNotice? {
        if (pausedMs < WELCOME_BACK_MIN_PAUSE_MS) return null
        if ((nowMs - _state.lastWelcomeBackMs) < WELCOME_BACK_COOLDOWN_MS) return null

        _state = _state.copy(lastWelcomeBackMs = nowMs)
        val elapsedLabel = formatElapsedRu(pausedMs)
        val taskSuffix = if (!topTaskText.isNullOrBlank()) {
            " Актуально: ${topTaskText.take(90)}"
        } else {
            " Активных задач в списке нет."
        }
        return AmbientNotice(
            kind = AmbientNoticeKind.WELCOME_BACK,
            title = "С возвращением ($elapsedLabel)",
            message = "Пауза $elapsedLabel.$taskSuffix",
            isSilent = isQuiet,
            timestampMs = nowMs
        )
    }

    fun evaluatePcConnectivity(
        isOnline: Boolean,
        agentVersion: String?,
        activeBackend: TargetBackend,
        isQuiet: Boolean,
        nowMs: Long
    ): AmbientNotice? {
        val prevOnline = _state.lastPcOnline
        _state = _state.copy(lastPcOnline = isOnline)

        return if (isOnline) {
            val transitionUp = prevOnline == false || prevOnline == null
            val cooldownOk = (nowMs - _state.lastPcAvailableMs) >= PC_AVAILABLE_COOLDOWN_MS
            if (!transitionUp || !cooldownOk) return null
            if (activeBackend == TargetBackend.PC_AGENT && prevOnline == null) return null

            _state = _state.copy(lastPcAvailableMs = nowMs)
            val verLabel = agentVersion?.let { " v$it" }.orEmpty()
            AmbientNotice(
                kind = AmbientNoticeKind.PC_AVAILABLE,
                title = "PC AGENT доступен$verLabel",
                message = "Связь с ПК установлена — можно использовать мощные модели.",
                isSilent = isQuiet,
                actionLabel = if (activeBackend != TargetBackend.PC_AGENT) "На PC AGENT" else null,
                actionType = if (activeBackend != TargetBackend.PC_AGENT) AmbientActionType.SWITCH_TO_PC else AmbientActionType.NONE,
                timestampMs = nowMs
            )
        } else {
            val transitionDown = prevOnline == true
            val inPcMode = activeBackend == TargetBackend.PC_AGENT
            val cooldownOk = (nowMs - _state.lastPcLostMs) >= PC_LOST_COOLDOWN_MS
            if (!inPcMode || (!transitionDown && prevOnline != null) || !cooldownOk) return null

            _state = _state.copy(lastPcLostMs = nowMs)
            AmbientNotice(
                kind = AmbientNoticeKind.PC_LOST,
                title = "Потеряна связь с ПК",
                message = "Сеть недоступна — перейдите в автономный режим до 60с таймаута.",
                isSilent = isQuiet,
                actionLabel = "На LOCAL JNI",
                actionType = AmbientActionType.SWITCH_TO_LOCAL_JNI,
                timestampMs = nowMs
            )
        }
    }

    fun evaluateContextHygiene(
        usagePercent: Int,
        isPcBackend: Boolean,
        isQuiet: Boolean,
        nowMs: Long
    ): AmbientNotice? {
        if (isPcBackend) return null
        if (usagePercent <= CTX_HYGIENE_RESET_PERCENT) {
            _state = _state.copy(ctxHygieneWarnedAbove85 = false)
            return null
        }
        if (usagePercent <= CTX_HYGIENE_TRIGGER_PERCENT) return null
        if (_state.ctxHygieneWarnedAbove85) return null
        if ((nowMs - _state.lastCtxHygieneMs) < CTX_HYGIENE_COOLDOWN_MS) return null

        _state = _state.copy(
            ctxHygieneWarnedAbove85 = true,
            lastCtxHygieneMs = nowMs
        )
        return AmbientNotice(
            kind = AmbientNoticeKind.CTX_HYGIENE_85,
            title = "Контекст заполнен ($usagePercent%)",
            message = "Скоро сработает сжатие. Сохранить суть диалога в память и очистить окно?",
            isSilent = isQuiet,
            actionLabel = "Сохранить и очистить",
            actionType = AmbientActionType.SAVE_SUMMARY_AND_CLEAR,
            timestampMs = nowMs
        )
    }

    companion object {
        const val HEAVY_MODEL_BYTES_THRESHOLD = 1_200_000_000L
        const val WELCOME_BACK_MIN_PAUSE_MS = 45L * 60_000L
        const val WELCOME_BACK_COOLDOWN_MS = 60L * 60_000L
        const val THERMAL_COOLDOWN_MS = 5L * 60_000L
        const val PC_AVAILABLE_COOLDOWN_MS = 10L * 60_000L
        const val PC_LOST_COOLDOWN_MS = 60_000L
        const val CTX_HYGIENE_TRIGGER_PERCENT = 85
        const val CTX_HYGIENE_RESET_PERCENT = 75
        const val CTX_HYGIENE_COOLDOWN_MS = 3L * 60_000L

        private val HEAVY_MODEL_REGEX = Regex("(?i)(?:^|[^a-z0-9])(3b|4b|7b|8b|14b|27b)(?:[^a-z0-9]|$)")

        fun isHeavyGgufModel(fileName: String, sizeBytes: Long): Boolean {
            if (sizeBytes >= HEAVY_MODEL_BYTES_THRESHOLD) return true
            return HEAVY_MODEL_REGEX.containsMatchIn(fileName)
        }

        fun formatElapsedRu(durationMs: Long): String {
            val totalMinutes = (durationMs / 60_000L).coerceAtLeast(1L)
            val hours = totalMinutes / 60L
            val minutes = totalMinutes % 60L
            return when {
                hours > 0 && minutes > 0 -> "$hours ч $minutes мин"
                hours > 0 -> "$hours ч"
                else -> "$minutes мин"
            }
        }
    }
}
