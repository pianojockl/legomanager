package com.legomanager.app.data.backup

import com.legomanager.app.data.progress.CategoryFavoriteEntity
import com.legomanager.app.data.progress.PartProgressEntity
import com.legomanager.app.data.progress.TrackedSetEntity
import kotlinx.serialization.Serializable

const val PROGRESS_BACKUP_VERSION = 1

@Serializable
data class ProgressBackup(
    val version: Int = PROGRESS_BACKUP_VERSION,
    val trackedSets: List<TrackedSetBackup> = emptyList(),
    val partProgress: List<PartProgressBackup> = emptyList(),
    val categoryFavorites: List<CategoryFavoriteBackup> = emptyList(),
)

@Serializable
data class TrackedSetBackup(
    val setNum: String,
    val addedAt: Long,
) {
    fun toEntity() = TrackedSetEntity(setNum = setNum, addedAt = addedAt)
}

@Serializable
data class PartProgressBackup(
    val setNum: String,
    val partNum: String,
    val colorId: Int,
    val foundQty: Int,
    val updatedAt: Long,
) {
    fun toEntity() = PartProgressEntity(
        setNum = setNum,
        partNum = partNum,
        colorId = colorId,
        foundQty = foundQty,
        updatedAt = updatedAt,
    )
}

@Serializable
data class CategoryFavoriteBackup(
    val themeId: Int,
    val addedAt: Long,
) {
    fun toEntity() = CategoryFavoriteEntity(themeId = themeId, addedAt = addedAt)
}

fun buildProgressBackup(
    trackedSets: List<TrackedSetEntity>,
    partProgress: List<PartProgressEntity>,
    categoryFavorites: List<CategoryFavoriteEntity>,
): ProgressBackup = ProgressBackup(
    version = PROGRESS_BACKUP_VERSION,
    trackedSets = trackedSets.map {
        TrackedSetBackup(setNum = it.setNum, addedAt = it.addedAt)
    },
    partProgress = partProgress.map {
        PartProgressBackup(
            setNum = it.setNum,
            partNum = it.partNum,
            colorId = it.colorId,
            foundQty = it.foundQty,
            updatedAt = it.updatedAt,
        )
    },
    categoryFavorites = categoryFavorites.map {
        CategoryFavoriteBackup(themeId = it.themeId, addedAt = it.addedAt)
    },
)
