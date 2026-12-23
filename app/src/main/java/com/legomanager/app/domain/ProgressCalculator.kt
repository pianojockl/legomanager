package com.legomanager.app.domain

import com.legomanager.app.data.catalog.CatalogPart
import com.legomanager.app.data.catalog.SetSummary

fun calculateSetProgress(required: Int, found: Int): Float {
    if (required <= 0) return 0f
    return (found.coerceIn(0, required).toFloat() / required.toFloat()).coerceIn(0f, 1f)
}

fun applyFoundCounts(
    parts: List<CatalogPart>,
    progress: Map<Pair<String, Int>, Int>,
): List<SetPart> = parts.map { part ->
    val clampedFound = (progress[part.partNum to part.colorId] ?: 0)
        .coerceIn(0, part.quantity.coerceAtLeast(0))
    SetPart(
        partNum = part.partNum,
        name = part.partName,
        colorId = part.colorId,
        colorName = part.colorName,
        rgb = part.rgb,
        isTrans = part.isTrans,
        required = part.quantity.coerceAtLeast(0),
        imgUrl = part.imgUrl,
        elementIds = part.elementIds,
        found = clampedFound,
    )
}

fun aggregateMissing(
    trackedSets: List<Pair<SetSummary, List<SetPart>>>,
): List<MissingPart> {
    data class Aggregate(
        val part: SetPart,
        var missingQty: Int,
        val occurrences: MutableList<MissingOccurrence>,
    )

    val grouped = linkedMapOf<Pair<String, Int>, Aggregate>()
    for ((set, parts) in trackedSets) {
        for (part in parts) {
            if (part.missing <= 0) continue
            val key = part.partNum to part.colorId
            val aggregate = grouped.getOrPut(key) {
                Aggregate(part = part, missingQty = 0, occurrences = mutableListOf())
            }
            aggregate.missingQty += part.missing
            aggregate.occurrences += MissingOccurrence(
                setNum = set.setNum,
                setName = set.name,
                missingQty = part.missing,
            )
        }
    }

    return grouped.values
        .map { aggregate ->
            val part = aggregate.part
            MissingPart(
                partNum = part.partNum,
                name = part.name,
                colorId = part.colorId,
                colorName = part.colorName,
                rgb = part.rgb,
                isTrans = part.isTrans,
                imgUrl = part.imgUrl,
                missingQty = aggregate.missingQty,
                occurrences = aggregate.occurrences.sortedBy { it.setNum },
            )
        }
        .sortedWith(
            compareBy<MissingPart> { it.name.lowercase() }
                .thenBy { it.colorName.lowercase() }
                .thenBy { it.partNum }
                .thenBy { it.colorId },
        )
}

fun missingAsText(
    missing: List<MissingPart>,
    headerPrefix: String = "Fehlende LEGO-Teile",
    piecesWord: String = "Stück",
): String {
    val total = missing.sumOf { it.missingQty }
    return buildString {
        append("$headerPrefix ($total $piecesWord)")
        for (part in missing) {
            append("\n- ${part.missingQty}× ${part.name}, ${part.colorName} [")
            append(
                part.occurrences.joinToString(", ") {
                    "${it.setNum}: ${it.missingQty}"
                },
            )
            append("]")
        }
    }
}
