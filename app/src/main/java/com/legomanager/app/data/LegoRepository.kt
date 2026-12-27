package com.legomanager.app.data

import android.content.Context
import com.legomanager.app.data.backup.ProgressBackup
import com.legomanager.app.data.backup.PROGRESS_BACKUP_VERSION
import com.legomanager.app.data.backup.buildProgressBackup
import com.legomanager.app.data.minifig.MinifigCodeCatalog
import com.legomanager.app.data.minifig.MinifigMatch
import com.legomanager.app.data.catalog.CatalogDatabase
import com.legomanager.app.data.catalog.CatalogPart
import com.legomanager.app.data.catalog.PartSearchResult
import com.legomanager.app.data.catalog.SetMinifigEntry
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.data.catalog.ThemeCategory
import com.legomanager.app.data.progress.CategoryFavoriteEntity
import com.legomanager.app.data.progress.MinifigProgressEntity
import com.legomanager.app.data.progress.PartProgressEntity
import com.legomanager.app.data.progress.ProgressDatabase
import com.legomanager.app.data.progress.TrackedSetEntity
import com.legomanager.app.data.shopping.BrickOwlCartResult
import com.legomanager.app.data.shopping.BrickOwlClient
import com.legomanager.app.data.shopping.ExportResult
import com.legomanager.app.data.shopping.PurchaseExports
import com.legomanager.app.data.shopping.PurchaseLine
import com.legomanager.app.domain.MissingMinifig
import com.legomanager.app.domain.MissingPart
import com.legomanager.app.domain.SetDetail
import com.legomanager.app.domain.SetMinifig
import com.legomanager.app.domain.TrackedSet
import com.legomanager.app.domain.aggregateMissing
import com.legomanager.app.domain.aggregateMissingMinifigs
import com.legomanager.app.domain.applyFoundCounts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

data class ProgressImportResult(
    val trackedSets: Int,
    val partProgress: Int,
    val categoryFavorites: Int,
    val minifigProgress: Int = 0,
)

data class PartLinkTargets(
    val brickLinkQuery: String,
    val brickOwlQuery: String,
)

class LegoRepository(context: Context) {

    private val appContext = context.applicationContext
    private val catalog = CatalogDatabase.getInstance(appContext)
    private val progressDao = ProgressDatabase.getInstance(appContext).progressDao()
    private val minifigCodeCatalog = MinifigCodeCatalog.getInstance(appContext)
    private val catalogPartsCache = ConcurrentHashMap<String, List<CatalogPart>>()
    private val catalogMinifigsCache = ConcurrentHashMap<String, List<SetMinifigEntry>>()

    private val backupJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun prepareCatalog() {
        catalog.ensurePrepared()
    }

    suspend fun searchSets(query: String): List<SetSummary> = catalog.searchSets(query)

    suspend fun getSet(setNum: String): SetSummary? = catalog.getSet(setNum)

    suspend fun getThemeCategories(): List<ThemeCategory> = catalog.getThemeCategories()

    suspend fun getThemeSets(themeId: Int): List<SetSummary> = catalog.getThemeSets(themeId)

    suspend fun getCatalogMeta(): Map<String, String> = catalog.getCatalogMeta()

    suspend fun lookupMinifig(rawCode: String): MinifigMatch? =
        minifigCodeCatalog.lookup(rawCode)

    suspend fun getPartInfo(partNum: String, colorId: Int): CatalogPart? =
        catalog.getPartInfo(partNum, colorId)

    suspend fun getPartExternalIds(partNum: String): Map<String, List<String>> =
        catalog.getExternalMappings("part_mappings", "part_num", partNum)

    suspend fun getColorExternalIds(colorId: Int): Map<String, List<String>> =
        catalog.getExternalMappings("color_mappings", "color_id", colorId.toString())

    suspend fun getSetExternalIds(setNum: String): Map<String, List<String>> =
        catalog.getExternalMappings("set_mappings", "set_num", setNum)

    suspend fun resolvePartLinks(
        partNum: String,
        colorId: Int,
        elementIds: String?,
    ): PartLinkTargets {
        val partIds = catalog.getExternalMappings("part_mappings", "part_num", partNum)
        val firstElement = elementIds?.split(',')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        val brickLink = partIds["BL"]?.firstOrNull() ?: firstElement ?: partNum
        val brickOwl = partIds["BO"]?.firstOrNull() ?: firstElement ?: partNum
        return PartLinkTargets(
            brickLinkQuery = brickLink,
            brickOwlQuery = brickOwl,
        )
    }

