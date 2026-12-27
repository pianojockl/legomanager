package com.legomanager.app.data.progress

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracked_sets")
data class TrackedSetEntity(
    @PrimaryKey val setNum: String,
    val addedAt: Long,
)

@Entity(
    tableName = "part_progress",
    primaryKeys = ["setNum", "partNum", "colorId"],
)
data class PartProgressEntity(
    val setNum: String,
    val partNum: String,
    val colorId: Int,
    val foundQty: Int,
    val updatedAt: Long,
)

@Entity(tableName = "category_favorites")
data class CategoryFavoriteEntity(
    @PrimaryKey val themeId: Int,
    val addedAt: Long,
)

@Entity(
    tableName = "minifig_progress",
    primaryKeys = ["setNum", "figNum"],
)
data class MinifigProgressEntity(
    val setNum: String,
    val figNum: String,
    val foundQty: Int,
    val updatedAt: Long,
)
