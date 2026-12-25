package com.example

import com.example.data.AppSettingsRepository
import com.example.model.DeviceRamHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogAndRamTest {

    @Test
    fun catalogHasEightModelsWithValidSha256AndSizeBytes() {
        val models = AppSettingsRepository.DEFAULT_MODELS
        assertEquals(8, models.size)
        val hex64 = Regex("^[0-9a-f]{64}$")
        models.forEach { model ->
            assertTrue("Invalid SHA256 for ${model.id}: ${model.expectedSha256}", hex64.matches(model.expectedSha256))
            assertTrue("Expected positive sizeBytes for ${model.id}", model.sizeBytes > 0L)
            assertTrue("Expected positive minRamGb for ${model.id}", model.minRamGb > 0)
            assertTrue("Expected license for ${model.id}", model.license.isNotBlank())
        }
    }

    @Test
    fun defaultContextSizeFollowsRamTiers() {
        assertEquals(2048, DeviceRamHelper.defaultContextSizeForRam(3))
        assertEquals(2048, DeviceRamHelper.defaultContextSizeForRam(4))
        assertEquals(3072, DeviceRamHelper.defaultContextSizeForRam(6))
        assertEquals(4096, DeviceRamHelper.defaultContextSizeForRam(8))
        assertEquals(4096, DeviceRamHelper.defaultContextSizeForRam(12))
    }

    @Test
    fun recommendedModelFollowsRamTiers() {
        assertEquals("qwen2.5-1.5b-instruct-q4_k_m.gguf", DeviceRamHelper.recommendedModelFileForRam(3))
        assertEquals("qwen2.5-3b-instruct-q4_k_m.gguf", DeviceRamHelper.recommendedModelFileForRam(4))
        assertEquals("Qwen3-4B-Q4_K_M.gguf", DeviceRamHelper.recommendedModelFileForRam(6))
        assertEquals("gemma-3-4b-it-Q4_K_M.gguf", DeviceRamHelper.recommendedModelFileForRam(8))
    }

    @Test
    fun ramWarningsDetectOversizedModels() {
        assertTrue(DeviceRamHelper.exceedsDeviceRam(minRamGb = 6, totalRamGb = 4))
        assertFalse(DeviceRamHelper.exceedsDeviceRam(minRamGb = 4, totalRamGb = 4))

        val threeGbBytes = 3L * 1024L * 1024L * 1024L
        assertTrue(DeviceRamHelper.exceedsAvailableRam(threeGbBytes, availableRamGb = 3.5))
        assertFalse(DeviceRamHelper.exceedsAvailableRam(threeGbBytes, availableRamGb = 5.0))
    }
}
