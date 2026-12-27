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

data class ThemeCategory(
    val themeId: Int,
    val name: String,
    val fullName: String,
    val firstYear: Int?,
    val lastYear: Int?,
    val setCount: Int,
)

data class PartSearchResult(
    val totalCount: Int,
    val sets: List<SetSummary>,
)

data class SetMinifigEntry(
    val figNum: String,
    val name: String,
    val quantity: Int,
    val imgUrl: String?,
)
