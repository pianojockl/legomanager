package com.legomanager.app.data.progress

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressDatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = ProgressDatabase::class.java,
    )

    @Test
    fun migrate1To2KeepsProgressAndAddsCategoryFavorites() {
        val databaseName = "migration-test.db"

        helper.createDatabase(databaseName, 1).use { database ->
            database.execSQL(
                "INSERT INTO tracked_sets(setNum, addedAt) VALUES ('6939-1', 123)",
            )
            database.execSQL(
                "INSERT INTO part_progress(setNum, partNum, colorId, foundQty, updatedAt) " +
                    "VALUES ('6939-1', '3001', 1, 4, 456)",
            )
        }

        helper.runMigrationsAndValidate(
            name = databaseName,
            version = 2,
            validateDroppedTables = true,
            ProgressDatabase.MIGRATION_1_2,
        ).use { database ->
            database.query("SELECT setNum, addedAt FROM tracked_sets").use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals("6939-1", cursor.getString(0))
                org.junit.Assert.assertEquals(123L, cursor.getLong(1))
            }
            database.query(
                "SELECT setNum, partNum, colorId, foundQty FROM part_progress",
            ).use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals("3001", cursor.getString(1))
                org.junit.Assert.assertEquals(4, cursor.getInt(3))
            }

            database.execSQL(
                "INSERT INTO category_favorites(themeId, addedAt) VALUES (128, 789)",
            )
            database.query("SELECT themeId, addedAt FROM category_favorites").use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals(128, cursor.getInt(0))
                org.junit.Assert.assertEquals(789L, cursor.getLong(1))
            }
        }
    }

    @Test
    fun migrate2To3AddsMinifigProgressAndKeepsExistingData() {
        val databaseName = "migration-test-2-3.db"

        helper.createDatabase(databaseName, 2).use { database ->
            database.execSQL(
                "INSERT INTO tracked_sets(setNum, addedAt) VALUES ('6939-1', 100)",
            )
            database.execSQL(
                "INSERT INTO part_progress(setNum, partNum, colorId, foundQty, updatedAt) " +
                    "VALUES ('6939-1', '3001', 1, 2, 200)",
            )
            database.execSQL(
                "INSERT INTO category_favorites(themeId, addedAt) VALUES (128, 300)",
            )
        }

        helper.runMigrationsAndValidate(
            name = databaseName,
            version = 3,
            validateDroppedTables = true,
            ProgressDatabase.MIGRATION_2_3,
        ).use { database ->
            database.query("SELECT setNum FROM tracked_sets").use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals("6939-1", cursor.getString(0))
            }
            database.query(
                "SELECT foundQty FROM part_progress WHERE setNum = '6939-1'",
            ).use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals(2, cursor.getInt(0))
            }
            database.query("SELECT themeId FROM category_favorites").use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals(128, cursor.getInt(0))
            }
            database.execSQL(
                "INSERT INTO minifig_progress(setNum, figNum, foundQty, updatedAt) " +
                    "VALUES ('6939-1', 'fig-0001', 1, 400)",
            )
            database.query(
                "SELECT figNum, foundQty FROM minifig_progress",
            ).use { cursor ->
                org.junit.Assert.assertTrue(cursor.moveToFirst())
                org.junit.Assert.assertEquals("fig-0001", cursor.getString(0))
                org.junit.Assert.assertEquals(1, cursor.getInt(1))
            }
        }
    }
}