    suspend fun findSetsContainingPart(
        partNum: String,
        colorId: Int?,
        themeIds: List<Int>? = null,
        setNums: List<String>? = null,
        limit: Int = 200,
    ): PartSearchResult = catalog.findSetsContainingPart(
        partNum = partNum,
        colorId = colorId,
        themeIds = themeIds,
        setNums = setNums,
        limit = limit,
    )

    suspend fun getTrackedSetNums(): List<String> = progressDao.getTrackedSetNums()

    suspend fun getCategoryFavoriteThemeIds(): List<Int> =
        progressDao.getCategoryFavoriteThemeIds()

    suspend fun buildPurchaseLines(missing: List<MissingPart>): List<PurchaseLine> =
        withContext(Dispatchers.IO) {
            missing.map { part ->
                val partIds = catalog.getExternalMappings(
                    "part_mappings",
                    "part_num",
                    part.partNum,
                )
                val colorIds = catalog.getExternalMappings(
                    "color_mappings",
                    "color_id",
                    part.colorId.toString(),
                )
                val info = catalog.getPartInfo(part.partNum, part.colorId)
                val elementId = info?.elementIds
                    ?.split(',')
                    ?.map { it.trim() }
                    ?.firstOrNull { it.isNotEmpty() }
                PurchaseLine(
                    partNum = part.partNum,
                    colorId = part.colorId,
                    name = part.name,
                    colorName = part.colorName,
                    missingQty = part.missingQty,
                    elementId = elementId,
                    brickLinkPartId = partIds["BL"]?.firstOrNull(),
                    brickLinkColorId = colorIds["BL"]?.firstOrNull(),
                    legoColorId = colorIds["LE"]?.firstOrNull(),
                    designId = partIds["LD"]?.firstOrNull() ?: part.partNum,
                )
            }
        }

    suspend fun exportBrickLinkXml(missing: List<MissingPart>): ExportResult =
        PurchaseExports.buildBrickLinkWantedListXml(buildPurchaseLines(missing))

    suspend fun exportPickABrickCsv(missing: List<MissingPart>): ExportResult =
        PurchaseExports.buildPickABrickCsv(buildPurchaseLines(missing))

    suspend fun estimateBrickOwl(
        missing: List<MissingPart>,
        apiKey: String,
        country: String,
    ): BrickOwlCartResult = BrickOwlClient.createCatalogCart(
        apiKey = apiKey,
        country = country,
        lines = buildPurchaseLines(missing),
    )

    fun observeCategoryFavorites(): Flow<Set<Int>> =
        progressDao.observeCategoryFavorites().map { favorites ->
            favorites.map { it.themeId }.toSet()
        }

    fun observeCategoryFavorite(themeId: Int): Flow<Boolean> =
        progressDao.observeCategoryFavorite(themeId)

    suspend fun setCategoryFavorite(themeId: Int, favorite: Boolean) {
        if (favorite) {
            progressDao.upsertCategoryFavorite(
                CategoryFavoriteEntity(
                    themeId = themeId,
                    addedAt = System.currentTimeMillis(),
                ),
            )
        } else {
            progressDao.deleteCategoryFavorite(themeId)
        }
    }

    suspend fun exportProgress(): String = withContext(Dispatchers.IO) {
        val backup = buildProgressBackup(
            trackedSets = progressDao.getAllTrackedSets(),
            partProgress = progressDao.getAllProgress(),
            categoryFavorites = progressDao.getAllCategoryFavorites(),
            minifigProgress = progressDao.getAllMinifigProgress(),
        )
        backupJson.encodeToString(ProgressBackup.serializer(), backup)
    }

    suspend fun importProgress(json: String): ProgressImportResult = withContext(Dispatchers.IO) {
        val backup = backupJson.decodeFromString(ProgressBackup.serializer(), json)
        if (backup.version !in 1..PROGRESS_BACKUP_VERSION) {
            throw IllegalArgumentException("Unsupported backup version: ${backup.version}")
        }
        progressDao.importBackup(
            trackedSets = backup.trackedSets.map { it.toEntity() },
            partProgress = backup.partProgress.map { it.toEntity() },
            categoryFavorites = backup.categoryFavorites.map { it.toEntity() },
            minifigProgress = backup.minifigProgress.map { it.toEntity() },
        )
        ProgressImportResult(
            trackedSets = backup.trackedSets.size,
            partProgress = backup.partProgress.size,
            categoryFavorites = backup.categoryFavorites.size,
            minifigProgress = backup.minifigProgress.size,
        )
    }

