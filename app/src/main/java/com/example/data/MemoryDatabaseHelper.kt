package com.example.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.model.MemoryEntry
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Local SQLite database ("memory.db") with the same `facts` schema as PC `sync_to_phone.py`
 * plus lightweight keyword RAG retrieval.
 */
class MemoryDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_FACTS (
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
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_facts_updated_at ON $TABLE_FACTS(updated_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    fun getAllEntries(): List<MemoryEntry> {
        val db = readableDatabase
        val result = mutableListOf<MemoryEntry>()
        db.rawQuery(
            "SELECT remote_id, title, fact, source, timestamp, updated_at, id FROM $TABLE_FACTS ORDER BY updated_at DESC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val rowId = cursor.getLong(6)
                val remoteId = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: "local_$rowId"
                val title = cursor.getString(1).orEmpty().ifBlank { "Факт" }
                val content = cursor.getString(2).orEmpty()
                val source = cursor.getString(3).orEmpty().ifBlank { "SQLite" }
                val ts = cursor.getLong(4)
                val updated = cursor.getLong(5)
                if (content.isNotBlank()) {
                    result.add(
                        MemoryEntry(
                            id = remoteId,
                            title = title,
                            content = content,
                            source = source,
                            timestamp = ts,
                            updatedAt = updated
                        )
                    )
                }
            }
        }
        return result
    }

    fun countFacts(): Int {
        val db = readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_FACTS", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun upsertEntry(entry: MemoryEntry) {
        val db = writableDatabase
        val values = entryToContentValues(entry)
        db.insertWithOnConflict(TABLE_FACTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun replaceAllEntries(entries: List<MemoryEntry>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_FACTS, null, null)
            entries.forEach { entry ->
                db.insertWithOnConflict(
                    TABLE_FACTS,
                    null,
                    entryToContentValues(entry),
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun deleteByRemoteId(id: String) {
        writableDatabase.delete(TABLE_FACTS, "remote_id = ?", arrayOf(id))
    }

    /**
     * Migrates legacy SharedPreferences entries into SQLite `memory.db` once if DB is empty.
     */
    fun migrateIfEmpty(legacyEntries: List<MemoryEntry>) {
        if (legacyEntries.isNotEmpty() && countFacts() == 0) {
            replaceAllEntries(legacyEntries)
        }
    }

    /**
     * Lightweight offline RAG retrieval over `facts`:
     * ranks entries by normalized token overlap with [query] (Cyrillic + Latin),
     * falling back to most recent facts for broad recall prompts.
     */
    fun searchRelevantFacts(query: String, limit: Int = 8): List<MemoryEntry> {
        val all = getAllEntries()
        if (all.isEmpty()) return emptyList()

        val lowerQuery = query.lowercase(Locale.ROOT)
        val broadRecall = BROAD_RECALL_HINTS.any { lowerQuery.contains(it) }
        val queryTokens = tokenize(lowerQuery)
        if (queryTokens.isEmpty() || broadRecall) {
            return all.take(limit)
        }

        val scored = all.map { entry ->
            val haystack = "${entry.title} ${entry.content}".lowercase(Locale.ROOT)
            val entryTokens = tokenize(haystack)
            var score = 0.0
            for (qt in queryTokens) {
                if (qt in entryTokens) {
                    score += 3.0
                } else if (qt.length >= 4 && haystack.contains(qt.take(qt.length - 1))) {
                    score += 1.5
                }
            }
            // Slight recency boost so newer facts break ties
            val recencyBoost = (entry.updatedAt / 1_000_000_000_000.0).coerceAtMost(0.5)
            entry to (score + if (score > 0.0) recencyBoost else 0.0)
        }

        val matched = scored
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)

        // Always keep up to 4 most recent facts so identity/project context isn't lost
        return if (matched.size >= limit) {
            matched
        } else {
            val combined = (matched + all.take(4)).distinctBy { it.id }
            combined.take(limit)
        }
    }

    private fun entryToContentValues(entry: MemoryEntry): ContentValues = ContentValues().apply {
        put("remote_id", entry.id.ifBlank { UUID.randomUUID().toString() })
        put("title", entry.title.trim().ifBlank { entry.content.trim().take(48) })
        put("fact", entry.content.trim())
        put("source", entry.source.trim().ifBlank { "Shell" })
        put("created_at", formatIso(entry.timestamp))
        put("timestamp", entry.timestamp)
        put("updated_at", entry.updatedAt)
    }

    private fun formatIso(timeMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(timeMs))
    }

    private fun tokenize(text: String): Set<String> {
        return text
            .split(Regex("[^\\p{L}\\p{Nd}_]+"))
            .map { it.trim() }
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()
    }

    companion object {
        const val DB_NAME = "memory.db"
        private const val DB_VERSION = 1
        private const val TABLE_FACTS = "facts"

        private val BROAD_RECALL_HINTS = listOf(
            "помнишь", "память", "кто я", "над чем", "что знаешь", "мои проекты", "о себе",
            "remember", "memory", "who am i", "what do you know"
        )

        private val STOP_WORDS = setOf(
            "что", "как", "где", "когда", "это", "или", "для", "при", "про", "без", "над", "под",
            "мне", "меня", "мой", "моя", "мои", "ты", "вы", "они", "она", "оно", "the", "and",
            "for", "with", "that", "this", "from", "are", "was", "have"
        )
    }
}
