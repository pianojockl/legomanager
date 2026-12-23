package com.legomanager.app.data.shopping

import com.legomanager.app.domain.MissingPart

data class PurchaseLine(
    val partNum: String,
    val colorId: Int,
    val name: String,
    val colorName: String,
    val missingQty: Int,
    val elementId: String? = null,
    val brickLinkPartId: String? = null,
    val brickLinkColorId: String? = null,
    val legoColorId: String? = null,
    val designId: String? = null,
)

data class ExportResult(
    val content: String,
    val lineCount: Int,
    val skippedCount: Int,
)

object PurchaseExports {
    fun buildBrickLinkWantedListXml(lines: List<PurchaseLine>): ExportResult {
        val items = lines.filter {
            !it.brickLinkPartId.isNullOrBlank() &&
                !it.brickLinkColorId.isNullOrBlank() &&
                it.missingQty > 0
        }
        val xml = buildString {
            append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
            append("<INVENTORY>\n")
            for (line in items) {
                append("  <ITEM>\n")
                append("    <ITEMTYPE>P</ITEMTYPE>\n")
                append("    <ITEMID>${escapeXml(line.brickLinkPartId.orEmpty())}</ITEMID>\n")
                append("    <COLOR>${escapeXml(line.brickLinkColorId.orEmpty())}</COLOR>\n")
                append("    <MINQTY>${line.missingQty}</MINQTY>\n")
                append("  </ITEM>\n")
            }
            append("</INVENTORY>\n")
        }
        return ExportResult(
            content = xml,
            lineCount = items.size,
            skippedCount = lines.size - items.size,
        )
    }

    fun buildPickABrickCsv(lines: List<PurchaseLine>): ExportResult {
        val all = lines.filter {
            !it.elementId.isNullOrBlank() && it.missingQty > 0
        }
        val capped = all.take(MAX_PICK_A_BRICK_LINES)
        val csv = buildString {
            append("elementId,quantity\n")
            for (line in capped) {
                append(line.elementId.orEmpty()).append(',').append(line.missingQty).append('\n')
            }
        }
        return ExportResult(
            content = csv,
            lineCount = capped.size,
            skippedCount = lines.size - capped.size,
        )
    }

    private fun escapeXml(value: String): String = buildString {
        for (character in value) {
            when (character) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(character)
            }
        }
    }

    private const val MAX_PICK_A_BRICK_LINES = 400
}
