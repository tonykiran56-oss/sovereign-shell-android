package com.example.telemetry

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.Immutable
import java.io.RandomAccessFile
import kotlin.math.roundToInt

enum class ThermalLevel {
    NORMAL,
    ELEVATED,
    CRITICAL
}

@Immutable
data class DeviceTelemetry(
    val batteryTempC: Float? = null,
    val batteryPercent: Int? = null,
    val isCharging: Boolean = false,
    val thermalStatusCode: Int? = null,
    val thermalTag: String = "",
    val thermalLevel: ThermalLevel = ThermalLevel.NORMAL,
    val ramUsedGb: Float = 0f,
    val ramTotalGb: Float = 0f,
    val ramFraction: Float = 0f,
    val cpuLoadPercent: Int? = null,
    val cpuCores: Int = 1,
    val jvmHeapUsedMb: Long = 0L,
    val jvmHeapMaxMb: Long = 0L
)

/**
 * Lightweight, zero-permission hardware telemetry reader using BatteryManager,
 * PowerManager.currentThermalStatus (API 29+), ActivityManager.MemoryInfo,
 * Runtime.getRuntime(), and optional /proc/stat delta for CPU load.
 */
class DeviceTelemetryReader(private val context: Context) {

    private var prevCpuTotal: Long = -1L
    private var prevCpuIdle: Long = -1L

    fun read(): DeviceTelemetry {
        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val batteryTempC = batteryIntent
            ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE && it > -200 && it < 1200 }
            ?.let { it / 10f }

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryPercent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else {
            null
        }

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val (thermalCode, thermalTag, thermalFromApi) = readThermalStatus()
        val thermalLevel = when {
            thermalFromApi == ThermalLevel.CRITICAL || (batteryTempC != null && batteryTempC >= 45f) ->
                ThermalLevel.CRITICAL
            thermalFromApi == ThermalLevel.ELEVATED || (batteryTempC != null && batteryTempC >= 39.5f) ->
                ThermalLevel.ELEVATED
            else -> ThermalLevel.NORMAL
        }

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        val totalBytes = memInfo.totalMem.coerceAtLeast(1L)
        val availBytes = memInfo.availMem.coerceIn(0L, totalBytes)
        val usedBytes = (totalBytes - availBytes).coerceAtLeast(0L)
        val bytesPerGb = 1024f * 1024f * 1024f
        val ramTotalGb = totalBytes / bytesPerGb
        val ramUsedGb = usedBytes / bytesPerGb
        val ramFraction = (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)

        val runtime = Runtime.getRuntime()
        val jvmUsedMb = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L) / (1024L * 1024L)
        val jvmMaxMb = runtime.maxMemory().coerceAtLeast(1L) / (1024L * 1024L)
        val cpuCores = runtime.availableProcessors().coerceAtLeast(1)
        val cpuLoadPercent = readCpuLoadPercent()

        return DeviceTelemetry(
            batteryTempC = batteryTempC,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            thermalStatusCode = thermalCode,
            thermalTag = thermalTag,
            thermalLevel = thermalLevel,
            ramUsedGb = ramUsedGb,
            ramTotalGb = ramTotalGb,
            ramFraction = ramFraction,
            cpuLoadPercent = cpuLoadPercent,
            cpuCores = cpuCores,
            jvmHeapUsedMb = jvmUsedMb,
            jvmHeapMaxMb = jvmMaxMb
        )
    }

    private fun readThermalStatus(): Triple<Int?, String, ThermalLevel> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return Triple(null, "", ThermalLevel.NORMAL)
        }
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            ?: return Triple(null, "", ThermalLevel.NORMAL)

        val code = runCatching { powerManager.currentThermalStatus }.getOrNull()
            ?: return Triple(null, "", ThermalLevel.NORMAL)

        return when (code) {
            PowerManager.THERMAL_STATUS_NONE -> Triple(code, "", ThermalLevel.NORMAL)
            PowerManager.THERMAL_STATUS_LIGHT -> Triple(code, "LIGHT", ThermalLevel.NORMAL)
            PowerManager.THERMAL_STATUS_MODERATE -> Triple(code, "MOD", ThermalLevel.ELEVATED)
            PowerManager.THERMAL_STATUS_SEVERE -> Triple(code, "SEV", ThermalLevel.CRITICAL)
            PowerManager.THERMAL_STATUS_CRITICAL,
            PowerManager.THERMAL_STATUS_EMERGENCY,
            PowerManager.THERMAL_STATUS_SHUTDOWN -> Triple(code, "CRIT", ThermalLevel.CRITICAL)
            else -> Triple(code, "", ThermalLevel.NORMAL)
        }
    }

    private fun readCpuLoadPercent(): Int? {
        return runCatching {
            RandomAccessFile("/proc/stat", "r").use { raf ->
                val line = raf.readLine() ?: return@use null
                if (!line.startsWith("cpu ")) return@use null
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size < 5) return@use null
                val nums = parts.drop(1).mapNotNull { it.toLongOrNull() }
                if (nums.size < 4) return@use null
                val idle = nums[3] + (nums.getOrNull(4) ?: 0L)
                val total = nums.sum()
                if (prevCpuTotal >= 0L && total > prevCpuTotal) {
                    val diffTotal = (total - prevCpuTotal).toFloat()
                    val diffIdle = (idle - prevCpuIdle).coerceAtLeast(0L).toFloat()
                    prevCpuTotal = total
                    prevCpuIdle = idle
                    (((diffTotal - diffIdle) / diffTotal) * 100f).roundToInt().coerceIn(0, 100)
                } else {
                    prevCpuTotal = total
                    prevCpuIdle = idle
                    null
                }
            }
        }.getOrNull()
    }
}
