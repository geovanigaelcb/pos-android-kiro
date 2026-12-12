package com.example.puntodeventa.data.ai

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

@Serializable
data class AiResponse(val products: List<AiProduct> = emptyList())

@Serializable
data class AiProduct(
    val category: String = "",
    val emoji: String = "",
    val name: String = "",
    val description: String = "",
    /** Null when the photo or text does not state a price; the user must type it. */
    val price: Double? = null,
    val groups: List<AiGroup> = emptyList()
)

@Serializable
data class AiGroup(
    val name: String = "",
    val selectionType: String = "",
    val options: List<AiOption> = emptyList()
)

@Serializable
data class AiOption(val name: String = "", val extraPrice: Double? = null)

/** Builds Gemini generateContent requests and reads their answers. No Android or network code. */
object AiCatalogProtocol {

    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; isLenient = true }

    private val PROMPT = """
        Eres el asistente de un punto de venta de comida. A partir de las fotos y del texto del usuario,
        lista los productos a vender. Responde SOLO con JSON con esta forma:
        {"products":[{"category":"","emoji":"","name":"","description":"","price":null,
        "groups":[{"name":"","selectionType":"single_option","options":[{"name":"","extraPrice":null}]}]}]}
        Reglas:
        - Escribe en español. No inventes productos que no aparezcan.
        - price y extraPrice son números sin símbolo. Si no se ven ni se dicen, usa null. Nunca los inventes.
        - description: qué lleva el producto, solo si se ve o se dice; si no, "".
        - groups: ingredientes, sabores, tamaños o extras que el cliente puede elegir. Si no hay, [].
        - selectionType: "single_option" (elegir uno) o "multiple_checkboxes" (elegir varios).
        - Usa una de las categorías existentes cuando corresponda.
    """.trimIndent()

    fun requestBody(userText: String, jpegBase64: List<String>, existingCategories: List<String>): String =
        buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", PROMPT) }
                        addJsonObject {
                            put("text", "Categorías existentes: ${existingCategories.joinToString().ifBlank { "ninguna" }}")
                        }
                        if (userText.isNotBlank()) addJsonObject { put("text", "Texto del usuario: $userText") }
                        jpegBase64.forEach { image ->
                            addJsonObject {
                                putJsonObject("inlineData") {
                                    put("mimeType", "image/jpeg")
                                    put("data", image)
                                }
                            }
                        }
                    }
                }
            }
            putJsonObject("generationConfig") { put("responseMimeType", "application/json") }
        }.toString()

    /** Extracts the products from a successful generateContent response body. */
    fun parseResponse(body: String): List<AiProduct> {
        val parts: JsonArray = runCatching {
            json.parseToJsonElement(body).jsonObject.getValue("candidates").jsonArray[0]
                .jsonObject.getValue("content").jsonObject.getValue("parts").jsonArray
        }.getOrElse { throw IllegalStateException("La IA no devolvió una respuesta. Intenta de nuevo.") }

        val text = parts.joinToString("") { part ->
            (part as? JsonObject)
                ?.takeUnless { it["thought"]?.jsonPrimitive?.content == "true" }
                ?.get("text")?.jsonPrimitive?.content.orEmpty()
        }
        return parseProducts(text)
    }

    fun parseProducts(text: String): List<AiProduct> {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        val response = runCatching {
            json.decodeFromString(AiResponse.serializer(), text.substring(start, end + 1))
        }.getOrElse { throw IllegalStateException("La respuesta de la IA no se pudo leer. Intenta de nuevo.") }
        return response.products.filter { it.name.isNotBlank() }
    }

    /** Human readable message for a failed HTTP call. */
    fun errorMessage(status: Int, body: String): String {
        val detail = runCatching {
            json.parseToJsonElement(body).jsonObject.getValue("error").jsonObject
                .getValue("message").jsonPrimitive.content
        }.getOrDefault("")
        return when {
            status == 400 && detail.contains("API key", ignoreCase = true) -> "La clave de Gemini no es válida"
            status == 401 || status == 403 -> "Google rechazó la clave. Revisa que esté activa"
            status == 429 -> "Llegaste al límite gratuito. Espera un momento o intenta mañana"
            status >= 500 -> "Gemini no está disponible ahora. Intenta de nuevo"
            else -> "Error de Gemini ($status). ${detail.take(160)}".trim()
        }
    }
}
