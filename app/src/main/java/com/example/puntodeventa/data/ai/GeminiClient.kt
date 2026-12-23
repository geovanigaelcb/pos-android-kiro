package com.example.puntodeventa.data.ai

import com.example.puntodeventa.data.model.SupplyOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimal REST client for the Gemini API. The key travels only in a header. */
class GeminiClient(private val model: String = DEFAULT_MODEL) {

    suspend fun extractProducts(
        apiKey: String,
        userText: String,
        jpegBase64: List<String>,
        existingCategories: List<String>,
        currentProducts: List<AiProduct>,
        supplies: List<SupplyOption> = emptyList()
    ): List<AiProduct> = withContext(Dispatchers.IO) {
        val body = AiCatalogProtocol.requestBody(userText, jpegBase64, existingCategories, currentProducts, supplies)
        val connection = URL("$BASE_URL/$model:generateContent").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15_000
            connection.readTimeout = 90_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("x-goog-api-key", apiKey)
            val (status, response) = try {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                code to stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            } catch (e: IOException) {
                throw IllegalStateException("Sin conexión a internet o Gemini no respondió")
            }
            if (status !in 200..299) error(AiCatalogProtocol.errorMessage(status, response))
            AiCatalogProtocol.parseResponse(response)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Google's alias for the current Flash model, so retired versions do not break the app. */
        const val DEFAULT_MODEL = "gemini-flash-latest"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
    }
}
