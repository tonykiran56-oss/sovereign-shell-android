package com.example.diagnostics

import android.content.Context
import com.example.data.MemoryDatabaseHelper
import com.example.model.AppSettingsState
import com.example.model.DeviceRamHelper
import com.example.model.LocalModelFile
import com.example.nativebridge.JniCapabilities
import com.example.nativebridge.VoskCapabilities
import com.example.storage.VoskModelManager
import com.example.telemetry.DeviceTelemetryReader
import com.example.telemetry.ThermalLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

enum class CheckStatus(val label: String) {
    OK("OK"),
    WARN("WARN"),
    FAIL("FAIL")
}

data class SelfTestItem(
    val id: String,
    val title: String,
    val status: CheckStatus,
    val detail: String
)

data class SelfTestReport(
    val items: List<SelfTestItem> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
) {
    val okCount: Int get() = items.count { it.status == CheckStatus.OK }
    val warnCount: Int get() = items.count { it.status == CheckStatus.WARN }
    val failCount: Int get() = items.count { it.status == CheckStatus.FAIL }
}

/**
 * Runs a comprehensive offline + LAN self-test covering JNI, GGUF, memory.db, RAG,
 * AGENTS.md, bundled SFX WAVs, Vosk native link, PC Agent /health, Termux :8080, RAM, and battery.
 */
object SelfTestRunner {

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build()

