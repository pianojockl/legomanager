package com.legomanager.app.data.shopping

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class BrickOwlCartResult(
    val cartId: String,
    val total: String,
    val missing: Int,
    val loadedLines: Int,
)

object BrickOwlClient {
    private const val ENDPOINT = "https://api.brickowl.com/v1/catalog/cart_basic"
    private const val USER_AGENT = "LegoManager/0.6 (Android)"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun createCatalogCart(
        apiKey: String,
        country: String,
        lines: List<PurchaseLine>,
        condition: String = "new",
    ): BrickOwlCartResult = withContext(Dispatchers.IO) {
        val usable = lines.filter {
            !it.designId.isNullOrBlank() &&
                !it.legoColorId.isNullOrBlank() &&
                it.missingQty > 0
        }.take(300)
        if (usable.isEmpty()) {
            throw IOException("No parts with BrickOwl design/color IDs available")
        }
        val items = buildJsonObject {
            put(
                "items",
                buildJsonArray {
                    for (line in usable) {
                        add(
                            buildJsonObject {
                                put("design_id", JsonPrimitive(line.designId.orEmpty()))
                                put("color_id", JsonPrimitive(line.legoColorId.orEmpty()))
                                put("qty", JsonPrimitive(line.missingQty.toString()))
                            },
                        )
                    }
                },
            )
        }
        val form = buildString {
            append("items=").append(URLEncoder.encode(items.toString(), "UTF-8"))
            append("&condition=").append(URLEncoder.encode(condition, "UTF-8"))
            append("&country=").append(URLEncoder.encode(country.uppercase(), "UTF-8"))
        }
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IOException("BrickOwl HTTP $status: ${body.take(200)}")
            }
            parseResult(body, loadedLines = usable.size)
        } finally {
            connection.disconnect()
        }
    }

    private fun parseResult(body: String, loadedLines: Int): BrickOwlCartResult {
        val root = json.parseToJsonElement(body).jsonObject
        val data = (root["data"] as? JsonObject) ?: root
        val cartId = data.stringValue("cart_id")
            ?: throw IOException("BrickOwl response has no cart_id: ${body.take(200)}")
        val total = data.stringValue("total") ?: "?"
        val missing = data["missing"]?.jsonPrimitive?.intOrNull ?: 0
        return BrickOwlCartResult(
            cartId = cartId,
            total = total,
            missing = missing,
            loadedLines = loadedLines,
        )
    }

    private fun JsonObject.stringValue(key: String): String? {
        val element = this[key] ?: return null
        return (element as? JsonPrimitive)?.contentOrNull
    }
}
