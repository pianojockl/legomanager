package com.legomanager.app.data.progress

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TrackedSetEntity::class, PartProgressEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ProgressDatabase : RoomDatabase() {

    abstract fun progressDao(): ProgressDao

    companion object {
        private const val DB_NAME = "progress.db"

        @Volatile
        private var instance: ProgressDatabase? = null

        fun getInstance(context: Context): ProgressDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ProgressDatabase::class.java,
                    DB_NAME,
                ).build().also { instance = it }
            }
    }
}
