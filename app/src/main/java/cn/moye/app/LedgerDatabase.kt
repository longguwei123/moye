package cn.moye.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Independent SQLite database `ledger.db` (Redline 5 compliant).
 * Never touches `MoyeDatabase` or any legacy table/book JSON schema.
 */
class LedgerDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {
    companion object {
        const val DB_NAME = "ledger.db"
        const val DB_VERSION = 3

        private const val T_ENTITY = "ledger_entity"
        private const val T_CHANGE = "ledger_change"
        private const val T_LADDER = "ledger_ladder"
        private const val T_PIPELINE = "book_pipeline"
        private const val T_AUTHORSHIP = "chapter_authorship"
        private const val T_PUBLISH = "chapter_publish"
        private const val T_METRICS = "chapter_metrics"
        private const val T_AI_OUTCOME = "ai_outcome"
        private const val T_BENCHMARK = "benchmark_rhythm"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_ENTITY (
                book_id TEXT NOT NULL,
                entity_id TEXT NOT NULL,
                type TEXT NOT NULL,
                name TEXT NOT NULL,
                aliases_json TEXT NOT NULL DEFAULT '[]',
                attrs_json TEXT NOT NULL DEFAULT '{}',
                created_chapter INTEGER NOT NULL DEFAULT 1,
                PRIMARY KEY (book_id, entity_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_CHANGE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                book_id TEXT NOT NULL,
                branch_id TEXT NOT NULL DEFAULT 'main',
                chapter_index INTEGER NOT NULL,
                seq INTEGER NOT NULL DEFAULT 0,
                op TEXT NOT NULL,
                payload_json TEXT NOT NULL,
                source TEXT NOT NULL DEFAULT 'manual',
                confirmed_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_ledger_change_book_branch_ch ON $T_CHANGE(book_id, branch_id, chapter_index, seq)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_LADDER (
                book_id TEXT NOT NULL,
                ladder_id TEXT NOT NULL,
                name TEXT NOT NULL,
                levels_json TEXT NOT NULL DEFAULT '[]',
                PRIMARY KEY (book_id, ladder_id)
            )
            """.trimIndent()
        )
        createPhase3Tables(db)
        createPhase4Tables(db)
    }

    private fun createPhase3Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_PIPELINE (
                book_id TEXT PRIMARY KEY,
                stage TEXT NOT NULL DEFAULT 'TOPIC',
                checklist_json TEXT NOT NULL DEFAULT '{}',
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_AUTHORSHIP (
                book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                ai_chars INTEGER NOT NULL DEFAULT 0,
                final_chars INTEGER NOT NULL DEFAULT 0,
                edited_chars INTEGER NOT NULL DEFAULT 0,
                ratio REAL NOT NULL DEFAULT 1.0,
                updated_at INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (book_id, chapter_index)
            )
            """.trimIndent()
        )
    }

    private fun createPhase4Tables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_PUBLISH (
                book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                published_at INTEGER NOT NULL,
                PRIMARY KEY (book_id, chapter_index)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_METRICS (
                book_id TEXT NOT NULL,
                chapter_index INTEGER NOT NULL,
                readers INTEGER NOT NULL,
                completion_rate REAL,
                favorites INTEGER,
                comments INTEGER,
                recorded_at INTEGER NOT NULL,
                PRIMARY KEY (book_id, chapter_index)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_AI_OUTCOME (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                task_id TEXT NOT NULL,
                model TEXT NOT NULL,
                adopted INTEGER NOT NULL,
                edit_ratio REAL NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $T_BENCHMARK (
                book_id TEXT PRIMARY KEY,
                book_label TEXT NOT NULL,
                rows_json TEXT NOT NULL DEFAULT '[]',
                summary_stats TEXT NOT NULL DEFAULT '',
                source_text TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createPhase3Tables(db)
        }
        if (oldVersion < 3) {
            createPhase4Tables(db)
        }
    }

    fun upsertEntity(entity: LedgerEntity) {
        val db = writableDatabase
        val aliasesArr = JSONArray().apply { entity.aliases.forEach { put(it) } }
        val attrsObj = JSONObject().apply { entity.attrs.forEach { (k, v) -> put(k, v) } }
        val cv = ContentValues().apply {
            put("book_id", entity.bookId)
            put("entity_id", entity.entityId)
            put("type", entity.type.wire)
            put("name", entity.name)
            put("aliases_json", aliasesArr.toString())
            put("attrs_json", attrsObj.toString())
            put("created_chapter", entity.createdChapter)
        }
        db.insertWithOnConflict(T_ENTITY, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listEntities(bookId: String): List<LedgerEntity> {
        val db = readableDatabase
        val result = mutableListOf<LedgerEntity>()
        db.query(
            T_ENTITY,
            arrayOf("entity_id", "type", "name", "aliases_json", "attrs_json", "created_chapter"),
            "book_id = ?",
            arrayOf(bookId),
            null,
            null,
            "created_chapter ASC, name ASC"
        ).use { c ->
            while (c.moveToNext()) {
                val aliases = parseStringList(c.getString(3))
                val attrs = parseStringMap(c.getString(4))
                result += LedgerEntity(
                    bookId = bookId,
                    entityId = c.getString(0),
                    type = LedgerEntityType.fromWire(c.getString(1)),
                    name = c.getString(2),
                    aliases = aliases,
                    attrs = attrs,
                    createdChapter = c.getInt(5)
                )
            }
        }
        return result
    }

    fun insertChanges(changes: List<LedgerChange>, replaceChapterAiExtract: Boolean = false) {
        if (changes.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (replaceChapterAiExtract) {
                val chaptersToClean = changes
                    .filter { it.source == "ai_extract" }
                    .map { Triple(it.bookId, it.branchId.ifBlank { "main" }, it.chapterIndex) }
                    .distinct()
                for ((bId, brId, chIdx) in chaptersToClean) {
                    db.delete(
                        T_CHANGE,
                        "book_id = ? AND branch_id = ? AND chapter_index = ? AND source = 'ai_extract'",
                        arrayOf(bId, brId, chIdx.toString())
                    )
                }
            }
            val now = System.currentTimeMillis()
            for (ch in changes) {
                val payload = JSONObject()
                    .put("entityId", ch.entityId)
                    .put("field", ch.field)
                    .put("from", ch.fromValue)
                    .put("to", ch.toValue)
                    .put("target", ch.targetEntityId)
                    .put("evidence", ch.evidence)
                if (ch.dueChapter != null) payload.put("dueChapter", ch.dueChapter)

                val cv = ContentValues().apply {
                    put("book_id", ch.bookId)
                    put("branch_id", ch.branchId.ifBlank { "main" })
                    put("chapter_index", ch.chapterIndex)
                    put("seq", ch.seq)
                    put("op", ch.op.wire)
                    put("payload_json", payload.toString())
                    put("source", ch.source.ifBlank { "manual" })
                    put("confirmed_at", if (ch.confirmedAt > 0L) ch.confirmedAt else now)
                }
                db.insert(T_CHANGE, null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Inherits ancestor branch ledger changes up to `maxChapterIndex` when switching to a newly forked branch
     * that has no recorded changes of its own yet.
     */
    fun inheritBranchChangesIfEmpty(bookId: String, fromBranchId: String, toBranchId: String, maxChapterIndex: Int) {
        val cleanTo = toBranchId.ifBlank { "main" }
        val cleanFrom = fromBranchId.ifBlank { "main" }
        if (cleanTo == cleanFrom) return
        val existingTarget = listChanges(bookId, cleanTo)
        if (existingTarget.isNotEmpty()) return
        val sourceChanges = listChanges(bookId, cleanFrom).filter { it.chapterIndex <= maxChapterIndex }
        if (sourceChanges.isEmpty()) return
        insertChanges(sourceChanges.map { it.copy(id = 0L, branchId = cleanTo) }, replaceChapterAiExtract = false)
    }

    fun deleteChange(changeId: Long) {
        writableDatabase.delete(T_CHANGE, "id = ?", arrayOf(changeId.toString()))
    }

    fun listChanges(bookId: String, branchId: String? = null): List<LedgerChange> {
        val db = readableDatabase
        val selection = if (branchId != null) "book_id = ? AND branch_id = ?" else "book_id = ?"
        val args = if (branchId != null) arrayOf(bookId, branchId) else arrayOf(bookId)
        val result = mutableListOf<LedgerChange>()
        db.query(
            T_CHANGE,
            arrayOf("id", "branch_id", "chapter_index", "seq", "op", "payload_json", "source", "confirmed_at"),
            selection,
            args,
            null,
            null,
            "chapter_index ASC, seq ASC, id ASC"
        ).use { c ->
            while (c.moveToNext()) {
                val payload = try {
                    JSONObject(c.getString(5))
                } catch (_: Exception) {
                    JSONObject()
                }
                val due = if (payload.has("dueChapter") && !payload.isNull("dueChapter")) {
                    payload.optInt("dueChapter", -1).takeIf { it > 0 }
                } else null
                result += LedgerChange(
                    id = c.getLong(0),
                    bookId = bookId,
                    branchId = c.getString(1),
                    chapterIndex = c.getInt(2),
                    seq = c.getInt(3),
                    op = LedgerChangeOp.fromWire(c.getString(4)),
                    entityId = payload.optString("entityId"),
                    field = payload.optString("field"),
                    fromValue = payload.optString("from"),
                    toValue = payload.optString("to"),
                    targetEntityId = payload.optString("target"),
                    dueChapter = due,
                    evidence = payload.optString("evidence"),
                    source = c.getString(6),
                    confirmedAt = c.getLong(7)
                )
            }
        }
        return result
    }

    fun upsertLadder(ladder: LedgerLadder) {
        val db = writableDatabase
        val arr = JSONArray().apply { ladder.levels.forEach { put(it) } }
        val cv = ContentValues().apply {
            put("book_id", ladder.bookId)
            put("ladder_id", ladder.ladderId)
            put("name", ladder.name)
            put("levels_json", arr.toString())
        }
        db.insertWithOnConflict(T_LADDER, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteLadder(bookId: String, ladderId: String) {
        writableDatabase.delete(T_LADDER, "book_id = ? AND ladder_id = ?", arrayOf(bookId, ladderId))
    }

    fun listLadders(bookId: String): List<LedgerLadder> {
        val db = readableDatabase
        val result = mutableListOf<LedgerLadder>()
        db.query(
            T_LADDER,
            arrayOf("ladder_id", "name", "levels_json"),
            "book_id = ?",
            arrayOf(bookId),
            null,
            null,
            "name ASC"
        ).use { c ->
            while (c.moveToNext()) {
                result += LedgerLadder(
                    bookId = bookId,
                    ladderId = c.getString(0),
                    name = c.getString(1),
                    levels = parseStringList(c.getString(2))
                )
            }
        }
        return result
    }

    fun deleteBookLedger(bookId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(T_ENTITY, "book_id = ?", arrayOf(bookId))
            db.delete(T_CHANGE, "book_id = ?", arrayOf(bookId))
            db.delete(T_LADDER, "book_id = ?", arrayOf(bookId))
            db.delete(T_PIPELINE, "book_id = ?", arrayOf(bookId))
            db.delete(T_AUTHORSHIP, "book_id = ?", arrayOf(bookId))
            db.delete(T_PUBLISH, "book_id = ?", arrayOf(bookId))
            db.delete(T_METRICS, "book_id = ?", arrayOf(bookId))
            db.delete(T_BENCHMARK, "book_id = ?", arrayOf(bookId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun setChapterPublished(bookId: String, chapterIndex: Int, published: Boolean, publishedAt: Long = System.currentTimeMillis()) {
        if (!published) {
            writableDatabase.delete(T_PUBLISH, "book_id = ? AND chapter_index = ?", arrayOf(bookId, chapterIndex.toString()))
            return
        }
        val cv = ContentValues().apply {
            put("book_id", bookId)
            put("chapter_index", chapterIndex)
            put("published_at", publishedAt)
        }
        writableDatabase.insertWithOnConflict(T_PUBLISH, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun listPublishedChapters(bookId: String): Map<Int, Long> {
        val map = LinkedHashMap<Int, Long>()
        readableDatabase.query(
            T_PUBLISH,
            arrayOf("chapter_index", "published_at"),
            "book_id = ?",
            arrayOf(bookId),
            null,
            null,
            "chapter_index ASC"
        ).use { c ->
            while (c.moveToNext()) {
                map[c.getInt(0)] = c.getLong(1)
            }
        }
        return map
    }

    fun upsertChapterMetrics(bookId: String, rows: List<ChapterMetricRow>) {
        if (rows.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for (r in rows) {
                val cv = ContentValues().apply {
                    put("book_id", bookId)
                    put("chapter_index", r.chapterIndex)
                    put("readers", r.readers)
                    if (r.completionRate != null) put("completion_rate", r.completionRate) else putNull("completion_rate")
                    if (r.favorites != null) put("favorites", r.favorites) else putNull("favorites")
                    if (r.comments != null) put("comments", r.comments) else putNull("comments")
                    put("recorded_at", now)
                }
                db.insertWithOnConflict(T_METRICS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun listChapterMetrics(bookId: String): List<ChapterMetricRow> {
        val out = mutableListOf<ChapterMetricRow>()
        readableDatabase.query(
            T_METRICS,
            arrayOf("chapter_index", "readers", "completion_rate", "favorites", "comments"),
            "book_id = ?",
            arrayOf(bookId),
            null,
            null,
            "chapter_index ASC"
        ).use { c ->
            while (c.moveToNext()) {
                out += ChapterMetricRow(
                    chapterIndex = c.getInt(0),
                    readers = c.getInt(1),
                    completionRate = if (c.isNull(2)) null else c.getDouble(2),
                    favorites = if (c.isNull(3)) null else c.getInt(3),
                    comments = if (c.isNull(4)) null else c.getInt(4)
                )
            }
        }
        return out
    }

    fun recordAiOutcome(taskId: String, model: String, adopted: Boolean, editRatio: Double) {
        if (taskId.isBlank() || model.isBlank()) return
        val cv = ContentValues().apply {
            put("task_id", taskId)
            put("model", model)
            put("adopted", if (adopted) 1 else 0)
            put("edit_ratio", editRatio)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert(T_AI_OUTCOME, null, cv)
    }

    fun listAiOutcomes(): List<ModelOutcomeRow> {
        val out = mutableListOf<ModelOutcomeRow>()
        readableDatabase.query(
            T_AI_OUTCOME,
            arrayOf("task_id", "model", "adopted", "edit_ratio"),
            null,
            null,
            null,
            null,
            "id DESC",
            "1000"
        ).use { c ->
            while (c.moveToNext()) {
                out += ModelOutcomeRow(
                    taskId = c.getString(0),
                    model = c.getString(1),
                    adopted = c.getInt(2) == 1,
                    editRatio = c.getDouble(3)
                )
            }
        }
        return out
    }

    fun saveBenchmarkRhythm(bookId: String, summary: BenchmarkRhythmSummary, retainedSourceText: String) {
        val arr = JSONArray()
        for (r in summary.rows) {
            val beatsArr = JSONArray().apply { r.beats.forEach { put(it) } }
            arr.put(
                JSONObject()
                    .put("chapter", r.chapter)
                    .put("words", r.words)
                    .put("function", r.function)
                    .put("beats", beatsArr)
                    .put("hook", r.hook)
                    .put("payoff", r.payoff)
                    .put("tension", r.tension)
            )
        }
        val cv = ContentValues().apply {
            put("book_id", bookId)
            put("book_label", summary.bookLabel)
            put("rows_json", arr.toString())
            put("summary_stats", summary.summaryStats)
            put("source_text", if (summary.sourceTextRetained) retainedSourceText else "")
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(T_BENCHMARK, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun loadBenchmarkRhythm(bookId: String): Pair<BenchmarkRhythmSummary, String>? {
        readableDatabase.query(
            T_BENCHMARK,
            arrayOf("book_label", "rows_json", "summary_stats", "source_text"),
            "book_id = ?",
            arrayOf(bookId),
            null,
            null,
            null
        ).use { c ->
            if (!c.moveToFirst()) return null
            val label = c.getString(0)
            val rowsRaw = c.getString(1)
            val stats = c.getString(2)
            val src = c.getString(3).orEmpty()
            val rows = BenchmarkAnalyzer.parseBeatsJson(null, """{"chapters":$rowsRaw}""")
            return BenchmarkRhythmSummary(
                bookLabel = label,
                rows = rows,
                summaryStats = stats.ifBlank { BenchmarkAnalyzer.summarizeRhythm(rows) },
                sourceTextRetained = src.isNotEmpty()
            ) to src
        }
    }

    fun getPipelineManualOverrides(bookId: String): Map<String, Boolean> {
        val db = readableDatabase
        db.query(
            T_PIPELINE,
            arrayOf("checklist_json"),
            "book_id = ?",
            arrayOf(bookId),
            null,
            null,
            null
        ).use { c ->
            if (!c.moveToFirst()) return emptyMap()
            val raw = c.getString(0)
            return try {
                val obj = JSONObject(raw)
                val map = LinkedHashMap<String, Boolean>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = obj.optBoolean(k, false)
                }
                map
            } catch (_: Exception) {
                emptyMap()
            }
        }
    }

    fun setPipelineManualItem(bookId: String, itemId: String, done: Boolean, stageName: String) {
        val current = getPipelineManualOverrides(bookId).toMutableMap()
        current[itemId] = done
        val obj = JSONObject()
        current.forEach { (k, v) -> obj.put(k, v) }
        val cv = ContentValues().apply {
            put("book_id", bookId)
            put("stage", stageName)
            put("checklist_json", obj.toString())
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(T_PIPELINE, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun saveChapterAuthorship(stats: ChapterAuthorshipStats) {
        val cv = ContentValues().apply {
            put("book_id", stats.bookId)
            put("chapter_index", stats.chapterIndex)
            put("ai_chars", stats.aiChars)
            put("final_chars", stats.finalChars)
            put("edited_chars", stats.editedChars)
            put("ratio", stats.ratio)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(T_AUTHORSHIP, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getLatestChapterAuthorship(bookId: String): ChapterAuthorshipStats? {
        readableDatabase.query(
            T_AUTHORSHIP,
            arrayOf("chapter_index", "ai_chars", "final_chars", "edited_chars", "ratio"),
            "book_id = ?",
            arrayOf(bookId),
            null,
            null,
            "chapter_index DESC",
            "1"
        ).use { c ->
            if (!c.moveToFirst()) return null
            return ChapterAuthorshipStats(
                bookId = bookId,
                chapterIndex = c.getInt(0),
                aiChars = c.getInt(1),
                finalChars = c.getInt(2),
                editedChars = c.getInt(3),
                ratio = c.getDouble(4)
            )
        }
    }

    fun exportAllJson(): JSONObject {
        val db = readableDatabase
        val entitiesArr = JSONArray()
        db.query(
            T_ENTITY,
            arrayOf("book_id", "entity_id", "type", "name", "aliases_json", "attrs_json", "created_chapter"),
            null, null, null, null, null
        ).use { c ->
            while (c.moveToNext()) {
                entitiesArr.put(
                    JSONObject()
                        .put("book_id", c.getString(0))
                        .put("entity_id", c.getString(1))
                        .put("type", c.getString(2))
                        .put("name", c.getString(3))
                        .put("aliases_json", c.getString(4))
                        .put("attrs_json", c.getString(5))
                        .put("created_chapter", c.getInt(6))
                )
            }
        }

        val changesArr = JSONArray()
        db.query(
            T_CHANGE,
            arrayOf("book_id", "branch_id", "chapter_index", "seq", "op", "payload_json", "source", "confirmed_at"),
            null, null, null, null, "id ASC"
        ).use { c ->
            while (c.moveToNext()) {
                changesArr.put(
                    JSONObject()
                        .put("book_id", c.getString(0))
                        .put("branch_id", c.getString(1))
                        .put("chapter_index", c.getInt(2))
                        .put("seq", c.getInt(3))
                        .put("op", c.getString(4))
                        .put("payload_json", c.getString(5))
                        .put("source", c.getString(6))
                        .put("confirmed_at", c.getLong(7))
                )
            }
        }

        val laddersArr = JSONArray()
        db.query(
            T_LADDER,
            arrayOf("book_id", "ladder_id", "name", "levels_json"),
            null, null, null, null, null
        ).use { c ->
            while (c.moveToNext()) {
                laddersArr.put(
                    JSONObject()
                        .put("book_id", c.getString(0))
                        .put("ladder_id", c.getString(1))
                        .put("name", c.getString(2))
                        .put("levels_json", c.getString(3))
                )
            }
        }

        val pipelinesArr = JSONArray()
        db.query(T_PIPELINE, arrayOf("book_id", "stage", "checklist_json", "updated_at"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                pipelinesArr.put(
                    JSONObject()
                        .put("book_id", c.getString(0))
                        .put("stage", c.getString(1))
                        .put("checklist_json", c.getString(2))
                        .put("updated_at", c.getLong(3))
                )
            }
        }

        val authorshipsArr = JSONArray()
        db.query(T_AUTHORSHIP, arrayOf("book_id", "chapter_index", "ai_chars", "final_chars", "edited_chars", "ratio", "updated_at"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                authorshipsArr.put(
                    JSONObject()
                        .put("book_id", c.getString(0))
                        .put("chapter_index", c.getInt(1))
                        .put("ai_chars", c.getInt(2))
                        .put("final_chars", c.getInt(3))
                        .put("edited_chars", c.getInt(4))
                        .put("ratio", c.getDouble(5))
                        .put("updated_at", c.getLong(6))
                )
            }
        }

        val publishesArr = JSONArray()
        db.query(T_PUBLISH, arrayOf("book_id", "chapter_index", "published_at"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                publishesArr.put(
                    JSONObject()
                        .put("book_id", c.getString(0))
                        .put("chapter_index", c.getInt(1))
                        .put("published_at", c.getLong(2))
                )
            }
        }

        val metricsArr = JSONArray()
        db.query(T_METRICS, arrayOf("book_id", "chapter_index", "readers", "completion_rate", "favorites", "comments", "recorded_at"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val o = JSONObject()
                    .put("book_id", c.getString(0))
                    .put("chapter_index", c.getInt(1))
                    .put("readers", c.getInt(2))
                    .put("recorded_at", c.getLong(6))
                if (!c.isNull(3)) o.put("completion_rate", c.getDouble(3))
                if (!c.isNull(4)) o.put("favorites", c.getInt(4))
                if (!c.isNull(5)) o.put("comments", c.getInt(5))
                metricsArr.put(o)
            }
        }

        val outcomesArr = JSONArray()
        db.query(T_AI_OUTCOME, arrayOf("task_id", "model", "adopted", "edit_ratio", "created_at"), null, null, null, null, "id ASC").use { c ->
            while (c.moveToNext()) {
                outcomesArr.put(
                    JSONObject()
                        .put("task_id", c.getString(0))
                        .put("model", c.getString(1))
                        .put("adopted", c.getInt(2))
                        .put("edit_ratio", c.getDouble(3))
                        .put("created_at", c.getLong(4))
                )
            }
        }

        val benchmarksArr = JSONArray()
        db.query(T_BENCHMARK, arrayOf("book_id", "book_label", "rows_json", "summary_stats", "source_text", "updated_at"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                benchmarksArr.put(
                    JSONObject()
                        .put("book_id", c.getString(0))
                        .put("book_label", c.getString(1))
                        .put("rows_json", c.getString(2))
                        .put("summary_stats", c.getString(3))
                        .put("source_text", c.getString(4))
                        .put("updated_at", c.getLong(5))
                )
            }
        }

        return JSONObject()
            .put("format", "moye-ledger-backup")
            .put("version", 3)
            .put("entities", entitiesArr)
            .put("changes", changesArr)
            .put("ladders", laddersArr)
            .put("pipelines", pipelinesArr)
            .put("authorships", authorshipsArr)
            .put("publishes", publishesArr)
            .put("metrics", metricsArr)
            .put("aiOutcomes", outcomesArr)
            .put("benchmarks", benchmarksArr)
    }

    fun importAllJson(backup: JSONObject, replaceExisting: Boolean = false) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (replaceExisting) {
                db.delete(T_ENTITY, null, null)
                db.delete(T_CHANGE, null, null)
                db.delete(T_LADDER, null, null)
                db.delete(T_PIPELINE, null, null)
                db.delete(T_AUTHORSHIP, null, null)
                db.delete(T_PUBLISH, null, null)
                db.delete(T_METRICS, null, null)
                db.delete(T_AI_OUTCOME, null, null)
                db.delete(T_BENCHMARK, null, null)
            }
            val entities = backup.optJSONArray("entities") ?: JSONArray()
            for (i in 0 until entities.length()) {
                val o = entities.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("book_id", o.optString("book_id"))
                    put("entity_id", o.optString("entity_id"))
                    put("type", o.optString("type", "character"))
                    put("name", o.optString("name"))
                    put("aliases_json", o.optString("aliases_json", "[]"))
                    put("attrs_json", o.optString("attrs_json", "{}"))
                    put("created_chapter", o.optInt("created_chapter", 1))
                }
                db.insertWithOnConflict(T_ENTITY, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val changes = backup.optJSONArray("changes") ?: JSONArray()
            for (i in 0 until changes.length()) {
                val o = changes.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("book_id", o.optString("book_id"))
                    put("branch_id", o.optString("branch_id", "main"))
                    put("chapter_index", o.optInt("chapter_index", 1))
                    put("seq", o.optInt("seq", 0))
                    put("op", o.optString("op", "set"))
                    put("payload_json", o.optString("payload_json", "{}"))
                    put("source", o.optString("source", "import"))
                    put("confirmed_at", o.optLong("confirmed_at", 0L))
                }
                db.insert(T_CHANGE, null, cv)
            }
            val ladders = backup.optJSONArray("ladders") ?: JSONArray()
            for (i in 0 until ladders.length()) {
                val o = ladders.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("book_id", o.optString("book_id"))
                    put("ladder_id", o.optString("ladder_id"))
                    put("name", o.optString("name"))
                    put("levels_json", o.optString("levels_json", "[]"))
                }
                db.insertWithOnConflict(T_LADDER, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val pipelines = backup.optJSONArray("pipelines") ?: JSONArray()
            for (i in 0 until pipelines.length()) {
                val o = pipelines.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("book_id", o.optString("book_id"))
                    put("stage", o.optString("stage", "TOPIC"))
                    put("checklist_json", o.optString("checklist_json", "{}"))
                    put("updated_at", o.optLong("updated_at", 0L))
                }
                db.insertWithOnConflict(T_PIPELINE, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val authorships = backup.optJSONArray("authorships") ?: JSONArray()
            for (i in 0 until authorships.length()) {
                val o = authorships.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("book_id", o.optString("book_id"))
                    put("chapter_index", o.optInt("chapter_index", 0))
                    put("ai_chars", o.optInt("ai_chars", 0))
                    put("final_chars", o.optInt("final_chars", 0))
                    put("edited_chars", o.optInt("edited_chars", 0))
                    put("ratio", o.optDouble("ratio", 1.0))
                    put("updated_at", o.optLong("updated_at", 0L))
                }
                db.insertWithOnConflict(T_AUTHORSHIP, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val publishes = backup.optJSONArray("publishes") ?: JSONArray()
            for (i in 0 until publishes.length()) {
                val o = publishes.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("book_id", o.optString("book_id"))
                    put("chapter_index", o.optInt("chapter_index", 0))
                    put("published_at", o.optLong("published_at", 0L))
                }
                db.insertWithOnConflict(T_PUBLISH, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val metrics = backup.optJSONArray("metrics") ?: JSONArray()
            for (i in 0 until metrics.length()) {
                val o = metrics.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("book_id", o.optString("book_id"))
                    put("chapter_index", o.optInt("chapter_index", 1))
                    put("readers", o.optInt("readers", 0))
                    if (o.has("completion_rate") && !o.isNull("completion_rate")) put("completion_rate", o.optDouble("completion_rate")) else putNull("completion_rate")
                    if (o.has("favorites") && !o.isNull("favorites")) put("favorites", o.optInt("favorites")) else putNull("favorites")
                    if (o.has("comments") && !o.isNull("comments")) put("comments", o.optInt("comments")) else putNull("comments")
                    put("recorded_at", o.optLong("recorded_at", 0L))
                }
                db.insertWithOnConflict(T_METRICS, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val outcomes = backup.optJSONArray("aiOutcomes") ?: JSONArray()
            for (i in 0 until outcomes.length()) {
                val o = outcomes.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("task_id", o.optString("task_id"))
                    put("model", o.optString("model"))
                    put("adopted", o.optInt("adopted", 0))
                    put("edit_ratio", o.optDouble("edit_ratio", 0.0))
                    put("created_at", o.optLong("created_at", 0L))
                }
                db.insert(T_AI_OUTCOME, null, cv)
            }
            val benchmarks = backup.optJSONArray("benchmarks") ?: JSONArray()
            for (i in 0 until benchmarks.length()) {
                val o = benchmarks.optJSONObject(i) ?: continue
                val cv = ContentValues().apply {
                    put("book_id", o.optString("book_id"))
                    put("book_label", o.optString("book_label"))
                    put("rows_json", o.optString("rows_json", "[]"))
                    put("summary_stats", o.optString("summary_stats", ""))
                    put("source_text", o.optString("source_text", ""))
                    put("updated_at", o.optLong("updated_at", 0L))
                }
                db.insertWithOnConflict(T_BENCHMARK, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun parseStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optString(k)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }
}

/**
 * Pure read-only legacy importer: extracts characters from Knowledge and threads/foreshadowing
 * from StoryState into LedgerEntity list without touching legacy book JSON (Redline 2 & 5).
 */
object LedgerLegacyImporter {

    fun extractFromBookJson(bookId: String, bookJson: JSONObject): List<LedgerEntity> {
        val result = mutableListOf<LedgerEntity>()

        // 1. Knowledge -> character entities (supports both JSONArray aliases/dynamicStatus and CSV string fallback)
        val knowledge = bookJson.optJSONObject("knowledge")
        val entries = knowledge?.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until entries.length()) {
            val e = entries.optJSONObject(i) ?: continue
            val kind = e.optString("kind").trim().lowercase()
            val name = e.optString("name").trim()
            if (name.isEmpty()) continue
            if (kind == "character" || kind == "人物") {
                val aliasesJsonArr = e.optJSONArray("aliases")
                val aliases = if (aliasesJsonArr != null) {
                    (0 until aliasesJsonArr.length())
                        .mapNotNull { aliasesJsonArr.optString(it).trim().takeIf { s -> s.isNotEmpty() } }
                } else {
                    e.optString("aliases")
                        .split(",", "，", "、", "/", "|")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                }
                val attrs = LinkedHashMap<String, String>()
                val rawDynStatus = e.optString("dynamicStatus").trim().ifEmpty { e.optString("status").trim() }
                val mappedStatus = when (rawDynStatus.lowercase()) {
                    "dead", "deceased" -> "死亡"
                    "missing" -> "失踪"
                    "sealed" -> "封印"
                    "active", "" -> "在世"
                    else -> rawDynStatus
                }
                attrs["status"] = mappedStatus
                e.optString("faction").trim().takeIf { it.isNotEmpty() }?.let { attrs["faction"] = it }
                e.optString("powerTier").trim().takeIf { it.isNotEmpty() }?.let { attrs["level"] = it }
                result += LedgerEntity(
                    bookId = bookId,
                    entityId = "character:$name",
                    type = LedgerEntityType.CHARACTER,
                    name = name,
                    aliases = aliases,
                    attrs = attrs,
                    createdChapter = 1
                )
            }
        }

        // 2. StoryState -> threads & items (reads authentic StoryState groups `threads`/`entities`/`events` + legacy `facts` fallback)
        val state = bookJson.optJSONObject("storyState")
        val recordGroups = listOf(
            "threads" to state?.optJSONArray("threads"),
            "entities" to state?.optJSONArray("entities"),
            "events" to state?.optJSONArray("events"),
            "facts" to state?.optJSONArray("facts")
        )
        for ((groupKey, arr) in recordGroups) {
            if (arr == null) continue
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                if (f.optBoolean("stale", false)) continue
                val name = f.optString("name", f.optString("title")).trim()
                if (name.isEmpty()) continue
                val kind = f.optString("kind").trim().lowercase().ifEmpty {
                    if (groupKey == "threads") "thread" else ""
                }
                val statusRaw = f.optString("status").trim()
                val isClosed = statusRaw.contains("已回收") || statusRaw.contains("已解决")
                val chapterNum = if (f.has("sourceChapterIndex")) {
                    (f.optInt("sourceChapterIndex", 0) + 1).coerceAtLeast(1)
                } else {
                    f.optInt("sourceChapter", 1).coerceAtLeast(1)
                }
                val details = f.optString("details").trim()
                val payoff = f.optString("payoff").trim()
                val combinedDetail = listOf(details, payoff).filter { it.isNotEmpty() }.joinToString("｜")

                if (kind == "thread" || kind.contains("foreshadow") || kind.contains("伏笔") || kind.contains("线索") || kind.contains("悬念") || payoff.isNotEmpty()) {
                    result += LedgerEntity(
                        bookId = bookId,
                        entityId = "thread:$name",
                        type = LedgerEntityType.THREAD,
                        name = name,
                        attrs = mapOf(
                            "detail" to combinedDetail,
                            "status" to if (isClosed) "已回收" else "未回收"
                        ),
                        createdChapter = chapterNum
                    )
                } else if (kind == "item") {
                    val attrs = LinkedHashMap<String, String>()
                    f.optString("location").trim().takeIf { it.isNotEmpty() }?.let { attrs["holder"] = it }
                    statusRaw.takeIf { it.isNotEmpty() }?.let { attrs["status"] = it }
                    result += LedgerEntity(
                        bookId = bookId,
                        entityId = "item:$name",
                        type = LedgerEntityType.ITEM,
                        name = name,
                        attrs = attrs,
                        createdChapter = chapterNum
                    )
                }
            }
        }

        return result.distinctBy { it.entityId }
    }
}
