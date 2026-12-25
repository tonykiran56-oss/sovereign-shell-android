package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.MemoryDatabaseHelper
import com.example.model.MemoryEntry
import com.example.network.LlmNetworkClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Fts5RagSearchTest {

    @Test
    fun `buildFts5MatchQuery removes stop words and applies russian prefix wildcards`() {
        val query = MemoryDatabaseHelper.buildFts5MatchQuery("как мне настроить синхронизация памяти для ПК")
        assertFalse(query.contains("как"))
        assertFalse(query.contains("мне"))
        assertFalse(query.contains("для"))
        assertTrue("Expected prefix wildcard for Russian wordform", query.contains("*"))
        assertTrue(query.contains(" OR "))
    }

    @Test
    fun `searchRagContext finds russian wordforms and preserves user facts on v1 to v2 migration`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath(MemoryDatabaseHelper.DB_NAME)
        if (dbFile.exists()) dbFile.delete()
        dbFile.parentFile?.mkdirs()

        // Seed a legacy v1 database with note, todo_json, and sms_json entries
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { v1 ->
            v1.execSQL(
                """
                CREATE TABLE facts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    remote_id TEXT UNIQUE,
                    title TEXT NOT NULL,
                    fact TEXT NOT NULL,
                    source TEXT NOT NULL,
                    created_at TEXT NOT NULL,
                    timestamp INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL
                )
                """.trimIndent()
            )
            val now = System.currentTimeMillis()
            v1.execSQL(
                "INSERT INTO facts (remote_id, title, fact, source, created_at, timestamp, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any>("n1", "Моя заметка", "Купить кабель USB-C", "note", "2026-01-01T00:00:00Z", now, now)
            )
            v1.execSQL(
                "INSERT INTO facts (remote_id, title, fact, source, created_at, timestamp, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any>("t1", "TODO", "{\"items\":[{\"task\":\"Обновить агент\"}]}", "todo_json", "2026-01-01T00:00:00Z", now, now)
            )
            v1.execSQL(
                "INSERT INTO facts (remote_id, title, fact, source, created_at, timestamp, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any>("s1", "Доставка", "{\"track\":\"RU123456\"}", "sms_json", "2026-01-01T00:00:00Z", now, now)
            )
            v1.version = 1
        }

        val helper = MemoryDatabaseHelper(context)
        try {
            val migratedUsers = helper.getUserEntries()
            val ids = migratedUsers.map { it.id }.toSet()
            assertTrue("note must survive v1->v2 upgrade", "n1" in ids)
            assertTrue("todo_json must survive v1->v2 upgrade", "t1" in ids)
            assertTrue("sms_json must survive v1->v2 upgrade", "s1" in ids)

            // Add RAG chunks and search using Russian wordform ("настройка" vs "настроить")
            helper.upsertEntry(
                MemoryEntry(
                    id = "r1",
                    title = "Настройка синхронизации",
                    content = "Для настройки синхронизации укажите IP и Bearer Token на порту 8765.",
                    source = "readme"
                )
            )
            helper.upsertEntry(
                MemoryEntry(
                    id = "r2",
                    title = "Фонарик",
                    content = "Фонарик включается через CameraManager.setTorchMode.",
                    source = "readme"
                )
            )

            val hits = helper.searchRagContext("как настроить синхронизацию", maxUserFacts = 5, maxReadmeChunks = 3)
            assertTrue("Expected RAG match for Russian wordform", hits.any { it.id == "r1" })
            assertEquals("r1", hits.first { it.source == "readme" }.id)
        } finally {
            helper.close()
        }
    }

    @Test
    fun `pc health handshake and structured response parsing handle version and badges`() {
        val oldHealth = LlmNetworkClient.parsePcHealthInfo(200, """{"status":"ok","agent_version":"1.0.6","protocol_version":"1"}""")
        assertTrue(oldHealth.reachable)
        assertFalse("1.0.6 must fail whitelist handshake", oldHealth.supportsWhitelist)

        val newHealth = LlmNetworkClient.parsePcHealthInfo(200, """{"status":"ok","agent_version":"1.0.8","protocol_version":"2"}""")
        assertTrue(newHealth.supportsWhitelist)
        assertEquals("2", newHealth.protocolVersion)

        assertTrue(LlmNetworkClient.compareSemVer("1.0.8", "1.0.7") > 0)
        assertTrue(LlmNetworkClient.compareSemVer("1.0.8", "1.0.8") == 0)
        assertTrue(LlmNetworkClient.compareSemVer("1.0.7", "1.0.8") < 0)

        val stdoutResp = LlmNetworkClient.parsePcAgentStructured("""{"stdout":"ok\nfiles: 4","stderr":"warn"}""")
        assertEquals("PC STDOUT", stdoutResp.badge)
        assertTrue(stdoutResp.isStdout)
        assertTrue(stdoutResp.text.contains("files: 4"))

        val offloadResp = LlmNetworkClient.parsePcAgentStructured("""{"reply_text":"Анализ архитектуры завершён","model":"qwen-27b"}""")
        assertEquals("PC AGENT • 27B", offloadResp.badge)
        assertFalse(offloadResp.isStdout)
        assertEquals("Анализ архитектуры завершён", offloadResp.text)
    }

    @Test
    fun `quarantine supports rollback gc and confidence weighted ranking`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath(MemoryDatabaseHelper.DB_NAME)
        if (dbFile.exists()) dbFile.delete()
        val helper = MemoryDatabaseHelper(context)
        try {
            val now = System.currentTimeMillis()
            helper.upsertEntry(
                MemoryEntry(
                    id = "verified_1",
                    title = "Протокол связи",
                    content = "Локальный протокол связи работает через Tailscale без облака.",
                    source = MemoryEntry.SOURCE_DIALOG,
                    timestamp = now - 5_000,
                    updatedAt = now - 5_000,
                    status = MemoryEntry.STATUS_VERIFIED,
                    confidence = MemoryEntry.DEFAULT_VERIFIED_CONFIDENCE,
                    expiresAt = 0L
                )
            )
            helper.upsertEntry(
                MemoryEntry(
                    id = "staging_1",
                    title = "Протокол связи",
                    content = "Локальный протокол связи работает через Tailscale без облака.",
                    source = MemoryEntry.SOURCE_DIALOG,
                    timestamp = now,
                    updatedAt = now,
                    status = MemoryEntry.STATUS_STAGING,
                    confidence = MemoryEntry.DEFAULT_STAGING_CONFIDENCE,
                    expiresAt = now + 3_600_000L,
                    generationId = "gen-abc"
                )
            )
            helper.upsertEntry(
                MemoryEntry(
                    id = "expired_1",
                    title = "Устаревший факт",
                    content = "Временная заметка уже истекла.",
                    source = MemoryEntry.SOURCE_DIALOG,
                    timestamp = now - 10_000,
                    updatedAt = now - 10_000,
                    status = MemoryEntry.STATUS_STAGING,
                    confidence = MemoryEntry.DEFAULT_STAGING_CONFIDENCE,
                    expiresAt = now - 1_000L,
                    generationId = "gen-old"
                )
            )

            // Verified (0.9) must outrank identical staging (0.4) entry even though staging is newer
            val ranked = helper.searchRagContext("протокол связи Tailscale", maxUserFacts = 2, maxReadmeChunks = 0)
            assertEquals("verified_1", ranked.first().id)

            // GC removes expired entry only
            val removedExpired = helper.runGarbageCollection(now)
            assertEquals(1, removedExpired)
            assertTrue(helper.getUserEntries().none { it.id == "expired_1" })

            // Rollback removes staging entry for gen-abc while preserving verified_1
            val rolledBack = helper.rollbackByGenerationId("gen-abc")
            assertEquals(1, rolledBack)
            val remainingIds = helper.getUserEntries().map { it.id }.toSet()
            assertTrue("verified_1" in remainingIds)
            assertFalse("staging_1" in remainingIds)
        } finally {
            helper.close()
        }
    }
}
