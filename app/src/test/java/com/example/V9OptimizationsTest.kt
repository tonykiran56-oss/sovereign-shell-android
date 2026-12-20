package com.example

import com.example.data.MemoryDatabaseHelper
import com.example.model.AppSettingsState
import com.example.model.defaultJniThreads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V9OptimizationsTest {

    @Test
    fun sqliteCacheSizeAdaptsToDeviceRam() {
        assertEquals(-2000, MemoryDatabaseHelper.sqliteCacheSizeKbForRamGb(2))
        assertEquals(-2000, MemoryDatabaseHelper.sqliteCacheSizeKbForRamGb(3))
        assertEquals(-2000, MemoryDatabaseHelper.sqliteCacheSizeKbForRamGb(4))
        assertEquals(-8000, MemoryDatabaseHelper.sqliteCacheSizeKbForRamGb(6))
        assertEquals(-8000, MemoryDatabaseHelper.sqliteCacheSizeKbForRamGb(8))
        assertEquals(-8000, MemoryDatabaseHelper.sqliteCacheSizeKbForRamGb(12))
    }

    @Test
    fun appSettingsDefaultsEnableKvCacheQ8AndMmap() {
        val defaults = AppSettingsState()
        assertTrue(defaults.jniKvCacheQ8)
        assertTrue(defaults.jniEnableMmap)
    }

    @Test
    fun defaultJniThreadsPrefersFourPerformanceCores() {
        assertEquals(1, defaultJniThreads(1))
        assertEquals(2, defaultJniThreads(2))
        assertEquals(3, defaultJniThreads(3))
        assertEquals(4, defaultJniThreads(4))
        assertEquals(4, defaultJniThreads(6))
        assertEquals(4, defaultJniThreads(8))
    }
}
