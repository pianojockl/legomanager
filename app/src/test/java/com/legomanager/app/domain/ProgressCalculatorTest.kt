package com.legomanager.app.domain

import com.legomanager.app.data.catalog.CatalogPart
import com.legomanager.app.data.catalog.SetSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressCalculatorTest {

    private fun catalogPart(
        partNum: String,
        name: String,
        colorId: Int,
        colorName: String,
        quantity: Int,
        rgb: String = "05131D",
    ) = CatalogPart(
        partNum = partNum,
        partName = name,
        colorId = colorId,
        colorName = colorName,
        rgb = rgb,
        isTrans = false,
        quantity = quantity,
        imgUrl = null,
        elementIds = null,
    )

    private fun setSummary(setNum: String, name: String = "Set $setNum") = SetSummary(
        setNum = setNum,
        name = name,
        year = 1990,
        themeName = "Space",
        numParts = 10,
        imgUrl = null,
    )

    @Test
    fun `progress with zero required parts is zero`() {
        assertEquals(0f, calculateSetProgress(required = 0, found = 0), 0.0001f)
        assertEquals(0f, calculateSetProgress(required = 0, found = 5), 0.0001f)
    }

    @Test
    fun `progress is complete incomplete and clamped`() {
        assertEquals(0.5f, calculateSetProgress(10, 5), 0.0001f)
        assertEquals(1f, calculateSetProgress(10, 10), 0.0001f)
        assertEquals(1f, calculateSetProgress(10, 25), 0.0001f)
        assertEquals(0f, calculateSetProgress(10, -3), 0.0001f)
    }

    @Test
    fun `applyFoundCounts clamps over capture and computes missing and complete`() {
        val parts = listOf(
            catalogPart("3001", "Brick 2 x 2", 1, "Black", 4),
            catalogPart("3002", "Brick 2 x 3", 2, "White", 2),
        )
        val result = applyFoundCounts(
            parts,
            mapOf(("3001" to 1) to 9, ("3002" to 2) to 1),
        )
        val first = result[0]
        val second = result[1]
        assertEquals(4, first.found)
        assertEquals(0, first.missing)
        assertTrue(first.complete)
        assertEquals(1, second.found)
        assertEquals(1, second.missing)
        assertFalse(second.complete)
    }

    @Test
    fun `aggregateMissing combines same part and color across sets`() {
        val setA = setSummary("100-1", "Set A")
        val setB = setSummary("200-1", "Set B")
        val partsA = listOf(
            SetPart(
                partNum = "3001", name = "Brick 2 x 2", colorId = 1, colorName = "Black",
                rgb = "05131D", isTrans = false, required = 4, imgUrl = null,
                elementIds = null, found = 1,
            ),
        )
        val partsB = listOf(
            SetPart(
                partNum = "3001", name = "Brick 2 x 2", colorId = 1, colorName = "Black",
                rgb = "05131D", isTrans = false, required = 3, imgUrl = null,
                elementIds = null, found = 0,
            ),
            SetPart(
                partNum = "3002", name = "Brick 2 x 3", colorId = 2, colorName = "White",
                rgb = "FFFFFF", isTrans = false, required = 2, imgUrl = null,
                elementIds = null, found = 2,
            ),
        )

        val missing = aggregateMissing(listOf(setA to partsA, setB to partsB))

        assertEquals(1, missing.size)
        val part = missing.single()
        assertEquals("3001", part.partNum)
        assertEquals(1, part.colorId)
        assertEquals(3 + 3, part.missingQty)
        assertEquals(2, part.occurrences.size)
        assertEquals("100-1", part.occurrences[0].setNum)
        assertEquals(3, part.occurrences[0].missingQty)
        assertEquals("200-1", part.occurrences[1].setNum)
        assertEquals(3, part.occurrences[1].missingQty)
    }

    @Test
    fun `aggregateMissing sorts by part name then color`() {
        val set = setSummary("100-1", "Set A")
        val parts = listOf(
            SetPart(
                partNum = "200", name = "Plate 2 x 4", colorId = 2, colorName = "White",
                rgb = "FFFFFF", isTrans = false, required = 2, imgUrl = null,
                elementIds = null, found = 0,
            ),
            SetPart(
                partNum = "100", name = "Brick 2 x 2", colorId = 1, colorName = "Black",
                rgb = "05131D", isTrans = false, required = 4, imgUrl = null,
                elementIds = null, found = 0,
            ),
            SetPart(
                partNum = "300", name = "Plate 2 x 4", colorId = 1, colorName = "Black",
                rgb = "05131D", isTrans = false, required = 1, imgUrl = null,
                elementIds = null, found = 0,
            ),
        )

        val missing = aggregateMissing(listOf(set to parts))

        assertEquals(
            listOf("Brick 2 x 2" to "Black", "Plate 2 x 4" to "Black", "Plate 2 x 4" to "White"),
            missing.map { it.name to it.colorName },
        )
    }

    @Test
    fun `aggregateMissingMinifigs combines same figure across sets`() {
        val setA = setSummary("100-1", "Set A")
        val setB = setSummary("200-1", "Set B")
        val fig = "fig-0001"
        val missing = aggregateMissingMinifigs(
            listOf(
                setA to listOf(
                    SetMinifig(fig, "Pilot", 2, null, 1),
                    SetMinifig("fig-0002", "Robot", 1, null, 1),
                ),
                setB to listOf(SetMinifig(fig, "Pilot", 1, null, 0)),
            ),
        )

        assertEquals(2, missing.size)
        val pilot = missing.first { it.figNum == fig }
        assertEquals(2, pilot.missingQty)
        assertEquals(2, pilot.occurrences.size)
        assertEquals(1, pilot.occurrences.first { it.setNum == "100-1" }.missingQty)
        assertEquals(1, pilot.occurrences.first { it.setNum == "200-1" }.missingQty)
        assertEquals("Robot", missing.first { it.figNum == "fig-0002" }.name)
    }

    @Test
    fun `missingAsText has deterministic order and quantities`() {
        val missing = listOf(
            MissingPart(
                partNum = "3002", name = "Brick 2 x 3", colorId = 2, colorName = "White",
                rgb = "FFFFFF", isTrans = false, imgUrl = null, missingQty = 1,
                occurrences = listOf(MissingOccurrence("200-1", "Set B", 1, 0, 1)),
            ),
            MissingPart(
                partNum = "3001", name = "Brick 2 x 2", colorId = 1, colorName = "Black",
                rgb = "05131D", isTrans = false, imgUrl = null, missingQty = 2,
                occurrences = listOf(
                    MissingOccurrence("100-1", "Set A", 2, 0, 2),
                    MissingOccurrence("200-1", "Set B", 1, 0, 1),
                ),
            ),
        )
        assertEquals(
            "Fehlende LEGO-Teile (3 Stück)\n" +
                "- 1× Brick 2 x 3, White [200-1: 1]\n" +
                "- 2× Brick 2 x 2, Black [100-1: 2, 200-1: 1]",
            missingAsText(missing),
        )
    }
}