    suspend fun run(
        context: Context,
        settings: AppSettingsState,
        jniCaps: JniCapabilities,
        voskCaps: VoskCapabilities,
        localModels: List<LocalModelFile>,
        readmeIndexedOnce: Boolean,
        memoryDb: MemoryDatabaseHelper
    ): SelfTestReport = withContext(Dispatchers.IO) {
        val items = mutableListOf<SelfTestItem>()

        // 1. JNI (llama.cpp)
        val jniStatus = when {
            !jniCaps.jniLoaded -> CheckStatus.FAIL
            !jniCaps.llamaCppLinked -> CheckStatus.WARN
            else -> CheckStatus.OK
        }
        val jniDetail = buildString {
            append(if (jniCaps.jniLoaded) "libsovereign_llama загружен" else "JNI не загружен")
            append(if (jniCaps.llamaCppLinked) " • llama.cpp OK" else " • без llama.cpp (stub)")
            if (jniCaps.modelLoaded) append(" • в RAM (${jniCaps.nCtx} ctx)")
        }
        items.add(SelfTestItem("jni", "JNI (llama.cpp)", jniStatus, jniDetail))

        // 2. Model (.gguf)
        val ggufCount = localModels.count { !it.name.contains("mmproj", ignoreCase = true) }
        val modelStatus = when {
            jniCaps.modelLoaded || ggufCount > 0 -> CheckStatus.OK
            !settings.modelsFolderUri.isNullOrBlank() -> CheckStatus.WARN
            else -> CheckStatus.WARN
        }
        val modelDetail = when {
            jniCaps.modelLoaded -> "Загружена: ${settings.activeModelName} (${ggufCount} локальных .gguf)"
            ggufCount > 0 -> "Найдено .gguf: $ggufCount • активна: ${settings.activeModelName} (не в RAM)"
            else -> "Локальные .gguf не найдены — выберите SAF-папку на вкладке Models"
        }
        items.add(SelfTestItem("model", "Модель (.gguf)", modelStatus, modelDetail))

        // 3. memory.db (facts)
        val dbResult = runCatching {
            val totalFacts = memoryDb.countFacts()
            val readmeChunks = memoryDb.countReadmeChunks()
            (totalFacts - readmeChunks).coerceAtLeast(0) to readmeChunks
        }
        dbResult.fold(
            onSuccess = { (userFacts, readmeChunks) ->
                val ftsLabel = if (memoryDb.isFts5Ready()) "FTS5+BM25" else "fallback"
                items.add(
                    SelfTestItem(
                        id = "memory_db",
                        title = "memory.db (факты)",
                        status = CheckStatus.OK,
                        detail = "SQLite WAL • $ftsLabel • пользовательских фактов: $userFacts"
                    )
                )
                // 4. RAG (blocks)
                val ragStatus = if (readmeChunks > 0) CheckStatus.OK else CheckStatus.WARN
                val lazyFlag = if (readmeIndexedOnce) "индекс сохранён" else "не помечен"
                items.add(
                    SelfTestItem(
                        id = "rag",
                        title = "RAG (блоки README)",
                        status = ragStatus,
                        detail = "Блоков: $readmeChunks • $ftsLabel • $lazyFlag"
                    )
                )
            },
            onFailure = { err ->
                items.add(
                    SelfTestItem("memory_db", "memory.db (факты)", CheckStatus.FAIL, "Ошибка БД: ${err.message}")
                )
                items.add(
                    SelfTestItem("rag", "RAG (блоки README)", CheckStatus.FAIL, "Недоступно из-за ошибки memory.db")
                )
            }
        )

        // 5. AGENTS.md
        val agentsLines = settings.agentsMdContent.lines().count { it.isNotBlank() }
        val agentsStatus = if (settings.agentsMdEnabled && agentsLines > 0) CheckStatus.OK else CheckStatus.WARN
        val agentsDetail = when {
            !settings.agentsMdEnabled -> "Отключён в настройках ($agentsLines строк)"
            agentsLines == 0 -> "Не загружен (необязательно)"
            else -> "${settings.agentsMdFileName.ifBlank { "AGENTS.md" }} • $agentsLines строк"
        }
        items.add(SelfTestItem("agents", "AGENTS.md (правила)", agentsStatus, agentsDetail))

        // 6. SFX (17 WAV)
        val wavCount = runCatching {
            context.assets.list("sfx").orEmpty().count { it.endsWith(".wav", ignoreCase = true) }
        }.getOrDefault(0)
        val sfxStatus = when {
            wavCount >= 17 -> CheckStatus.OK
            wavCount > 0 -> CheckStatus.WARN
            else -> CheckStatus.FAIL
        }
        items.add(
            SelfTestItem(
                id = "sfx",
                title = "SFX (17 WAV)",
                status = sfxStatus,
                detail = "Найдено файлов: $wavCount / 17 • звук ${if (settings.sfxEnabled) "вкл." else "выкл."}"
            )
        )

        // 7. Vosk (libvosk.so)
        val voskDir = VoskModelManager.getInstallDir(context)
        val voskModelOk = VoskModelManager.isModelInstalled(voskDir)
        val voskStatus = when {
            voskCaps.voskLinked && voskModelOk -> CheckStatus.OK
            voskCaps.jniLoaded -> CheckStatus.WARN
            else -> CheckStatus.FAIL
        }
        val voskDetail = buildString {
            append(if (voskCaps.voskLinked) "libvosk.so слинкован" else "FALLBACK (нет libvosk.so)")
            append(if (voskModelOk) " • модель RU установлена" else " • модель RU не скачана")
            append(" • по кнопке")
        }
        items.add(SelfTestItem("vosk", "Vosk (libvosk.so)", voskStatus, voskDetail))

        // 8. PC Agent (/health + Protocol Handshake v10.8)
        val pcBase = normalizeBaseUrl(settings.pcHost)
        val pcHealthUrl = "$pcBase/health"
        val pcProbe = probePcHealth(pcHealthUrl, settings.pcAuthToken)
        items.add(
            SelfTestItem(
                id = "pc_agent",
                title = "PC Agent (/health)",
                status = pcProbe.first,
                detail = pcProbe.second
            )
        )

        // 9. Termux (8080)
        val termuxBase = settings.termuxEndpoint.trim().ifBlank { "http://127.0.0.1:8080/v1/chat/completions" }
        val idx = termuxBase.indexOf("/v1/")
        val termuxProbeUrl = if (idx > 0) termuxBase.substring(0, idx) + "/v1/models" else termuxBase
        val termuxProbe = probeHttp(termuxProbeUrl, authToken = "")
        items.add(
            SelfTestItem(
                id = "termux",
                title = "Termux (:8080)",
                status = termuxProbe.first,
                detail = termuxProbe.second
            )
        )

        // 10. RAM
        val totalRam = DeviceRamHelper.getTotalRamGb(context)
        val availRam = DeviceRamHelper.getAvailableRamGb(context)
        val ramStatus = when {
            availRam < 0.5 -> CheckStatus.FAIL
            availRam < 1.2 -> CheckStatus.WARN
            else -> CheckStatus.OK
        }
        val keepHint = if (totalRam >= 6) "модель держится в RAM" else "рекомендуем Q8_0 + mmap"
        items.add(
            SelfTestItem(
                id = "ram",
                title = "ОЗУ (RAM)",
                status = ramStatus,
                detail = "Всего: $totalRam ГБ • свободно: ${String.format("%.1f", availRam)} ГБ • $keepHint"
            )
        )

        // 11. Battery & Thermal
        val telemetry = DeviceTelemetryReader(context).read()
        val battPct = telemetry.batteryPercent
        val battTemp = telemetry.batteryTempC
        val battStatus = when {
            telemetry.thermalLevel == ThermalLevel.CRITICAL || (battPct != null && battPct <= 10 && !telemetry.isCharging) ->
                CheckStatus.FAIL
            telemetry.thermalLevel == ThermalLevel.ELEVATED || (battPct != null && battPct <= 20 && !telemetry.isCharging) ->
                CheckStatus.WARN
            else -> CheckStatus.OK
        }
        val battDetail = buildString {
            append(if (battPct != null) "$battPct%" else "н/д")
            if (telemetry.isCharging) append(" (зарядка)")
            if (battTemp != null) append(" • ${String.format("%.1f", battTemp)}°C")
            if (telemetry.thermalTag.isNotBlank()) append(" • ${telemetry.thermalTag}")
        }
        items.add(SelfTestItem("battery", "Батарея и нагрев", battStatus, battDetail))

        SelfTestReport(items = items)
    }