    private suspend fun getCatalogParts(setNum: String): List<CatalogPart> =
        catalogPartsCache[setNum] ?: catalog.getSetParts(setNum).also {
            catalogPartsCache[setNum] = it
        }

    private suspend fun getCatalogMinifigs(setNum: String): List<SetMinifigEntry> =
        catalogMinifigsCache[setNum] ?: catalog.getSetMinifigs(setNum).also {
            catalogMinifigsCache[setNum] = it
        }

    suspend fun getSetDetail(setNum: String): SetDetail? {
        val set = catalog.getSet(setNum) ?: return null
        val catalogParts = getCatalogParts(setNum)
        val progress = progressDao.getProgressForSet(setNum)
            .associate { (it.partNum to it.colorId) to it.foundQty }
        val minifigProgress = progressDao.getMinifigProgressForSet(setNum)
            .associate { it.figNum to it.foundQty }
        val minifigs = getCatalogMinifigs(setNum).map { entry ->
            val required = entry.quantity.coerceAtLeast(0)
            SetMinifig(
                figNum = entry.figNum,
                name = entry.name,
                quantity = required,
                imgUrl = entry.imgUrl,
                found = (minifigProgress[entry.figNum] ?: 0).coerceIn(0, required),
            )
        }
        return SetDetail(
            set = set,
            tracked = progressDao.isTracked(setNum),
            parts = applyFoundCounts(catalogParts, progress),
            minifigs = minifigs,
        )
    }

