package com.legomanager.app.domain

import com.legomanager.app.data.catalog.SetSummary

data class SetPart(
    val partNum: String,
    val name: String,
    val colorId: Int,
    val colorName: String,
    val rgb: String,
    val isTrans: Boolean,
    val required: Int,
    val imgUrl: String?,
    val elementIds: String?,
    val found: Int,
) {
    val missing: Int get() = (required - found).coerceAtLeast(0)
    val complete: Boolean get() = found >= required
}

data class SetDetail(
    val set: SetSummary,
    val tracked: Boolean,
    val parts: List<SetPart>,
)

data class TrackedSet(
    val set: SetSummary,
    val addedAt: Long,
    val totalRequired: Int,
    val totalFound: Int,
    val missingQty: Int,
)

data class MissingOccurrence(
    val setNum: String,
    val setName: String,
    val missingQty: Int,
)

data class MissingPart(
    val partNum: String,
    val name: String,
    val colorId: Int,
    val colorName: String,
    val rgb: String,
    val isTrans: Boolean,
    val imgUrl: String?,
    val missingQty: Int,
    val occurrences: List<MissingOccurrence>,
)
