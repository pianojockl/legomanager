package com.legomanager.app.data.progress

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackedSetEntity::class,
        PartProgressEntity::class,
        CategoryFavoriteEntity::class,
        MinifigProgressEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class ProgressDatabase : RoomDatabase() {

    abstract fun progressDao(): ProgressDao

    companion object {
        private const val DB_NAME = "progress.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `category_favorites` (" +
                        "`themeId` INTEGER NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`themeId`)" +
                        ")",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `minifig_progress` (" +
                        "`setNum` TEXT NOT NULL, " +
                        "`figNum` TEXT NOT NULL, " +
                        "`foundQty` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`setNum`, `figNum`)" +
                        ")",
                )
            }
        }

        @Volatile
        private var instance: ProgressDatabase? = null

        fun getInstance(context: Context): ProgressDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ProgressDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