    suspend fun setMinifigFound(setNum: String, figNum: String, found: Int) {
        val entry = getCatalogMinifigs(setNum).firstOrNull { it.figNum == figNum } ?: return
        val clamped = found.coerceIn(0, entry.quantity.coerceAtLeast(0))
        val now = System.currentTimeMillis()
        progressDao.insertTrackedIfAbsent(TrackedSetEntity(setNum = setNum, addedAt = now))
        if (clamped == 0) {
            progressDao.deleteMinifigProgress(setNum, figNum)
        } else {
            progressDao.upsertMinifigProgress(
                MinifigProgressEntity(
                    setNum = setNum,
                    figNum = figNum,
                    foundQty = clamped,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun setFound(setNum: String, partNum: String, colorId: Int, found: Int) {
        val catalogPart = getCatalogParts(setNum)
            .firstOrNull { it.partNum == partNum && it.colorId == colorId }
            ?: return
        val required = catalogPart.quantity.coerceAtLeast(0)
        val clamped = found.coerceIn(0, required)
        val now = System.currentTimeMillis()

        progressDao.insertTrackedIfAbsent(TrackedSetEntity(setNum = setNum, addedAt = now))
        if (clamped == 0) {
            progressDao.deleteProgress(setNum, partNum, colorId)
        } else {
            progressDao.upsertProgress(
                PartProgressEntity(
                    setNum = setNum,
                    partNum = partNum,
                    colorId = colorId,
                    foundQty = clamped,
                    updatedAt = now,
                ),
            )
        }
    }

    suspend fun setTracked(setNum: String, tracked: Boolean) {
        if (tracked) {
            progressDao.insertTrackedIfAbsent(
                TrackedSetEntity(setNum = setNum, addedAt = System.currentTimeMillis()),
            )
        } else {
            progressDao.untrackSet(setNum)
        }
    }

    suspend fun replacePartProgress(setNum: String, foundByKey: Map<Pair<String, Int>, Int>) {
        val now = System.currentTimeMillis()
        val progress = foundByKey.mapNotNull { (key, found) ->
            if (found <= 0) {
                null
            } else {
                PartProgressEntity(
                    setNum = setNum,
                    partNum = key.first,
                    colorId = key.second,
                    foundQty = found,
                    updatedAt = now,
                )
            }
        }
        progressDao.insertTrackedIfAbsent(TrackedSetEntity(setNum = setNum, addedAt = now))
        progressDao.replacePartProgress(setNum, progress)
    }

    suspend fun replaceMinifigProgress(setNum: String, foundByFig: Map<String, Int>) {
        val now = System.currentTimeMillis()
        val progress = foundByFig.mapNotNull { (figNum, found) ->
            if (found <= 0) {
                null
            } else {
                MinifigProgressEntity(
                    setNum = setNum,
                    figNum = figNum,
                    foundQty = found,
                    updatedAt = now,
                )
            }
        }
        progressDao.insertTrackedIfAbsent(TrackedSetEntity(setNum = setNum, addedAt = now))
        progressDao.replaceMinifigProgress(setNum, progress)
    }

    suspend fun markAllMinifigsFound(setNum: String) {
        val now = System.currentTimeMillis()
        val progress = getCatalogMinifigs(setNum).mapNotNull { entry ->
            val required = entry.quantity.coerceAtLeast(0)
            if (required <= 0) {
                null
            } else {
                MinifigProgressEntity(
                    setNum = setNum,
                    figNum = entry.figNum,
                    foundQty = required,
                    updatedAt = now,
                )
            }
        }
        progressDao.markMinifigsComplete(
            tracked = TrackedSetEntity(setNum = setNum, addedAt = now),
            progress = progress,
        )
    }

    fun observeMissingMinifigs(): Flow<List<MissingMinifig>> =
        combine(
            progressDao.observeTrackedSets(),
            progressDao.observeAllMinifigProgress(),
        ) { trackedSets, progress ->
            trackedSets to progress
        }.map { (trackedSets, progress) ->
            withContext(Dispatchers.IO) {
                val progressBySet = progress.groupBy { it.setNum }
                val setsWithMinifigs = trackedSets.mapNotNull { tracked ->
                    val set = catalog.getSet(tracked.setNum) ?: return@mapNotNull null
                    val foundByFig = progressBySet[tracked.setNum]
                        .orEmpty()
                        .associate { it.figNum to it.foundQty }
                    val minifigs = getCatalogMinifigs(tracked.setNum).map { entry ->
                        val required = entry.quantity.coerceAtLeast(0)
                        SetMinifig(
                            figNum = entry.figNum,
                            name = entry.name,
                            quantity = required,
                            imgUrl = entry.imgUrl,
                            found = (foundByFig[entry.figNum] ?: 0).coerceIn(0, required),
                        )
                    }
                    set to minifigs
                }
                aggregateMissingMinifigs(setsWithMinifigs)
            }
        }

    suspend fun markAllFound(setNum: String) {
        val now = System.currentTimeMillis()
        val parts = getCatalogParts(setNum)
        val progress = parts.mapNotNull { part ->
            val required = part.quantity.coerceAtLeast(0)
            if (required <= 0) {
                null
            } else {
                PartProgressEntity(
                    setNum = setNum,
                    partNum = part.partNum,
                    colorId = part.colorId,
                    foundQty = required,
                    updatedAt = now,
                )
            }
        }
        progressDao.markSetComplete(
            tracked = TrackedSetEntity(setNum = setNum, addedAt = now),
            progress = progress,
        )
    }

    fun observeTrackedSetCount(): Flow<Int> =
        progressDao.observeTrackedSets().map { it.size }

    fun observeMissingParts(): Flow<List<MissingPart>> =
        combine(
            progressDao.observeTrackedSets(),
            progressDao.observeAllProgress(),
        ) { trackedSets, progress ->
            trackedSets to progress
        }.map { (trackedSets, progress) ->
            withContext(Dispatchers.IO) {
                val progressBySet = progress.groupBy { it.setNum }
                val setsWithParts = trackedSets.mapNotNull { tracked ->
                    val set = catalog.getSet(tracked.setNum) ?: return@mapNotNull null
                    val parts = applyFoundCounts(
                        parts = getCatalogParts(tracked.setNum),
                        progress = progressBySet[tracked.setNum]
                            .orEmpty()
                            .associate { (it.partNum to it.colorId) to it.foundQty },
                    )
                    set to parts
                }
                aggregateMissing(setsWithParts)
            }
        }

    fun observeTrackedSets(): Flow<List<TrackedSet>> =
        combine(
            progressDao.observeTrackedSets(),
            progressDao.observeAllProgress(),
        ) { trackedSets, progress ->
            trackedSets to progress
        }.map { (trackedSets, progress) ->
            withContext(Dispatchers.IO) {
                val progressBySet = progress.groupBy { it.setNum }
                trackedSets.mapNotNull { tracked ->
                    val set = catalog.getSet(tracked.setNum) ?: return@mapNotNull null
                    val parts = applyFoundCounts(
                        parts = getCatalogParts(tracked.setNum),
                        progress = progressBySet[tracked.setNum]
                            .orEmpty()
                            .associate { (it.partNum to it.colorId) to it.foundQty },
                    )
                    val totalRequired = parts.sumOf { it.required }
                    val totalFound = parts.sumOf { it.found }
                    TrackedSet(
                        set = set,
                        addedAt = tracked.addedAt,
                        totalRequired = totalRequired,
                        totalFound = totalFound,
                        missingQty = (totalRequired - totalFound).coerceAtLeast(0),
                    )
                }
            }
        }
}
