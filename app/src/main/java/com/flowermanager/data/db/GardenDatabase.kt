package com.flowermanager.data.db

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.flowermanager.domain.CareLog
import com.flowermanager.domain.Fertilizer
import com.flowermanager.domain.GardenConstants
import com.flowermanager.domain.GardenSettings
import com.flowermanager.domain.Photo
import com.flowermanager.domain.Plant
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

data class TableCounts(
    val plants: Int,
    val careLogs: Int,
    val photos: Int,
    val fertilizers: Int,
)

data class PhotoInsertInput(
    val filePath: String,
    val caption: String,
    val stage: String,
    val takenAt: String?,
    val createdAt: String,
)

/**
 * Canonical 5-table SQLite database matching the cross-platform backup format
 * (`flower_manager.db`). Uses DELETE journal mode behind a read-write lock so the
 * database file is always self-contained and supports atomic backup snapshots and
 * live hot-swap restores with zero schema-hash friction.
 */
class GardenDatabase(
    val dbFile: File,
) {
    private val lock = ReentrantReadWriteLock()
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var db: SQLiteDatabase? = null

    init {
        openAndInit()
    }

    private fun openAndInit() {
        lock.write {
            dbFile.parentFile?.mkdirs()
            val opened = openSqlite(dbFile)
            ensureSchema(opened)
            db = opened
        }
    }

    private fun requireDb(): SQLiteDatabase =
        db ?: throw IllegalStateException("GardenDatabase is closed")

    fun close() {
        lock.write {
            db?.close()
            db = null
        }
    }

    fun listPlants(): List<Plant> = lock.read {
        val result = mutableListOf<Plant>()
        requireDb().rawQuery("SELECT $PLANT_COLUMNS FROM plants ORDER BY createdAt DESC", null).use { c ->
            while (c.moveToNext()) result += c.toPlant()
        }
        result
    }

    fun getPlant(id: Long): Plant? = lock.read {
        getPlantLocked(requireDb(), id)
    }

    private fun getPlantLocked(database: SQLiteDatabase, id: Long): Plant? {
        database.rawQuery("SELECT $PLANT_COLUMNS FROM plants WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) c.toPlant() else null
        }
    }

    fun createPlant(plant: Plant): Plant = lock.write {
        val database = requireDb()
        val cv = ContentValues().apply {
            put("name", plant.name)
            put("species", plant.species)
            putNullableString("purchaseDate", plant.purchaseDate)
            put("healthStatus", plant.healthStatus)
            putNullableString("nextWaterDate", plant.nextWaterDate)
            putNullableString("nextFertilizeDate", plant.nextFertilizeDate)
            put("source", plant.source)
            put("initialState", plant.initialState)
            put("location", plant.location)
            put("notes", plant.notes)
            putNullableLong("coverPhotoId", plant.coverPhotoId)
            put("createdAt", plant.createdAt)
            put("updatedAt", plant.updatedAt)
        }
        val id = database.insertOrThrow("plants", null, cv)
        getPlantLocked(database, id) ?: throw IllegalStateException("Failed to load inserted plant $id")
    }

    fun updatePlant(id: Long, plant: Plant): Plant? = lock.write {
        val database = requireDb()
        val cv = ContentValues().apply {
            put("name", plant.name)
            put("species", plant.species)
            putNullableString("purchaseDate", plant.purchaseDate)
            put("healthStatus", plant.healthStatus)
            putNullableString("nextWaterDate", plant.nextWaterDate)
            putNullableString("nextFertilizeDate", plant.nextFertilizeDate)
            put("source", plant.source)
            put("initialState", plant.initialState)
            put("location", plant.location)
            put("notes", plant.notes)
            putNullableLong("coverPhotoId", plant.coverPhotoId)
            put("updatedAt", plant.updatedAt)
        }
        val affected = database.update("plants", cv, "id = ?", arrayOf(id.toString()))
        if (affected == 0) null else getPlantLocked(database, id)
    }

    fun deletePlant(id: Long): List<String> = lock.write {
        val database = requireDb()
        val photoPaths = mutableListOf<String>()
        database.beginTransaction()
        try {
            database.rawQuery("SELECT filePath FROM photos WHERE plantId = ?", arrayOf(id.toString())).use { c ->
                while (c.moveToNext()) {
                    if (!c.isNull(0)) photoPaths += c.getString(0)
                }
            }
            database.delete("care_logs", "plantId = ?", arrayOf(id.toString()))
            database.delete("photos", "plantId = ?", arrayOf(id.toString()))
            database.delete("plants", "id = ?", arrayOf(id.toString()))
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
        photoPaths
    }

    fun deleteAllPlants(): List<String> = lock.write {
        val database = requireDb()
        val photoPaths = mutableListOf<String>()
        database.beginTransaction()
        try {
            database.rawQuery("SELECT filePath FROM photos", null).use { c ->
                while (c.moveToNext()) {
                    if (!c.isNull(0)) photoPaths += c.getString(0)
                }
            }
            database.delete("care_logs", null, null)
            database.delete("photos", null, null)
            database.delete("plants", null, null)
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
        photoPaths
    }

    fun listCareLogs(): List<CareLog> = lock.read {
        val result = mutableListOf<CareLog>()
        requireDb().rawQuery("SELECT $CARE_LOG_COLUMNS FROM care_logs ORDER BY createdAt DESC", null).use { c ->
            while (c.moveToNext()) result += c.toCareLog(json)
        }
        result
    }

    fun createCareLogs(
        plantIds: List<Long>,
        careType: String,
        date: String,
        notes: String,
        fertilizerTypes: List<String>,
        createdAt: String,
        nextReminderDate: String,
        nowIso: String,
    ): List<CareLog> = lock.write {
        val database = requireDb()
        val reminderColumn = if (careType == GardenConstants.CARE_FERTILIZE) {
            "nextFertilizeDate"
        } else {
            "nextWaterDate"
        }
        val cleanedFertTypes = if (careType == GardenConstants.CARE_FERTILIZE) {
            fertilizerTypes.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        } else {
            emptyList()
        }
        val storedFertType = encodeFertilizerTypes(json, cleanedFertTypes)
        val inserted = mutableListOf<CareLog>()

        database.beginTransaction()
        try {
            for (plantId in plantIds) {
                val cv = ContentValues().apply {
                    put("plantId", plantId)
                    put("type", careType)
                    put("date", date)
                    put("notes", notes)
                    put("fertilizerType", storedFertType)
                    put("createdAt", createdAt)
                }
                val id = database.insertOrThrow("care_logs", null, cv)
                inserted += CareLog(
                    id = id,
                    plantId = plantId,
                    type = careType,
                    date = date,
                    notes = notes,
                    fertilizerTypes = cleanedFertTypes,
                    createdAt = createdAt,
                )
                val plantUpdate = ContentValues().apply {
                    put(reminderColumn, nextReminderDate)
                    put("updatedAt", nowIso)
                }
                database.update("plants", plantUpdate, "id = ?", arrayOf(plantId.toString()))
            }
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
        inserted
    }

    fun deleteCareLog(id: Long) = lock.write {
        requireDb().delete("care_logs", "id = ?", arrayOf(id.toString()))
    }

    fun listPhotos(): List<Photo> = lock.read {
        val result = mutableListOf<Photo>()
        requireDb().rawQuery("SELECT $PHOTO_COLUMNS FROM photos ORDER BY takenAt DESC", null).use { c ->
            while (c.moveToNext()) result += c.toPhoto()
        }
        result
    }

    fun createPhotos(plantId: Long, inputs: List<PhotoInsertInput>): List<Photo> = lock.write {
        val database = requireDb()
        val result = mutableListOf<Photo>()
        database.beginTransaction()
        try {
            for (input in inputs) {
                val cv = ContentValues().apply {
                    put("plantId", plantId)
                    put("filePath", input.filePath)
                    put("caption", input.caption)
                    put("stage", input.stage)
                    putNullableString("takenAt", input.takenAt)
                    put("createdAt", input.createdAt)
                }
                val id = database.insertOrThrow("photos", null, cv)
                result += Photo(
                    id = id,
                    plantId = plantId,
                    filePath = input.filePath,
                    caption = input.caption,
                    stage = input.stage,
                    takenAt = input.takenAt,
                    createdAt = input.createdAt,
                )
            }
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
        result
    }

    fun deletePhoto(id: Long): String? = lock.write {
        val database = requireDb()
        var filePath: String? = null
        database.beginTransaction()
        try {
            database.rawQuery("SELECT filePath FROM photos WHERE id = ?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst() && !c.isNull(0)) {
                    filePath = c.getString(0)
                }
            }
            if (filePath != null) {
                val clearCover = ContentValues().apply { putNull("coverPhotoId") }
                database.update("plants", clearCover, "coverPhotoId = ?", arrayOf(id.toString()))
                database.delete("photos", "id = ?", arrayOf(id.toString()))
            }
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
        filePath
    }

    fun listFertilizers(): List<Fertilizer> = lock.read {
        val result = mutableListOf<Fertilizer>()
        requireDb().rawQuery("SELECT $FERTILIZER_COLUMNS FROM fertilizers ORDER BY createdAt DESC", null).use { c ->
            while (c.moveToNext()) result += c.toFertilizer(json)
        }
        result
    }

    fun getFertilizer(id: Long): Fertilizer? = lock.read {
        getFertilizerLocked(requireDb(), id)
    }

    private fun getFertilizerLocked(database: SQLiteDatabase, id: Long): Fertilizer? {
        database.rawQuery("SELECT $FERTILIZER_COLUMNS FROM fertilizers WHERE id = ?", arrayOf(id.toString())).use { c ->
            return if (c.moveToFirst()) c.toFertilizer(json) else null
        }
    }

    fun createFertilizer(
        name: String,
        photoPath: String?,
        tags: List<String>,
        dilutionRatio: String,
        notes: String,
        createdAt: String,
    ): Fertilizer = lock.write {
        val database = requireDb()
        val encodedTags = json.encodeToString(tags)
        val cv = ContentValues().apply {
            put("name", name)
            putNullableString("photoPath", photoPath)
            put("tags", encodedTags)
            put("dilutionRatio", dilutionRatio)
            put("notes", notes)
            put("createdAt", createdAt)
        }
        val id = database.insertOrThrow("fertilizers", null, cv)
        Fertilizer(
            id = id,
            name = name,
            photoPath = photoPath,
            tags = tags,
            dilutionRatio = dilutionRatio,
            notes = notes,
            createdAt = createdAt,
        )
    }

    fun updateFertilizer(
        id: Long,
        name: String,
        photoPath: String?,
        tags: List<String>,
        dilutionRatio: String,
        notes: String,
    ): Fertilizer? = lock.write {
        val database = requireDb()
        val encodedTags = json.encodeToString(tags)
        var updated: Fertilizer? = null
        database.beginTransaction()
        try {
            val current = getFertilizerLocked(database, id)
            if (current != null) {
                val cv = ContentValues().apply {
                    put("name", name)
                    putNullableString("photoPath", photoPath)
                    put("tags", encodedTags)
                    put("dilutionRatio", dilutionRatio)
                    put("notes", notes)
                }
                database.update("fertilizers", cv, "id = ?", arrayOf(id.toString()))
                if (current.name != name) {
                    val toUpdate = mutableListOf<Pair<Long, String>>()
                    database.rawQuery(
                        "SELECT id, fertilizerType FROM care_logs WHERE type = ? AND fertilizerType IS NOT NULL AND fertilizerType != ''",
                        arrayOf(GardenConstants.CARE_FERTILIZE),
                    ).use { c ->
                        while (c.moveToNext()) {
                            val logId = c.getLong(0)
                            val types = decodeFertilizerTypes(json, c.optString(1))
                            if (current.name in types) {
                                val replaced = types.map { if (it == current.name) name else it }.distinct()
                                toUpdate += logId to encodeFertilizerTypes(json, replaced)
                            }
                        }
                    }
                    for ((logId, encoded) in toUpdate) {
                        val logUpdate = ContentValues().apply { put("fertilizerType", encoded) }
                        database.update("care_logs", logUpdate, "id = ?", arrayOf(logId.toString()))
                    }
                }
                updated = current.copy(
                    name = name,
                    photoPath = photoPath,
                    tags = tags,
                    dilutionRatio = dilutionRatio,
                    notes = notes,
                )
            }
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
        updated
    }

    fun deleteFertilizer(id: Long): String? = lock.write {
        val database = requireDb()
        var photoPath: String? = null
        database.beginTransaction()
        try {
            database.rawQuery("SELECT photoPath FROM fertilizers WHERE id = ?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst() && !c.isNull(0)) {
                    photoPath = c.getString(0)
                }
            }
            database.delete("fertilizers", "id = ?", arrayOf(id.toString()))
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
        photoPath
    }

    fun getSettings(): GardenSettings = lock.read {
        var stages = GardenConstants.DEFAULT_PHOTO_STAGES
        requireDb().rawQuery("SELECT value FROM settings WHERE key = ?", arrayOf("photoStages")).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) {
                val decoded = runCatching { json.decodeFromString<List<String>>(c.getString(0)) }.getOrNull()
                if (!decoded.isNullOrEmpty()) {
                    stages = decoded
                }
            }
        }
        GardenSettings(photoStages = stages)
    }

    fun updatePhotoStages(stages: List<String>): GardenSettings = lock.write {
        require(stages.isNotEmpty()) { "至少保留一个照片阶段标签" }
        val encoded = json.encodeToString(stages)
        val cv = ContentValues().apply {
            put("key", "photoStages")
            put("value", encoded)
        }
        requireDb().insertWithOnConflict("settings", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        GardenSettings(photoStages = stages)
    }

    fun counts(): TableCounts = lock.read {
        val database = requireDb()
        TableCounts(
            plants = countRows(database, "plants"),
            careLogs = countRows(database, "care_logs"),
            photos = countRows(database, "photos"),
            fertilizers = countRows(database, "fertilizers"),
        )
    }

    /**
     * Produces a consistent standalone copy of `flower_manager.db` for backup archiving.
     * Acquires the exclusive write lock, flushes any pending journal state, and copies
     * the database bytes cleanly (works across Android API 26–35 and Robolectric).
     */
    fun snapshotTo(destFile: File) {
        lock.write {
            val database = requireDb()
            // Ensure any journal/WAL state is flushed before copying
            runCatching {
                database.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            }
            destFile.parentFile?.mkdirs()
            if (destFile.exists()) destFile.delete()
            dbFile.copyTo(destFile, overwrite = true)
            validateDatabaseFile(destFile)
        }
    }

    /**
     * Closes the active database under an exclusive lock, executes [swapBlock] to replace
     * underlying DB and media files atomically, and reopens + validates the database.
     */
    fun replace(swapBlock: () -> Unit) {
        lock.write {
            db?.close()
            db = null
            try {
                swapBlock()
            } catch (t: Throwable) {
                runCatching {
                    val reopened = openSqlite(dbFile)
                    ensureSchema(reopened)
                    db = reopened
                }
                throw t
            }
            val opened = openSqlite(dbFile)
            try {
                ensureSchema(opened)
            } catch (t: Throwable) {
                opened.close()
                throw t
            }
            db = opened
        }
    }

    companion object {
        private const val PLANT_COLUMNS =
            "id, name, species, purchaseDate, healthStatus, nextWaterDate, " +
                "nextFertilizeDate, source, initialState, location, notes, coverPhotoId, createdAt, updatedAt"
        private const val CARE_LOG_COLUMNS = "id, plantId, type, date, notes, fertilizerType, createdAt"
        private const val PHOTO_COLUMNS = "id, plantId, filePath, caption, stage, takenAt, createdAt"
        private const val FERTILIZER_COLUMNS = "id, name, photoPath, tags, dilutionRatio, notes, createdAt"

        private val REQUIRED_TABLES = listOf("plants", "care_logs", "photos", "fertilizers", "settings")

        private fun openSqlite(file: File): SQLiteDatabase {
            val database = SQLiteDatabase.openOrCreateDatabase(file, null)
            database.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
            database.rawQuery("PRAGMA busy_timeout=5000", null).use { it.moveToFirst() }
            return database
        }

        private fun ensureSchema(database: SQLiteDatabase) {
            val statements = listOf(
                """
                CREATE TABLE IF NOT EXISTS plants (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    species TEXT,
                    purchaseDate TEXT,
                    healthStatus TEXT,
                    nextWaterDate TEXT,
                    nextFertilizeDate TEXT,
                    source TEXT,
                    initialState TEXT,
                    location TEXT,
                    notes TEXT,
                    coverPhotoId INTEGER,
                    createdAt TEXT,
                    updatedAt TEXT
                )
                """.trimIndent(),
                """
                CREATE TABLE IF NOT EXISTS care_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    plantId INTEGER NOT NULL,
                    type TEXT NOT NULL,
                    date TEXT NOT NULL,
                    notes TEXT,
                    fertilizerType TEXT,
                    createdAt TEXT
                )
                """.trimIndent(),
                """
                CREATE TABLE IF NOT EXISTS photos (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    plantId INTEGER NOT NULL,
                    filePath TEXT NOT NULL,
                    caption TEXT,
                    stage TEXT,
                    takenAt TEXT,
                    createdAt TEXT
                )
                """.trimIndent(),
                """
                CREATE TABLE IF NOT EXISTS fertilizers (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    photoPath TEXT,
                    tags TEXT,
                    dilutionRatio TEXT,
                    notes TEXT,
                    createdAt TEXT
                )
                """.trimIndent(),
                """
                CREATE TABLE IF NOT EXISTS settings (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                )
                """.trimIndent(),
            )
            statements.forEach(database::execSQL)

            if (!hasColumn(database, "plants", "coverPhotoId")) {
                throw IOException("数据库结构不兼容：缺少 plants.coverPhotoId 字段")
            }
            if (!hasColumn(database, "fertilizers", "tags")) {
                database.execSQL("ALTER TABLE fertilizers ADD COLUMN tags TEXT")
            }
            if (!hasColumn(database, "fertilizers", "dilutionRatio")) {
                database.execSQL("ALTER TABLE fertilizers ADD COLUMN dilutionRatio TEXT")
            }
            if (!hasColumn(database, "fertilizers", "notes")) {
                database.execSQL("ALTER TABLE fertilizers ADD COLUMN notes TEXT")
            }
        }

        fun validateDatabaseFile(file: File) {
            if (!file.exists() || file.length() == 0L) {
                throw IOException("备份数据库文件为空或不存在")
            }
            val database = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
            try {
                database.rawQuery("PRAGMA integrity_check", null).use { c ->
                    val status = if (c.moveToFirst()) c.getString(0) else ""
                    if (!status.equals("ok", ignoreCase = true)) {
                        throw IOException("SQLite 完整性校验失败: $status")
                    }
                }
                for (table in REQUIRED_TABLES) {
                    database.rawQuery(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                        arrayOf(table),
                    ).use { c ->
                        if (!c.moveToFirst()) {
                            throw IOException("备份数据库缺少必要数据表: $table")
                        }
                    }
                }
                if (!hasColumn(database, "plants", "coverPhotoId")) {
                    throw IOException("备份数据库结构已过时：缺少 plants.coverPhotoId")
                }
            } finally {
                database.close()
            }
        }

        private fun hasColumn(database: SQLiteDatabase, table: String, column: String): Boolean {
            database.rawQuery("PRAGMA table_info($table)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                while (c.moveToNext()) {
                    if (nameIdx >= 0 && c.getString(nameIdx) == column) return true
                }
            }
            return false
        }

        private fun countRows(database: SQLiteDatabase, table: String): Int {
            database.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
                return if (c.moveToFirst()) c.getInt(0) else 0
            }
        }

        private fun ContentValues.putNullableString(key: String, value: String?) {
            if (value == null) putNull(key) else put(key, value)
        }

        private fun ContentValues.putNullableLong(key: String, value: Long?) {
            if (value == null) putNull(key) else put(key, value)
        }

        private fun Cursor.optString(index: Int): String = if (isNull(index)) "" else getString(index)
        private fun Cursor.nullableString(index: Int): String? = if (isNull(index)) null else getString(index)
        private fun Cursor.nullableLong(index: Int): Long? = if (isNull(index)) null else getLong(index)

        private fun Cursor.toPlant(): Plant = Plant(
            id = getLong(0),
            name = optString(1),
            species = optString(2),
            purchaseDate = nullableString(3),
            healthStatus = optString(4).ifBlank { GardenConstants.HEALTH_HEALTHY },
            nextWaterDate = nullableString(5),
            nextFertilizeDate = nullableString(6),
            source = optString(7),
            initialState = optString(8),
            location = optString(9),
            notes = optString(10),
            coverPhotoId = nullableLong(11),
            createdAt = optString(12),
            updatedAt = optString(13),
        )

        private fun encodeFertilizerTypes(json: Json, types: List<String>): String {
            val cleaned = types.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            return if (cleaned.isEmpty()) "" else json.encodeToString(cleaned)
        }

        private fun decodeFertilizerTypes(json: Json, raw: String): List<String> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            if (trimmed.startsWith("[")) {
                val decoded = runCatching { json.decodeFromString<List<String>>(trimmed) }.getOrNull()
                if (decoded != null) {
                    return decoded.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                }
            }
            return listOf(trimmed)
        }

        private fun Cursor.toCareLog(json: Json): CareLog = CareLog(
            id = getLong(0),
            plantId = getLong(1),
            type = optString(2),
            date = optString(3),
            notes = optString(4),
            fertilizerTypes = decodeFertilizerTypes(json, optString(5)),
            createdAt = optString(6),
        )

        private fun Cursor.toPhoto(): Photo = Photo(
            id = getLong(0),
            plantId = getLong(1),
            filePath = optString(2),
            caption = optString(3),
            stage = optString(4),
            takenAt = nullableString(5),
            createdAt = optString(6),
        )

        private fun Cursor.toFertilizer(json: Json): Fertilizer {
            val rawTags = optString(3)
            val parsedTags = if (rawTags.isBlank()) {
                emptyList()
            } else {
                runCatching { json.decodeFromString<List<String>>(rawTags) }
                    .getOrDefault(emptyList())
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
            }
            return Fertilizer(
                id = getLong(0),
                name = optString(1),
                photoPath = nullableString(2),
                tags = parsedTags,
                dilutionRatio = optString(4),
                notes = optString(5),
                createdAt = optString(6),
            )
        }
    }
}
