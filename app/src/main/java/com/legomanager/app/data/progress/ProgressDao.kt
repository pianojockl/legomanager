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

    @Query("SELECT * FROM part_progress")
    abstract fun observeAllProgress(): Flow<List<PartProgressEntity>>

    @Query("SELECT * FROM part_progress WHERE setNum = :setNum")
    abstract suspend fun getProgressForSet(setNum: String): List<PartProgressEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM tracked_sets WHERE setNum = :setNum)")
    abstract suspend fun isTracked(setNum: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertTracked(entity: TrackedSetEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertTrackedIfAbsent(entity: TrackedSetEntity)

    @Query("DELETE FROM tracked_sets WHERE setNum = :setNum")
    abstract suspend fun deleteTracked(setNum: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsertProgress(entity: PartProgressEntity)

    @Query("DELETE FROM part_progress WHERE setNum = :setNum AND partNum = :partNum AND colorId = :colorId")
    abstract suspend fun deleteProgress(setNum: String, partNum: String, colorId: Int)

    @Query("DELETE FROM part_progress WHERE setNum = :setNum")
    abstract suspend fun deleteAllProgressForSet(setNum: String)

    @Transaction
    open suspend fun untrackSet(setNum: String) {
        deleteAllProgressForSet(setNum)
        deleteTracked(setNum)
    }
}
