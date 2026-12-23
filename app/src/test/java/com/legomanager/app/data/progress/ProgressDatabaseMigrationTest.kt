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
}
