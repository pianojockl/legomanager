package com.legomanager.app.data.catalog

data class SetSummary(
    val setNum: String,
    val name: String,
    val year: Int?,
    val themeName: String?,
    val numParts: Int?,
    val imgUrl: String?,
)

data class CatalogPart(
    val partNum: String,
    val partName: String,
    val colorId: Int,
    val colorName: String,
    val rgb: String,
    val isTrans: Boolean,
    val quantity: Int,
    val imgUrl: String?,
    val elementIds: String?,
)
