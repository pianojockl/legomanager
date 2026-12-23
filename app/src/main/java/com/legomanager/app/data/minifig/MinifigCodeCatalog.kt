package com.legomanager.app.data.minifig

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicReference

@Serializable
data class MinifigCodesAsset(
    val source: String = "",
    val license: String = "",
    val sourceUrl: String = "",
    val series: List<MinifigSeriesEntry> = emptyList(),
)

@Serializable
data class MinifigSeriesEntry(
    val slug: String,
    val name: String,
    val releaseYear: Int? = null,
    val minifigures: List<MinifigFigureEntry> = emptyList(),
)

@Serializable
data class MinifigFigureEntry(
    val slug: String,
    val name: String,
    val seriesSlug: String = "",
    val seriesName: String = "",
    val releaseYear: Int? = null,
    val imageUrl: String? = null,
    val codes: List<MinifigCodeEntry> = emptyList(),
)

@Serializable
data class MinifigCodeEntry(
    val code: String,
    val factory: String? = null,
    val year: String? = null,
)

data class MinifigMatch(
    val code: String,
    val name: String,
    val seriesName: String,
    val releaseYear: Int?,
    val imageUrl: String?,
    val factory: String?,
    val year: String?,
)

class MinifigCodeCatalog private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val loaded = AtomicReference<Map<String, MinifigMatch>?>(null)

    suspend fun lookup(rawCode: String): MinifigMatch? = withContext(Dispatchers.IO) {
        val map = loaded.get() ?: loadLookup().also { loaded.set(it) }
        val normalized = rawCode.trim().uppercase()
        if (normalized.isEmpty()) return@withContext null
        map[normalized] ?: map[extractSevenDigitCode(normalized)]
    }

    private fun loadLookup(): Map<String, MinifigMatch> {
        val json = Json { ignoreUnknownKeys = true }
        val text = appContext.assets.open(ASSET_NAME).bufferedReader().use { it.readText() }
        val asset = json.decodeFromString(MinifigCodesAsset.serializer(), text)
        val map = mutableMapOf<String, MinifigMatch>()
        for (series in asset.series) {
            for (figure in series.minifigures) {
                for (code in figure.codes) {
                    val match = MinifigMatch(
                        code = code.code,
                        name = figure.name,
                        seriesName = figure.seriesName.ifBlank { series.name },
                        releaseYear = figure.releaseYear ?: series.releaseYear,
                        imageUrl = figure.imageUrl,
                        factory = code.factory,
                        year = code.year,
                    )
                    map[code.code.uppercase()] = match
                    val factory = code.factory
                    val year = code.year
                    if (!factory.isNullOrBlank() && !year.isNullOrBlank()) {
                        map["${code.code}_${factory}_${year}".uppercase()] = match
                    }
                }
            }
        }
        return map
    }

    private fun extractSevenDigitCode(value: String): String? =
        Regex("\\d{7}").find(value)?.value

    companion object {
        private const val ASSET_NAME = "minifig_codes.json"

        @Volatile
        private var instance: MinifigCodeCatalog? = null

        fun getInstance(context: Context): MinifigCodeCatalog =
            instance ?: synchronized(this) {
                instance ?: MinifigCodeCatalog(context).also { instance = it }
            }
    }
}
