package com.legomanager.app.data

import android.content.Context
import com.legomanager.app.data.catalog.CatalogDatabase
import com.legomanager.app.data.catalog.CatalogPart
import com.legomanager.app.data.catalog.SetSummary
import com.legomanager.app.data.catalog.ThemeCategory
import com.legomanager.app.data.progress.PartProgressEntity
import com.legomanager.app.data.progress.ProgressDatabase
import com.legomanager.app.data.progress.TrackedSetEntity
import com.legomanager.app.domain.MissingPart
import com.legomanager.app.domain.SetDetail
import com.legomanager.app.domain.TrackedSet
import com.legomanager.app.domain.aggregateMissing
import com.legomanager.app.domain.applyFoundCounts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class LegoRepository(context: Context) {

    private val appContext = context.applicationContext
    private val catalog = CatalogDatabase.getInstance(appContext)
    private val progressDao = ProgressDatabase.getInstance(appContext).progressDao()
    private val catalogPartsCache = ConcurrentHashMap<String, List<CatalogPart>>()

    suspend fun prepareCatalog() {
        catalog.ensurePrepared()
    }

    suspend fun searchSets(query: String): List<SetSummary> = catalog.searchSets(query)

    suspend fun getSet(setNum: String): SetSummary? = catalog.getSet(setNum)

    suspend fun getThemeCategories(): List<ThemeCategory> = catalog.getThemeCategories()

    suspend fun getThemeSets(themeId: Int): List<SetSummary> = catalog.getThemeSets(themeId)

    private suspend fun getCatalogParts(setNum: String): List<CatalogPart> =
        catalogPartsCache[setNum] ?: catalog.getSetParts(setNum).also {
            catalogPartsCache[setNum] = it
        }

    suspend fun getSetDetail(setNum: String): SetDetail? {
        val set = catalog.getSet(setNum) ?: return null
        val catalogParts = getCatalogParts(setNum)
        val progress = progressDao.getProgressForSet(setNum)
            .associate { (it.partNum to it.colorId) to it.foundQty }
        return SetDetail(
            set = set,
            tracked = progressDao.isTracked(setNum),
            parts = applyFoundCounts(catalogParts, progress),
        )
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
