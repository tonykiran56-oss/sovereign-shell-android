package com.example.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.model.DeviceRamHelper
import com.example.model.MemoryEntry
import com.example.model.RagDocumentSummary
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

    private val appContext = context.applicationContext

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        // WAL mode safely via Android SQLite API (avoids execSQL error on PRAGMAs that return rows)
        if (!db.isReadOnly) {
            runCatching { db.enableWriteAheadLogging() }
            runCatching {
                db.rawQuery("PRAGMA synchronous = NORMAL;", null).use { it.moveToFirst() }
            }
            val totalRamGb = DeviceRamHelper.getTotalRamGb(appContext)
            val cacheSizeKb = sqliteCacheSizeKbForRamGb(totalRamGb)
            runCatching {
                db.rawQuery("PRAGMA cache_size = $cacheSizeKb;", null).use { it.moveToFirst() }
            }
        }
    }

    @Volatile
    private var fts5Available: Boolean = true

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_FACTS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                remote_id TEXT UNIQUE,
                title TEXT NOT NULL,
                fact TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT 'dialog',
                created_at TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                updated_at INTEGER NOT NULL,
                status TEXT DEFAULT 'staging',
                confidence REAL DEFAULT 0.4,
                expires_at INTEGER DEFAULT 0,
                generation_id TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_META (
                key TEXT PRIMARY KEY,
                value TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_facts_updated_at ON $TABLE_FACTS(updated_at DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_facts_status_exp ON $TABLE_FACTS(status, expires_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_facts_gen_id ON $TABLE_FACTS(generation_id)")
        ensureFts5Index(db, rebuild = false)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Non-destructive upgrade: keep all existing facts (note, todo_json, sms_json, etc.) intact
        if (oldVersion < 2) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_FACTS (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    remote_id TEXT UNIQUE,
                    title TEXT NOT NULL,
                    fact TEXT NOT NULL,
                    source TEXT NOT NULL DEFAULT 'dialog',
                    created_at TEXT NOT NULL,
                    timestamp INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    status TEXT DEFAULT 'staging',
                    confidence REAL DEFAULT 0.4,
                    expires_at INTEGER DEFAULT 0,
                    generation_id TEXT
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_facts_updated_at ON $TABLE_FACTS(updated_at DESC)")
        }
        if (oldVersion < 3) {
            val cols = existingColumns(db, TABLE_FACTS)
            if ("status" !in cols) {
                db.execSQL("ALTER TABLE $TABLE_FACTS ADD COLUMN status TEXT DEFAULT 'staging'")
                // Promote pre-existing user facts & RAG chunks to verified
                db.execSQL("UPDATE $TABLE_FACTS SET status = 'verified' WHERE status IS NULL OR status = 'staging'")
            }
            if ("confidence" !in cols) {
                db.execSQL("ALTER TABLE $TABLE_FACTS ADD COLUMN confidence REAL DEFAULT 0.4")
                db.execSQL("UPDATE $TABLE_FACTS SET confidence = 0.9 WHERE status = 'verified'")
            }
            if ("expires_at" !in cols) {
                db.execSQL("ALTER TABLE $TABLE_FACTS ADD COLUMN expires_at INTEGER DEFAULT 0")
            }
            if ("generation_id" !in cols) {
                db.execSQL("ALTER TABLE $TABLE_FACTS ADD COLUMN generation_id TEXT")
            }
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS $TABLE_META (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                )
                """.trimIndent()
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_facts_status_exp ON $TABLE_FACTS(status, expires_at)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_facts_gen_id ON $TABLE_FACTS(generation_id)")
        }
        ensureFts5Index(db, rebuild = true)
    }

    private fun existingColumns(db: SQLiteDatabase, table: String): Set<String> {
        val names = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) names.add(cursor.getString(nameIdx))
            }
        }
        return names
    }

    private fun ensureFts5Index(db: SQLiteDatabase, rebuild: Boolean) {
        val ok = runCatching {
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS $TABLE_FACTS_FTS USING fts5(
                    title,
                    fact,
                    source,
                    content='$TABLE_FACTS',
                    content_rowid='id',
                    tokenize='unicode61'
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS facts_ai AFTER INSERT ON $TABLE_FACTS BEGIN
                    INSERT INTO $TABLE_FACTS_FTS(rowid, title, fact, source)
                    VALUES (new.id, new.title, new.fact, new.source);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS facts_ad AFTER DELETE ON $TABLE_FACTS BEGIN
                    INSERT INTO $TABLE_FACTS_FTS($TABLE_FACTS_FTS, rowid, title, fact, source)
                    VALUES ('delete', old.id, old.title, old.fact, old.source);
                END
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TRIGGER IF NOT EXISTS facts_au AFTER UPDATE ON $TABLE_FACTS BEGIN
                    INSERT INTO $TABLE_FACTS_FTS($TABLE_FACTS_FTS, rowid, title, fact, source)
                    VALUES ('delete', old.id, old.title, old.fact, old.source);
                    INSERT INTO $TABLE_FACTS_FTS(rowid, title, fact, source)
                    VALUES (new.id, new.title, new.fact, new.source);
                END
                """.trimIndent()
            )
            if (rebuild) {
                db.execSQL("INSERT INTO $TABLE_FACTS_FTS($TABLE_FACTS_FTS) VALUES('rebuild')")
            }
        }.isSuccess
        fts5Available = ok
    }

    fun isFts5Ready(): Boolean {
        if (!fts5Available) return false
        return runCatching {
            readableDatabase.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",
                arrayOf(TABLE_FACTS_FTS)
            ).use { it.moveToFirst() }
        }.getOrDefault(false)
    }

    fun getAllEntries(): List<MemoryEntry> {
        val db = readableDatabase
        val now = System.currentTimeMillis()
        val result = mutableListOf<MemoryEntry>()
        db.rawQuery(
            """
            SELECT remote_id, title, fact, source, timestamp, updated_at, id,
                   COALESCE(status, 'verified'), COALESCE(confidence, 0.9),
                   COALESCE(expires_at, 0), generation_id
            FROM $TABLE_FACTS
            WHERE expires_at = 0 OR expires_at IS NULL OR expires_at >= ?
            ORDER BY updated_at DESC
            """.trimIndent(),
            arrayOf(now.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val entry = readEntryFromCursor(cursor)
                if (entry != null) result.add(entry)
            }
        }
        return result
    }

    private fun readEntryFromCursor(cursor: android.database.Cursor): MemoryEntry? {
        val rowId = cursor.getLong(6)
        val remoteId = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: "local_$rowId"
        val title = cursor.getString(1).orEmpty().ifBlank { "Факт" }
        val content = cursor.getString(2).orEmpty()
        if (content.isBlank()) return null
        val source = cursor.getString(3).orEmpty().ifBlank { MemoryEntry.SOURCE_DIALOG }
        val ts = cursor.getLong(4)
        val updated = cursor.getLong(5)
        val status = cursor.getString(7)?.takeIf { it.isNotBlank() } ?: MemoryEntry.STATUS_VERIFIED
        val confidence = cursor.getDouble(8)
        val expiresAt = cursor.getLong(9)
        val generationId = if (cursor.isNull(10)) null else cursor.getString(10)?.takeIf { it.isNotBlank() }
        return MemoryEntry(
            id = remoteId,
            title = title,
            content = content,
            source = source,
            timestamp = ts,
            updatedAt = updated,
            status = status,
            confidence = confidence,
            expiresAt = expiresAt,
            generationId = generationId
        )
    }

    fun getUserEntries(includeStaging: Boolean = false): List<MemoryEntry> {
        return getAllEntries().filter { entry ->
            !ReadmeRagIndexer.isRagSource(entry.source) &&
                (includeStaging || entry.status.equals(MemoryEntry.STATUS_VERIFIED, ignoreCase = true))
        }
    }

    /**
     * Strict export subset for PC sync (`/api/v1/memory/sync`):
     * excludes all RAG document sources AND all quarantine (`staging`) / non-verified entries.
     */
    fun getEntriesForPcSync(): List<MemoryEntry> {
        return getAllEntries().filter { entry ->
            !ReadmeRagIndexer.isRagSource(entry.source) &&
                entry.status.equals(MemoryEntry.STATUS_VERIFIED, ignoreCase = true)
        }
    }

    fun countFacts(): Int {
        val db = readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_FACTS", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun countRagChunks(): Int {
        val db = readableDatabase
        db.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_FACTS WHERE $RAG_SOURCE_SQL_PREDICATE",
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun countReadmeChunks(): Int = countRagChunks()

    fun getRagDocumentSummaries(): List<RagDocumentSummary> {
        val db = readableDatabase
        val result = mutableListOf<RagDocumentSummary>()
        db.rawQuery(
            """
            SELECT source, COUNT(*), MAX(updated_at)
            FROM $TABLE_FACTS
            WHERE $RAG_SOURCE_SQL_PREDICATE
            GROUP BY source
            """.trimIndent(),
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val source = cursor.getString(0).orEmpty().trim()
                val count = cursor.getInt(1)
                val updatedAt = cursor.getLong(2)
                if (source.isNotBlank() && count > 0) {
                    result.add(
                        RagDocumentSummary(
                            source = source,
                            displayName = ReadmeRagIndexer.sourceDisplayName(source),
                            chunkCount = count,
                            updatedAt = updatedAt
                        )
                    )
                }
            }
        }
        return result.sortedWith(
            compareBy<RagDocumentSummary> { ReadmeRagIndexer.sourceSortOrder(it.source) }
                .thenBy { it.displayName.lowercase(Locale.ROOT) }
        )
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

    /**
     * Replaces only user facts/notes so indexed RAG chunks (`readme`, `commands`, `notes`, `code`, `file:*`)
     * survive PC sync.
     */
    fun replaceUserEntries(entries: List<MemoryEntry>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_FACTS, "NOT ($RAG_SOURCE_SQL_PREDICATE)", null)
            entries
                .filterNot { ReadmeRagIndexer.isRagSource(it.source) }
                .forEach { entry ->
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

    /**
     * Replaces chunks for a specific document [source] (and any `${idPrefix}_code_*` code blocks
     * produced from that same document) while keeping all other RAG documents and user facts intact.
     */
    fun replaceChunksForSource(
        source: String,
        chunks: List<MemoryEntry>,
        idPrefix: String = ReadmeRagIndexer.chunkIdPrefixForSource(source)
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(
                TABLE_FACTS,
                "LOWER(source) = LOWER(?) OR remote_id LIKE ?",
                arrayOf(source.trim(), "${idPrefix}_code_%")
            )
            chunks.forEach { entry ->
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

    /**
     * Replaces README RAG chunks (`source = "readme"` plus `readme_code_*` code blocks)
     * while keeping all user facts & other indexed documents intact.
     */
    fun replaceReadmeChunks(chunks: List<MemoryEntry>) {
        replaceChunksForSource(
            source = ReadmeRagIndexer.README_SOURCE,
            chunks = chunks,
            idPrefix = ReadmeRagIndexer.chunkIdPrefixForSource(ReadmeRagIndexer.README_SOURCE)
        )
    }

    fun deleteBySource(source: String): Int {
        return writableDatabase.delete(
            TABLE_FACTS,
            "LOWER(source) = LOWER(?)",
            arrayOf(source.trim())
        )
    }

    fun deleteByRemoteId(id: String) {
        writableDatabase.delete(TABLE_FACTS, "remote_id = ?", arrayOf(id))
    }

    /**
     * Deletes quarantine (`staging`) entries created by a specific assistant generation UUID
     * when the user triggers Retry or manually deletes that message.
     */
    fun rollbackByGenerationId(genId: String): Int {
        if (genId.isBlank()) return 0
        return writableDatabase.delete(
            TABLE_FACTS,
            "generation_id = ? AND status = ?",
            arrayOf(genId, MemoryEntry.STATUS_STAGING)
        )
    }

    /**
     * Removes expired quarantine entries (`expires_at > 0 AND expires_at < now`).
     */
    fun runGarbageCollection(now: Long = System.currentTimeMillis()): Int {
        return writableDatabase.delete(
            TABLE_FACTS,
            "expires_at > 0 AND expires_at < ?",
            arrayOf(now.toString())
        )
    }

    fun getStagingEntriesSince(sinceMs: Long, nowMs: Long = System.currentTimeMillis()): List<MemoryEntry> {
        val result = mutableListOf<MemoryEntry>()
        readableDatabase.rawQuery(
            """
            SELECT remote_id, title, fact, source, timestamp, updated_at, id,
                   COALESCE(status, 'staging'), COALESCE(confidence, 0.4),
                   COALESCE(expires_at, 0), generation_id
            FROM $TABLE_FACTS
            WHERE status = ? AND timestamp >= ?
              AND (expires_at = 0 OR expires_at IS NULL OR expires_at >= ?)
            ORDER BY timestamp ASC
            """.trimIndent(),
            arrayOf(MemoryEntry.STATUS_STAGING, sinceMs.toString(), nowMs.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val entry = readEntryFromCursor(cursor)
                if (entry != null) result.add(entry)
            }
        }
        return result
    }

    fun confirmStagingEntry(id: String, nowMs: Long = System.currentTimeMillis()): Int {
        if (id.isBlank()) return 0
        val values = ContentValues().apply {
            put("status", MemoryEntry.STATUS_VERIFIED)
            put("confidence", MemoryEntry.DEFAULT_VERIFIED_CONFIDENCE)
            put("expires_at", 0L)
            put("updated_at", nowMs)
        }
        val updated = writableDatabase.update(TABLE_FACTS, values, "remote_id = ?", arrayOf(id))
        if (updated > 0) {
            setMemoryDirty(true)
        }
        return updated
    }

    fun deleteStagingEntry(id: String): Int {
        if (id.isBlank()) return 0
        return writableDatabase.delete(
            TABLE_FACTS,
            "remote_id = ? AND status = ?",
            arrayOf(id, MemoryEntry.STATUS_STAGING)
        )
    }

    fun extendStagingExpiry(ids: List<String>, newExpiresAt: Long): Int {
        if (ids.isEmpty()) return 0
        val db = writableDatabase
        var updated = 0
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("expires_at", newExpiresAt)
            }
            ids.forEach { remoteId ->
                updated += db.update(
                    TABLE_FACTS,
                    values,
                    "remote_id = ? AND status = ?",
                    arrayOf(remoteId, MemoryEntry.STATUS_STAGING)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return updated
    }

    fun promoteStagingToVerified(ids: List<String>, nowMs: Long = System.currentTimeMillis()): Int {
        if (ids.isEmpty()) return 0
        val db = writableDatabase
        var updated = 0
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("status", MemoryEntry.STATUS_VERIFIED)
                put("confidence", MemoryEntry.DEFAULT_VERIFIED_CONFIDENCE)
                put("expires_at", 0L)
                put("updated_at", nowMs)
            }
            ids.forEach { remoteId ->
                updated += db.update(TABLE_FACTS, values, "remote_id = ?", arrayOf(remoteId))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return updated
    }

    fun isMemoryDirty(): Boolean {
        return runCatching {
            readableDatabase.rawQuery(
                "SELECT value FROM $TABLE_META WHERE key = ?",
                arrayOf(META_KEY_DIRTY)
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) == "1" else false
            }
        }.getOrDefault(false)
    }

    fun setMemoryDirty(dirty: Boolean) {
        val values = ContentValues().apply {
            put("key", META_KEY_DIRTY)
            put("value", if (dirty) "1" else "0")
        }
        writableDatabase.insertWithOnConflict(TABLE_META, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    /**
     * Migrates legacy SharedPreferences entries into SQLite `memory.db` once if DB is empty.
     */
    fun migrateIfEmpty(legacyEntries: List<MemoryEntry>) {
        if (legacyEntries.isNotEmpty() && getUserEntries().isEmpty()) {
            legacyEntries.forEach { upsertEntry(it) }
        }
    }

    /**
     * Combined offline RAG retrieval powered by SQLite FTS5 + BM25 (with graceful Kotlin fallback
     * if FTS5 is unavailable on an older SQLite build).
     * Returns up to [maxUserFacts] user entries (`note`, `todo_json`, `sms_json`, etc.) plus
     * up to [maxReadmeChunks] matching RAG document chunks (`readme`, `commands`, `notes`, `code`, `file:*`).
     */
    fun searchRagContext(
        query: String,
        maxUserFacts: Int = 5,
        maxReadmeChunks: Int = 3
    ): List<MemoryEntry> {
        val ftsMatch = buildFts5MatchQuery(query)
        val lowerQuery = query.lowercase(Locale.ROOT)
        val broadRecall = BROAD_RECALL_HINTS.any { lowerQuery.contains(it) }

        if (fts5Available && ftsMatch.isNotBlank() && !broadRecall) {
            val ftsResult = runCatching {
                val topRag = queryFts5(ftsMatch, ragOnly = true, limit = maxReadmeChunks)
                val topUser = queryFts5(ftsMatch, ragOnly = false, limit = maxUserFacts)
                val userWithFallback = if (topUser.size < maxUserFacts) {
                    val recent = getUserEntries(includeStaging = false).take(3)
                    (topUser + recent).distinctBy { it.id }.take(maxUserFacts)
                } else {
                    topUser
                }
                (topRag + userWithFallback).distinctBy { it.id }
            }
            if (ftsResult.isSuccess) {
                val rows = ftsResult.getOrThrow()
                if (rows.isNotEmpty()) return rows
            } else {
                fts5Available = false
            }
        }

        // Fallback scorer (or broad recall / empty query): strictly exclude staging entries
        val verifiedOnly = getAllEntries().filter { it.status.equals(MemoryEntry.STATUS_VERIFIED, ignoreCase = true) }
        if (verifiedOnly.isEmpty()) return emptyList()

        val ragRows = verifiedOnly.filter { ReadmeRagIndexer.isRagSource(it.source) }
        val userRows = verifiedOnly.filterNot { ReadmeRagIndexer.isRagSource(it.source) }

        val topRag = scoreEntries(ragRows, query, limit = maxReadmeChunks, fallbackRecentCount = 0)
        val topUser = scoreEntries(userRows, query, limit = maxUserFacts, fallbackRecentCount = 3)
        return (topRag + topUser).distinctBy { it.id }
    }

    private fun queryFts5(
        matchQuery: String,
        ragOnly: Boolean,
        limit: Int
    ): List<MemoryEntry> {
        if (limit <= 0) return emptyList()
        val filterSql = if (ragOnly) {
            RAG_SOURCE_SQL_PREDICATE_F
        } else {
            "NOT ($RAG_SOURCE_SQL_PREDICATE_F)"
        }
        val now = System.currentTimeMillis()
        // Strictly exclude quarantine (staging) entries from prompt/RAG retrieval.
        val sql = """
            SELECT f.remote_id, f.title, f.fact, f.source, f.timestamp, f.updated_at, f.id,
                   COALESCE(f.status, 'verified'), COALESCE(f.confidence, 0.9),
                   COALESCE(f.expires_at, 0), f.generation_id,
                   (bm25($TABLE_FACTS_FTS, 2.0, 1.0, 0.2) * (0.5 + COALESCE(f.confidence, 0.4))) AS weighted_rank
            FROM $TABLE_FACTS_FTS
            JOIN $TABLE_FACTS f ON f.id = $TABLE_FACTS_FTS.rowid
            WHERE $TABLE_FACTS_FTS MATCH ? AND $filterSql
              AND COALESCE(f.status, 'verified') = 'verified'
              AND (f.expires_at = 0 OR f.expires_at IS NULL OR f.expires_at >= ?)
            ORDER BY weighted_rank ASC, f.updated_at DESC
            LIMIT ?
        """.trimIndent()
        val results = mutableListOf<MemoryEntry>()
        readableDatabase.rawQuery(sql, arrayOf(matchQuery, now.toString(), limit.toString())).use { cursor ->
            while (cursor.moveToNext()) {
                val entry = readEntryFromCursor(cursor)
                if (entry != null) results.add(entry)
            }
        }
        return results
    }

    fun searchRelevantFacts(query: String, limit: Int = 8): List<MemoryEntry> {
        return searchRagContext(
            query = query,
            maxUserFacts = (limit - 3).coerceAtLeast(2),
            maxReadmeChunks = 3
        ).take(limit)
    }

    private fun scoreEntries(
        pool: List<MemoryEntry>,
        query: String,
        limit: Int,
        fallbackRecentCount: Int
    ): List<MemoryEntry> {
        if (pool.isEmpty() || limit <= 0) return emptyList()

        val lowerQuery = query.lowercase(Locale.ROOT)
        val broadRecall = BROAD_RECALL_HINTS.any { lowerQuery.contains(it) }
        val queryTokens = tokenize(lowerQuery)
        if (queryTokens.isEmpty() || (broadRecall && fallbackRecentCount > 0)) {
            return if (fallbackRecentCount > 0) pool.take(limit) else emptyList()
        }

        val scored = pool.map { entry ->
            val titleLower = entry.title.lowercase(Locale.ROOT)
            val haystack = "$titleLower ${entry.content.lowercase(Locale.ROOT)}"
            val entryTokens = tokenize(haystack)
            val titleTokens = tokenize(titleLower)
            var score = 0.0
            for (qt in queryTokens) {
                val stem = if (qt.length >= 5) qt.take(qt.length - 2) else if (qt.length >= 4) qt.take(qt.length - 1) else qt
                if (qt in titleTokens) {
                    score += 4.5
                } else if (qt in entryTokens) {
                    score += 3.0
                } else if (stem.length >= 3 && haystack.contains(stem)) {
                    score += 1.6
                }
            }
            val recencyBoost = (entry.updatedAt / 1_000_000_000_000.0).coerceAtMost(0.4)
            val confidenceWeight = 0.5 + entry.confidence.coerceIn(0.0, 1.0)
            entry to (if (score > 0.0) (score + recencyBoost) * confidenceWeight else 0.0)
        }

        val matched = scored
            .filter { it.second > 0.0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .take(limit)

        return if (matched.size >= limit || fallbackRecentCount <= 0) {
            matched
        } else {
            (matched + pool.take(fallbackRecentCount)).distinctBy { it.id }.take(limit)
        }
    }

    private fun entryToContentValues(entry: MemoryEntry): ContentValues = ContentValues().apply {
        put("remote_id", entry.id.ifBlank { UUID.randomUUID().toString() })
        put("title", entry.title.trim().ifBlank { entry.content.trim().take(48) })
        put("fact", entry.content.trim())
        put("source", entry.source.trim().ifBlank { MemoryEntry.SOURCE_DIALOG })
        put("created_at", formatIso(entry.timestamp))
        put("timestamp", entry.timestamp)
        put("updated_at", entry.updatedAt)
        put("status", entry.status.ifBlank { MemoryEntry.STATUS_VERIFIED })
        put("confidence", entry.confidence)
        put("expires_at", entry.expiresAt)
        if (entry.generationId.isNullOrBlank()) {
            putNull("generation_id")
        } else {
            put("generation_id", entry.generationId)
        }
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
        private const val DB_VERSION = 3
        private const val TABLE_FACTS = "facts"
        private const val TABLE_FACTS_FTS = "facts_fts"
        private const val TABLE_META = "memory_meta"
        private const val META_KEY_DIRTY = "dirty"
        private const val RAG_SOURCE_SQL_PREDICATE =
            "(LOWER(source) IN ('readme','commands','notes','code') OR LOWER(source) LIKE 'file:%')"
        private const val RAG_SOURCE_SQL_PREDICATE_F =
            "(LOWER(f.source) IN ('readme','commands','notes','code') OR LOWER(f.source) LIKE 'file:%')"

        /**
         * Preprocesses user queries into a safe SQLite FTS5 MATCH expression with stop-word
         * removal and Russian-friendly prefix wildcards (`слово*`) for words longer than 4 chars.
         */
        fun buildFts5MatchQuery(rawQuery: String): String {
            val cleaned = rawQuery.lowercase(Locale.ROOT)
                .split(Regex("[^\\p{L}\\p{Nd}_]+"))
                .map { it.trim() }
                .filter { it.length >= 3 && it !in STOP_WORDS }
                .distinct()
                .take(10)
            if (cleaned.isEmpty()) return ""
            return cleaned.joinToString(" OR ") { token ->
                if (token.length > 4) {
                    val stem = stemForPrefix(token)
                    "$stem*"
                } else {
                    token
                }
            }
        }

        private fun stemForPrefix(token: String): String {
            val isCyrillic = token.any { it in '\u0400'..'\u04FF' || it == 'ё' }
            if (!isCyrillic) return token
            return when {
                token.length >= 9 -> token.dropLast(3)
                token.length >= 7 -> token.dropLast(2)
                token.length >= 5 -> token.dropLast(1)
                else -> token
            }.takeIf { it.length >= 4 } ?: token
        }

        /**
         * Adaptive SQLite page cache limit in KiB (negative values in SQLite PRAGMA cache_size mean KiB):
         *  - <= 4 GB RAM -> -2000 (~2 MB)
         *  -  > 4 GB RAM -> -8000 (~8 MB)
         */
        fun sqliteCacheSizeKbForRamGb(totalRamGb: Int): Int =
            if (totalRamGb <= 4) -2000 else -8000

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
