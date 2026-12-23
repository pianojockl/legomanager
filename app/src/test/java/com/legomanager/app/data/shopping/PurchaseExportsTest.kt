package com.legomanager.app.data.shopping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchaseExportsTest {

    private fun line(
        partNum: String = "3001",
        colorId: Int = 1,
        missingQty: Int = 2,
        elementId: String? = "300126",
        brickLinkPartId: String? = "3001",
        brickLinkColorId: String? = "11",
        legoColorId: String? = "26",
        designId: String? = "3001",
    ) = PurchaseLine(
        partNum = partNum,
        colorId = colorId,
        name = "Brick 2 x 2",
        colorName = "Black",
        missingQty = missingQty,
        elementId = elementId,
        brickLinkPartId = brickLinkPartId,
        brickLinkColorId = brickLinkColorId,
        legoColorId = legoColorId,
        designId = designId,
    )

    @Test
    fun `brickLink xml contains items and skips incomplete mappings`() {
        val result = PurchaseExports.buildBrickLinkWantedListXml(
            listOf(
                line(missingQty = 3),
                line(partNum = "3002", brickLinkColorId = null),
            ),
        )

        assertEquals(1, result.lineCount)
        assertEquals(1, result.skippedCount)
        assertTrue(result.content.contains("<ITEMID>3001</ITEMID>"))
        assertTrue(result.content.contains("<COLOR>11</COLOR>"))
        assertTrue(result.content.contains("<MINQTY>3</MINQTY>"))
        assertFalse(result.content.contains("3002"))
    }

    @Test
    fun `pick a brick csv uses element ids and quantities`() {
        val result = PurchaseExports.buildPickABrickCsv(
            listOf(
                line(missingQty = 4, elementId = "300126"),
                line(partNum = "3002", missingQty = 1, elementId = null),
            ),
        )

        assertEquals(1, result.lineCount)
        assertEquals(1, result.skippedCount)
        assertEquals("elementId,quantity\n300126,4\n", result.content)
    }
}
