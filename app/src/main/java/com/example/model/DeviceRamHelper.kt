package com.example.model

import android.app.ActivityManager
import android.content.Context
import kotlin.math.roundToInt

/**
 * Computes RAM-based defaults and compatibility checks for local GGUF inference.
 */
object DeviceRamHelper {

    fun getTotalRamGb(context: Context): Int {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 4
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        if (info.totalMem <= 0L) return 4
        return (info.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)).roundToInt().coerceAtLeast(1)
    }

    fun getAvailableRamGb(context: Context): Double {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 2.0
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return (info.availMem.toDouble() / (1024.0 * 1024.0 * 1024.0)).coerceAtLeast(0.1)
    }

    /**
     * Default n_ctx by total device RAM:
     *   <= 4 GB -> 2048
     *      6 GB -> 3072
     *   >= 8 GB -> 4096
     */
    fun defaultContextSizeForRam(totalRamGb: Int): Int = when {
        totalRamGb <= 4 -> 2048
        totalRamGb <= 6 -> 3072
        else -> 4096
    }

    /**
     * Automatically tunes n_ctx when switching GGUF models based on device RAM and model footprint.
     */
    fun autoContextSizeForModel(
        totalRamGb: Int,
        modelFileName: String,
        modelSizeBytes: Long = 0L
    ): Int {
        val lower = modelFileName.lowercase()
        val isLargeModel = modelSizeBytes >= 2_200_000_000L ||
            lower.contains("4b") ||
            lower.contains("7b") ||
            lower.contains("8b")
        val isMediumModel = modelSizeBytes >= 1_500_000_000L ||
            lower.contains("3b") ||
            lower.contains("2b")
        return when {
            totalRamGb <= 3 -> 1024
            totalRamGb <= 4 -> if (isLargeModel || isMediumModel) 1024 else 2048
            totalRamGb <= 6 -> if (isLargeModel) 2048 else 3072
            else -> 4096
        }
    }

    /**
     * Recommended GGUF filename from models_catalog_android.json by device RAM tier.
     */
    fun recommendedModelFileForRam(totalRamGb: Int): String = when {
        totalRamGb <= 3 -> "qwen2.5-1.5b-instruct-q4_k_m.gguf"
        totalRamGb <= 4 -> "qwen2.5-3b-instruct-q4_k_m.gguf"
        totalRamGb <= 6 -> "Qwen3-4B-Q4_K_M.gguf"
        else -> "gemma-3-4b-it-Q4_K_M.gguf"
    }

    fun exceedsDeviceRam(minRamGb: Int, totalRamGb: Int): Boolean {
        return minRamGb > 0 && minRamGb > totalRamGb
    }

    fun exceedsAvailableRam(fileSizeBytes: Long, availableRamGb: Double): Boolean {
        if (fileSizeBytes <= 0L) return false
        val modelGb = fileSizeBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        // Reserve room for KV-cache and OS overhead (warn if file alone > 75% of currently free RAM)
        return modelGb > availableRamGb * 0.75
    }
}
