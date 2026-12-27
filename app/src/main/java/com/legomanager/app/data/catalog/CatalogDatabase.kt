package com.legomanager.app.data.catalog

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.legomanager.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

class CatalogDatabase private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val prepareMutex = Mutex()

    @Volatile
    private var database: SQLiteDatabase? = null

    suspend fun ensurePrepared() = withContext(Dispatchers.IO) {
        prepareMutex.withLock {
            val dbFile = File(appContext.filesDir, DB_NAME)
            val storedVersion = prefs.getInt(KEY_VERSION_CODE, -1)
            val storedSchema = prefs.getInt(KEY_SCHEMA_VERSION, -1)
            val needsExtraction = !dbFile.exists() ||
                dbFile.length() == 0L ||
                storedVersion != BuildConfig.VERSION_CODE ||
                storedSchema != CATALOG_SCHEMA_VERSION

            if (needsExtraction) {
                database?.close()
                database = null
                extractCatalog(dbFile)
                prefs.edit()
                    .putInt(KEY_VERSION_CODE, BuildConfig.VERSION_CODE)
                    .putInt(KEY_SCHEMA_VERSION, CATALOG_SCHEMA_VERSION)
                    .commit()
            }

            if (database == null || database?.isOpen != true) {
                database = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY,
                )
            }
        }
    }

    private fun extractCatalog(dbFile: File) {
        val parent = dbFile.parentFile ?: throw IOException("No parent directory for $dbFile")
        val tempFile = File(parent, "$DB_NAME.tmp")
        try {
            appContext.assets.open(ASSET_NAME).use { assetStream ->
                GZIPInputStream(assetStream).use { gzipStream ->
                    FileOutputStream(tempFile).use { out ->
                        gzipStream.copyTo(out, DEFAULT_BUFFER_SIZE)
                    }
                }
            }
            if (tempFile.length() == 0L) {
                throw IOException("Extracted catalog is empty")
            }
            if (dbFile.exists() && !dbFile.delete()) {
                throw IOException("Could not replace existing catalog at $dbFile")
            }
            if (!tempFile.renameTo(dbFile)) {
                throw IOException("Could not move extracted catalog to $dbFile")
            }
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    private fun requireDatabase(): SQLiteDatabase =
        database?.takeIf { it.isOpen } ?: throw IllegalStateException("Catalog is not prepared")

    suspend fun searchSets(query: String, limit: Int = 200): List<SetSummary> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            val db = requireDatabase()
            val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
            val whereClause = tokens.joinToString(" AND ") {
                "(set_num COLLATE NOCASE LIKE ? ESCAPE '!' OR name COLLATE NOCASE LIKE ? ESCAPE '!')"
            }
            val args = buildList {
                tokens.forEach { token ->
                    val pattern = "%${escapeLike(token)}%"
                    add(pattern)
                    add(pattern)
                }
                add(trimmed)
                add("${escapeLike(trimmed)}%")
                add(limit.coerceIn(1, MAX_SEARCH_LIMIT).toString())
            }
            val sql = """
                SELECT set_num, name, year, theme_name, num_parts, img_url
                FROM sets
                WHERE $whereClause
                ORDER BY
                  CASE
                    WHEN set_num COLLATE NOCASE = ? THEN 0
                    WHEN set_num COLLATE NOCASE LIKE ? ESCAPE '!' THEN 1
                    ELSE 2
                  END,
                  year DESC,
                  name COLLATE NOCASE
                LIMIT ?
            """.trimIndent()

            db.rawQuery(sql, args.toTypedArray()).use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        add(cursor.toSetSummary())
                    }
                }
            }
        }

    suspend fun getSet(setNum: String): SetSummary? = withContext(Dispatchers.IO) {
        val db = requireDatabase()
        val sql = """
            SELECT set_num, name, year, theme_name, num_parts, img_url
            FROM sets
            WHERE set_num = ?
            LIMIT 1
        """.trimIndent()
        db.rawQuery(sql, arrayOf(setNum)).use { cursor ->
            if (cursor.moveToFirst()) cursor.toSetSummary() else null
        }
    }

    suspend fun getThemeCategories(): List<ThemeCategory> = withContext(Dispatchers.IO) {
        val db = requireDatabase()
        val sql = """
            SELECT s.theme_id,
                   COALESCE(t.name, CAST(s.theme_id AS TEXT)) AS theme_name,
                   COALESCE(t.full_name, COALESCE(t.name, CAST(s.theme_id AS TEXT))) AS full_name,
                   MIN(s.year),
                   MAX(s.year),
                   COUNT(*)
            FROM sets s
            LEFT JOIN themes t ON t.id = s.theme_id
            GROUP BY s.theme_id
            HAVING COUNT(*) > 0
            ORDER BY
              CASE WHEN MIN(s.year) IS NULL THEN 1 ELSE 0 END,
              MIN(s.year),
              theme_name COLLATE NOCASE
        """.trimIndent()
        db.rawQuery(sql, emptyArray()).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        ThemeCategory(
                            themeId = cursor.getInt(0),
                            name = cursor.getString(1),
                            fullName = cursor.getString(2),
                            firstYear = cursor.getIntOrNull(3),
                            lastYear = cursor.getIntOrNull(4),
                            setCount = cursor.getInt(5),
                        )
                    )
                }
            }
        }
    }

    suspend fun getThemeSets(themeId: Int): List<SetSummary> = withContext(Dispatchers.IO) {
        val db = requireDatabase()
        val sql = """
            SELECT set_num, name, year, theme_name, num_parts, img_url
            FROM sets
            WHERE theme_id = ?
            ORDER BY
              CASE WHEN year IS NULL THEN 1 ELSE 0 END,
              year,
              name COLLATE NOCASE,
              set_num COLLATE NOCASE
        """.trimIndent()
        db.rawQuery(sql, arrayOf(themeId.toString())).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.toSetSummary())
                }
            }
        }
    }

    suspend fun getPartInfo(partNum: String, colorId: Int): CatalogPart? = withContext(Dispatchers.IO) {
        val db = requireDatabase()
        val sql = """
            SELECT COALESCE(p.name, q.part_num) AS part_name,
                   COALESCE(c.name, '?') AS color_name,
                   COALESCE(c.rgb, '808080') AS rgb,
                   COALESCE(c.is_trans, 0) AS is_trans,
                   pc.img_url,
                   pc.element_ids
            FROM (SELECT ? AS part_num, CAST(? AS INTEGER) AS color_id) q
            LEFT JOIN parts p ON p.part_num = q.part_num
            LEFT JOIN colors c ON c.id = q.color_id
            LEFT JOIN part_colors pc
              ON pc.part_num = q.part_num AND pc.color_id = q.color_id
        """.trimIndent()
        db.rawQuery(sql, arrayOf(partNum, colorId.toString())).use { cursor ->
            if (!cursor.moveToFirst()) return@withContext null
            CatalogPart(
                partNum = partNum,
                partName = cursor.getString(0),
                colorId = colorId,
                colorName = cursor.getString(1),
                rgb = cursor.getString(2),
                isTrans = cursor.getInt(3) != 0,
                quantity = 0,
                imgUrl = cursor.getStringOrNull(4),
                elementIds = cursor.getStringOrNull(5),
            )
        }
    }

    suspend fun getExternalMappings(
        table: String,
        idColumn: String,
        idValue: String,
    ): Map<String, List<String>> = withContext(Dispatchers.IO) {
        require(table in EXTERNAL_MAPPING_TABLES) { "Unknown mapping table: $table" }
        val db = requireDatabase()
        val sql = "SELECT system, external_id FROM $table WHERE $idColumn = ? ORDER BY system, external_id"
        db.rawQuery(sql, arrayOf(idValue)).use { cursor ->
            val result = linkedMapOf<String, MutableList<String>>()
            while (cursor.moveToNext()) {
                val system = cursor.getString(0)
                val externalId = cursor.getString(1)
                result.getOrPut(system) { mutableListOf() }.add(externalId)
            }
            result.mapValues { it.value.toList() }
        }
    }

    suspend fun findSetsContainingPart(
        partNum: String,
        colorId: Int?,
        themeIds: List<Int>? = null,
        setNums: List<String>? = null,
        limit: Int = 200,
    ): PartSearchResult = withContext(Dispatchers.IO) {
        if (themeIds != null && themeIds.isEmpty()) return@withContext PartSearchResult(0, emptyList())
        if (setNums != null && setNums.isEmpty()) return@withContext PartSearchResult(0, emptyList())
        val db = requireDatabase()
        val conditions = mutableListOf("sp.part_num = ?")
        val filterArgs = mutableListOf(partNum)
        if (colorId != null) {
            conditions += "sp.color_id = ?"
            filterArgs += colorId.toString()
        }
        if (themeIds != null) {
            conditions += "s.theme_id IN (${themeIds.joinToString(",") { "?" }})"
            filterArgs += themeIds.map { it.toString() }
        }
        if (setNums != null) {
            conditions += "sp.set_num IN (${setNums.joinToString(",") { "?" }})"
            filterArgs += setNums
        }
        val where = conditions.joinToString(" AND ")
        val countSql = """
            SELECT COUNT(DISTINCT sp.set_num)
            FROM set_parts sp
            JOIN sets s ON s.set_num = sp.set_num
            WHERE $where
        """.trimIndent()
        val totalCount = db.rawQuery(countSql, filterArgs.toTypedArray()).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        val listSql = """
            SELECT DISTINCT s.set_num, s.name, s.year, s.theme_name, s.num_parts, s.img_url
            FROM set_parts sp
            JOIN sets s ON s.set_num = sp.set_num
            WHERE $where
            ORDER BY
              CASE WHEN s.year IS NULL THEN 1 ELSE 0 END,
              s.year DESC,
              s.name COLLATE NOCASE,
              s.set_num COLLATE NOCASE
            LIMIT ?
        """.trimIndent()
        val sets = db.rawQuery(
            listSql,
            (filterArgs + limit.coerceIn(1, 1000).toString()).toTypedArray(),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.toSetSummary())
                }
            }
        }
        PartSearchResult(totalCount = totalCount, sets = sets)
    }

    suspend fun getSetMinifigs(setNum: String): List<SetMinifigEntry> = withContext(Dispatchers.IO) {
        val db = requireDatabase()
        val sql = """
            SELECT sm.fig_num,
                   COALESCE(m.name, sm.fig_num) AS fig_name,
                   sm.quantity,
                   m.img_url
            FROM set_minifigs sm
            LEFT JOIN minifigs m ON m.fig_num = sm.fig_num
            WHERE sm.set_num = ?
            ORDER BY fig_name COLLATE NOCASE, sm.fig_num
        """.trimIndent()
        db.rawQuery(sql, arrayOf(setNum)).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        SetMinifigEntry(
                            figNum = cursor.getString(0),
                            name = cursor.getString(1),
                            quantity = cursor.getInt(2),
                            imgUrl = cursor.getStringOrNull(3),
                        ),
                    )
                }
            }
        }
    }

    suspend fun getCatalogMeta(): Map<String, String> = withContext(Dispatchers.IO) {
        val db = requireDatabase()
        val result = linkedMapOf<String, String>()
        db.rawQuery("SELECT key, value FROM meta ORDER BY key", emptyArray()).use { cursor ->
            while (cursor.moveToNext()) {
                result[cursor.getString(0)] = cursor.getString(1)
            }
        }
        result
    }

    suspend fun getSetParts(setNum: String): List<CatalogPart> = withContext(Dispatchers.IO) {
        val db = requireDatabase()
        val sql = """
            SELECT sp.part_num,
                   COALESCE(p.name, sp.part_num) AS part_name,
                   sp.color_id,
                   COALESCE(c.name, '?') AS color_name,
                   COALESCE(c.rgb, '808080') AS rgb,
                   COALESCE(c.is_trans, 0) AS is_trans,
                   sp.quantity,
                   pc.img_url,
                   pc.element_ids
            FROM set_parts sp
            LEFT JOIN parts p ON p.part_num = sp.part_num
            LEFT JOIN colors c ON c.id = sp.color_id
            LEFT JOIN part_colors pc
              ON pc.part_num = sp.part_num AND pc.color_id = sp.color_id
            WHERE sp.set_num = ?
            ORDER BY part_name COLLATE NOCASE, color_name COLLATE NOCASE
        """.trimIndent()
        db.rawQuery(sql, arrayOf(setNum)).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        CatalogPart(
                            partNum = cursor.getString(0),
                            partName = cursor.getString(1),
                            colorId = cursor.getInt(2),
                            colorName = cursor.getString(3),
                            rgb = cursor.getString(4),
                            isTrans = cursor.getInt(5) != 0,
                            quantity = cursor.getInt(6),
                            imgUrl = cursor.getStringOrNull(7),
                            elementIds = cursor.getStringOrNull(8),
                        )
                    )
                }
            }
        }
    }

    private fun Cursor.toSetSummary(): SetSummary = SetSummary(
        setNum = getString(0),
        name = getString(1),
        year = getIntOrNull(2),
        themeName = getStringOrNull(3),
        numParts = getIntOrNull(4),
        imgUrl = getStringOrNull(5),
    )

    private fun Cursor.getStringOrNull(index: Int): String? =
        if (isNull(index)) null else getString(index)

    private fun Cursor.getIntOrNull(index: Int): Int? =
        if (isNull(index)) null else getInt(index)

    companion object {
        const val ASSET_NAME = "catalog.db.gz.bin"
        const val DB_NAME = "catalog.db"
        const val CATALOG_SCHEMA_VERSION = 3

        private val EXTERNAL_MAPPING_TABLES = setOf(
            "part_mappings",
            "color_mappings",
            "set_mappings",
        )

        private const val PREFS_NAME = "catalog"
        private const val KEY_VERSION_CODE = "catalog_version_code"
        private const val KEY_SCHEMA_VERSION = "catalog_schema_version"
        private const val MAX_SEARCH_LIMIT = 500

        @Volatile
        private var instance: CatalogDatabase? = null

        fun getInstance(context: Context): CatalogDatabase =
            instance ?: synchronized(this) {
                instance ?: CatalogDatabase(context).also { instance = it }
            }

        private fun escapeLike(value: String): String = buildString {
            for (character in value) {
                when (character) {
                    '!' -> append("!!")
                    '%' -> append("!%")
                    '_' -> append("!_")
                    else -> append(character)
                }
            }
        }
    }
}
