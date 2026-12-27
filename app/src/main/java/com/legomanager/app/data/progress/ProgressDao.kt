package com.legomanager.app.data.progress

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class ProgressDao {

    @Query("SELECT * FROM tracked_sets ORDER BY addedAt DESC")
    abstract fun observeTrackedSets(): Flow<List<TrackedSetEntity>>

    @Query("SELECT * FROM tracked_sets ORDER BY addedAt DESC")
    abstract suspend fun getAllTrackedSets(): List<TrackedSetEntity>

    @Query("SELECT setNum FROM tracked_sets ORDER BY addedAt DESC")
    abstract suspend fun getTrackedSetNums(): List<String>

    @Query("SELECT * FROM part_progress")
    abstract fun observeAllProgress(): Flow<List<PartProgressEntity>>

    @Query("SELECT * FROM minifig_progress")
    abstract fun observeAllMinifigProgress(): Flow<List<MinifigProgressEntity>>

    @Query("SELECT * FROM part_progress")
    abstract suspend fun getAllProgress(): List<PartProgressEntity>

    @Query("SELECT * FROM minifig_progress")
    abstract suspend fun getAllMinifigProgress(): List<MinifigProgressEntity>

    @Query("SELECT * FROM part_progress WHERE setNum = :setNum")
    abstract suspend fun getProgressForSet(setNum: String): List<PartProgressEntity>

    @Query("SELECT * FROM minifig_progress WHERE setNum = :setNum")
    abstract suspend fun getMinifigProgressForSet(setNum: String): List<MinifigProgressEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM tracked_sets WHERE setNum = :setNum)")
    abstract suspend fun isTracked(setNum: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertTrackedIfAbsent(entity: TrackedSetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertTrackedAll(entities: List<TrackedSetEntity>)

    @Query("DELETE FROM tracked_sets WHERE setNum = :setNum")
    abstract suspend fun deleteTracked(setNum: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertProgress(entity: PartProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertProgressAll(entities: List<PartProgressEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertMinifigProgress(entity: MinifigProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertMinifigProgressAll(entities: List<MinifigProgressEntity>)

    @Query("SELECT * FROM category_favorites ORDER BY addedAt DESC")
    abstract fun observeCategoryFavorites(): Flow<List<CategoryFavoriteEntity>>

    @Query("SELECT * FROM category_favorites ORDER BY addedAt DESC")
    abstract suspend fun getAllCategoryFavorites(): List<CategoryFavoriteEntity>

    @Query("SELECT themeId FROM category_favorites ORDER BY addedAt DESC")
    abstract suspend fun getCategoryFavoriteThemeIds(): List<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM category_favorites WHERE themeId = :themeId)")
    abstract fun observeCategoryFavorite(themeId: Int): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertCategoryFavorite(entity: CategoryFavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertCategoryFavoritesAll(entities: List<CategoryFavoriteEntity>)

    @Query("DELETE FROM category_favorites WHERE themeId = :themeId")
    abstract suspend fun deleteCategoryFavorite(themeId: Int)

    @Transaction
    open suspend fun importBackup(
        trackedSets: List<TrackedSetEntity>,
        partProgress: List<PartProgressEntity>,
        categoryFavorites: List<CategoryFavoriteEntity>,
        minifigProgress: List<MinifigProgressEntity> = emptyList(),
    ) {
        upsertTrackedAll(trackedSets)
        upsertProgressAll(partProgress)
        upsertCategoryFavoritesAll(categoryFavorites)
        upsertMinifigProgressAll(minifigProgress)
    }

    @Transaction
    open suspend fun markSetComplete(
        tracked: TrackedSetEntity,
        progress: List<PartProgressEntity>,
    ) {
        insertTrackedIfAbsent(tracked)
        upsertProgressAll(progress)
    }

    @Transaction
    open suspend fun markMinifigsComplete(
        tracked: TrackedSetEntity,
        progress: List<MinifigProgressEntity>,
    ) {
        insertTrackedIfAbsent(tracked)
        upsertMinifigProgressAll(progress)
    }

    @Transaction
    open suspend fun replacePartProgress(
        setNum: String,
        progress: List<PartProgressEntity>,
    ) {
        deleteAllProgressForSet(setNum)
        upsertProgressAll(progress)
    }

    @Transaction
    open suspend fun replaceMinifigProgress(
        setNum: String,
        progress: List<MinifigProgressEntity>,
    ) {
        deleteAllMinifigProgressForSet(setNum)
        upsertMinifigProgressAll(progress)
    }

    @Query("DELETE FROM part_progress WHERE setNum = :setNum AND partNum = :partNum AND colorId = :colorId")
    abstract suspend fun deleteProgress(setNum: String, partNum: String, colorId: Int)

    @Query("DELETE FROM part_progress WHERE setNum = :setNum")
    abstract suspend fun deleteAllProgressForSet(setNum: String)

    @Query("DELETE FROM minifig_progress WHERE setNum = :setNum AND figNum = :figNum")
    abstract suspend fun deleteMinifigProgress(setNum: String, figNum: String)

    @Query("DELETE FROM minifig_progress WHERE setNum = :setNum")
    abstract suspend fun deleteAllMinifigProgressForSet(setNum: String)

    @Transaction
    open suspend fun untrackSet(setNum: String) {
        deleteAllProgressForSet(setNum)
        deleteAllMinifigProgressForSet(setNum)
        deleteTracked(setNum)
    }
}