    private fun probePcHealth(url: String, authToken: String): Pair<CheckStatus, String> {
        return runCatching {
            val req = Request.Builder().url(url).get().apply {
                if (authToken.isNotBlank()) {
                    header("Authorization", "Bearer ${authToken.trim()}")
                }
            }.build()
            probeClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@use CheckStatus.WARN to "HTTP ${resp.code} • $url"
                }
                val info = com.example.network.LlmNetworkClient.parsePcHealthInfo(resp.code, body)
                val protoPart = info.protocolVersion?.let { " • proto $it" }.orEmpty()
                if (info.supportsWhitelist) {
                    CheckStatus.OK to "HTTP ${resp.code} • v${info.agentVersion}$protoPart • whitelist OK"
                } else {
                    val verStr = info.agentVersion?.let { "v$it" } ?: "версия не указана"
                    CheckStatus.WARN to "WARN: Устаревший PC Agent ($verStr — отсутствует защита whitelist)"
                }
            }
        }.getOrElse { err ->
            CheckStatus.WARN to "Недоступен (${err.javaClass.simpleName}) • $url"
        }
    }

    private fun probeHttp(url: String, authToken: String): Pair<CheckStatus, String> {
        return runCatching {
            val req = Request.Builder().url(url).get().apply {
                if (authToken.isNotBlank()) {
                    header("Authorization", "Bearer ${authToken.trim()}")
                }
            }.build()
            probeClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    CheckStatus.OK to "HTTP ${resp.code} • $url"
                } else {
                    CheckStatus.WARN to "HTTP ${resp.code} • $url"
                }
            }
        }.getOrElse { err ->
            CheckStatus.WARN to "Недоступен (${err.javaClass.simpleName}) • $url"
        }
    }

    private fun normalizeBaseUrl(host: String): String {
        val trimmed = host.trim().ifBlank { "127.0.0.1:8765" }
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) trimmed else "http://$trimmed"
        return withScheme.trimEnd('/').removeSuffix("/api/v1/command")
    }
}
