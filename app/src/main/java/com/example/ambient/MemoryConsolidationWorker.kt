package com.example.ambient

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.AmbientCorePreferences
import com.example.data.MemoryDatabaseHelper
import com.example.model.MemoryEntry
import com.example.nativebridge.NativeLlamaBridge
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Phase 2 ("Глубокий сон") background consolidation worker scheduled via WorkManager
 * every 6 hours while charging with battery not low and battery temp < 38.0°C.
 */
class MemoryConsolidationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val forceManual = inputData.getBoolean(KEY_FORCE_MANUAL, false)
        return runConsolidationPass(applicationContext, forceManual)
    }

    companion object {
        internal suspend fun runConsolidationPass(
            appContext: Context,
            forceManual: Boolean
        ): Result {
            val ambientPrefs = AmbientCorePreferences(appContext)
            val prefs = ambientPrefs.getSnapshot()

            if (!forceManual && (!prefs.ambientCoreEnabled || !prefs.deepSleepEnabled)) {
                return Result.success()
            }

            // Thermal Gate for Deep Sleep: always defer if battery temperature >= 38.0°C
            val batteryTempC = readBatteryTemperatureC(appContext)
            if (!AmbientCoreLogic.isBatteryCoolEnoughForSleep(batteryTempC)) {
                return if (forceManual) {
                    Result.failure(workDataOf(KEY_RESULT_REASON to "АКБ ${String.format("%.1f", batteryTempC)}°C ≥ 38.0°C"))
                } else {
                    Result.retry()
                }
            }

            val memoryDb = MemoryDatabaseHelper(appContext)
            val nowMs = System.currentTimeMillis()
            val dirty = memoryDb.isMemoryDirty()
            val since24h = nowMs - DAY_MS
            val stagingEntries = memoryDb.getStagingEntriesSince(since24h, nowMs)

            if (!forceManual && !dirty && stagingEntries.isEmpty()) {
                memoryDb.runGarbageCollection(nowMs)
                return Result.success()
            }

            val tempRecorded = batteryTempC ?: 0f
            var consolidatedCount = 0

            if (stagingEntries.isNotEmpty()) {
                val bulletList = stagingEntries.joinToString("\n") { e ->
                    "- ${e.content.replace('\n', ' ').take(160)}"
                }.take(2400)

                val consolidationPrompt = buildString {
                    append("Объедини заметки за сутки в единую краткую сводку (до 150 слов). ")
                    append("Укажи, если есть противоречия между тезисами.\n\n")
                    append(bulletList)
                }

                // 1 background LLM consolidation pass (max_tokens = 180) if JNI model is loaded
                val caps = NativeLlamaBridge.getCapabilities()
                val llmSummary = if (caps.modelLoaded) {
                    NativeLlamaBridge.runReflection(
                        prompt = consolidationPrompt,
                        maxTokens = AmbientCoreLogic.CONSOLIDATION_MAX_TOKENS,
                        temperature = 0.2f,
                        configuredThreads = caps.nThreads,
                        keepWarmKv = false
                    ).trim()
                } else {
                    ""
                }

                val finalSummary = llmSummary.ifBlank {
                    stagingEntries
                        .map { it.content.replace('\n', ' ').trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .joinToString(" • ")
                        .take(800)
                }

                if (finalSummary.isNotBlank()) {
                    val reflectionEntry = MemoryEntry(
                        id = "reflection_${UUID.randomUUID()}",
                        title = "Сводка сна (${stagingEntries.size} фактов)",
                        content = finalSummary,
                        source = MemoryEntry.SOURCE_REFLECTION,
                        timestamp = nowMs,
                        updatedAt = nowMs,
                        status = MemoryEntry.STATUS_STAGING,
                        confidence = MemoryEntry.DEFAULT_STAGING_CONFIDENCE,
                        expiresAt = nowMs + MemoryEntry.STAGING_SLEEP_TTL_MS,
                        generationId = null
                    )
                    memoryDb.upsertEntry(reflectionEntry)
                }

                consolidatedCount = memoryDb.extendStagingExpiry(
                    ids = stagingEntries.map { it.id },
                    newExpiresAt = nowMs + MemoryEntry.STAGING_SLEEP_TTL_MS
                )
            }

            val removedExpired = memoryDb.runGarbageCollection(nowMs)
            memoryDb.setMemoryDirty(false)

            ambientPrefs.recordSleepTelemetry(
                sleepTs = nowMs,
                factCount = consolidatedCount,
                tempC = tempRecorded
            )

            // Reset KV-cache after overnight consolidation so the next morning starts clean
            NativeLlamaBridge.clearKvCacheAsync()

            return Result.success(
                workDataOf(
                    KEY_PROMOTED_COUNT to consolidatedCount,
                    KEY_REMOVED_EXPIRED to removedExpired,
                    KEY_TEMP_C to tempRecorded
                )
            )
        }
        const val UNIQUE_PERIODIC_NAME = "sovereign_memory_consolidation_periodic"
        const val UNIQUE_MANUAL_NAME = "sovereign_memory_consolidation_manual"
        const val KEY_FORCE_MANUAL = "force_manual"
        const val KEY_PROMOTED_COUNT = "promoted_count"
        const val KEY_REMOVED_EXPIRED = "removed_expired"
        const val KEY_TEMP_C = "battery_temp_c"
        const val KEY_RESULT_REASON = "result_reason"
        private const val DAY_MS = 24L * 60L * 60L * 1000L

        fun schedulePeriodic(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiresCharging(true)
                    .setRequiresBatteryNotLow(true)
                    .build()
                val request = PeriodicWorkRequestBuilder<MemoryConsolidationWorker>(6, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }

        fun cancelPeriodic(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_PERIODIC_NAME)
            }
        }

        /**
         * Triggers consolidation immediately via [ СЖАТЬ СЕЙЧАС ] button while keeping the
         * strict battery < 38.0°C safety check inside doWork().
         */
        fun enqueueManualNow(context: Context) {
            runCatching {
                val req = OneTimeWorkRequestBuilder<MemoryConsolidationWorker>()
                    .setInputData(workDataOf(KEY_FORCE_MANUAL to true))
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    UNIQUE_MANUAL_NAME,
                    ExistingWorkPolicy.REPLACE,
                    req
                )
            }
        }

        fun readBatteryTemperatureC(context: Context): Float? {
            return runCatching {
                val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val rawTemp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                    ?: Int.MIN_VALUE
                if (rawTemp != Int.MIN_VALUE && rawTemp > -200 && rawTemp < 1200) rawTemp / 10f else null
            }.getOrNull()
        }
    }
}
