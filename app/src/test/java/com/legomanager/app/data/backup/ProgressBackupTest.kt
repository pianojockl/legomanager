package com.legomanager.app.data.backup

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressBackupTest {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `backup round trip preserves all progress sections`() {
        val backup = ProgressBackup(
            trackedSets = listOf(TrackedSetBackup(setNum = "6939-1", addedAt = 123L)),
            partProgress = listOf(
                PartProgressBackup(
                    setNum = "6939-1",
                    partNum = "3001",
                    colorId = 1,
                    foundQty = 3,
                    updatedAt = 456L,
                ),
            ),
            categoryFavorites = listOf(
                CategoryFavoriteBackup(themeId = 128, addedAt = 789L),
            ),
            minifigProgress = listOf(
                MinifigProgressBackup(
                    setNum = "6939-1",
                    figNum = "fig-0001",
                    foundQty = 1,
                    updatedAt = 457L,
                ),
            ),
        )

        val encoded = json.encodeToString(ProgressBackup.serializer(), backup)
        val decoded = json.decodeFromString(ProgressBackup.serializer(), encoded)

        assertEquals(backup, decoded)
        assertEquals("6939-1", decoded.trackedSets.single().toEntity().setNum)
        assertEquals(3, decoded.partProgress.single().toEntity().foundQty)
        assertEquals(128, decoded.categoryFavorites.single().toEntity().themeId)
        assertEquals("fig-0001", decoded.minifigProgress.single().toEntity().figNum)
    }

    @Test
    fun `backup ignores unknown keys from newer versions`() {
        val encoded = """
            {
                "version": 1,
                "trackedSets": [],
                "partProgress": [],
                "categoryFavorites": [],
                "futureField": "ignored"
            }
        """.trimIndent()

        val decoded = json.decodeFromString(ProgressBackup.serializer(), encoded)

        assertEquals(1, decoded.version)
        assertTrue(decoded.trackedSets.isEmpty())
        assertTrue(decoded.partProgress.isEmpty())
        assertTrue(decoded.categoryFavorites.isEmpty())
    }

    @Test
    fun `build backup maps entities into dto`() {
        val backup = buildProgressBackup(
            trackedSets = listOf(
                com.legomanager.app.data.progress.TrackedSetEntity(
                    setNum = "100-1",
                    addedAt = 42L,
                ),
            ),
            partProgress = listOf(
                com.legomanager.app.data.progress.PartProgressEntity(
                    setNum = "100-1",
                    partNum = "3001",
                    colorId = 2,
                    foundQty = 5,
                    updatedAt = 43L,
                ),
            ),
            categoryFavorites = listOf(
                com.legomanager.app.data.progress.CategoryFavoriteEntity(
                    themeId = 147,
                    addedAt = 44L,
                ),
            ),
            minifigProgress = listOf(
                com.legomanager.app.data.progress.MinifigProgressEntity(
                    setNum = "100-1",
                    figNum = "fig-0001",
                    foundQty = 1,
                    updatedAt = 45L,
                ),
            ),
        )

        assertEquals(1, backup.trackedSets.size)
        assertEquals(1, backup.partProgress.size)
        assertEquals(1, backup.categoryFavorites.size)
        assertEquals("100-1", backup.trackedSets.single().setNum)
        assertEquals(5, backup.partProgress.single().foundQty)
        assertEquals(147, backup.categoryFavorites.single().themeId)
        assertEquals(1, backup.minifigProgress.size)
    }
}
