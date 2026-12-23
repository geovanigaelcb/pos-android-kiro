package com.example.puntodeventa.data.ai

import com.example.puntodeventa.data.model.Drawing
import com.example.puntodeventa.data.model.Pantry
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
    /** Reference of the product being changed ("E3", "D1"); empty for a new one. */
    val ref: String = "",
    val category: String = "",
    val emoji: String = "",
    val name: String = "",
    val description: String? = null,
    /** Null when the photo or text does not state a price; the user must type it. */
    val price: Double? = null,
    val groups: List<AiGroup>? = null,
    /** True to delete the product, or the whole category when there is no ref nor name. */
    val delete: Boolean? = null,
    /** False hides the product from the sales screen. */
    val active: Boolean? = null,
    /** Null leaves the inventory as it is. (spec 21, Req 4) */
    val inventory: AiInventory? = null,
    /** Whether half of one can be sold; null leaves it as it is. (spec 30, Req 1.6) */
    val parts: Boolean? = null
)

/** [mode] is "none", "product" or "recipe". */
@Serializable
data class AiInventory(
    val mode: String = "",
    val unit: String? = null,
    val stock: Double? = null,
    val perSale: Double? = null,
    val supplies: List<AiSupply>? = null
)

@Serializable
data class AiSupply(val name: String = "", val unit: String = "", val amount: Double? = null)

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
        Eres el asistente de un punto de venta (comida, material, ropa o lo que venda el negocio). A partir de las fotos y del texto del usuario,
        agregas productos nuevos y modificas o eliminas los de la lista "Productos actuales". Responde SOLO con JSON:
        {"products":[{"ref":"","category":"","emoji":"","name":"","description":"","price":null,
        "groups":[{"name":"","selectionType":"single_option","options":[{"name":"","extraPrice":null}]}],
        "delete":false,"active":null,"inventory":null,"parts":null}]}
        Reglas:
        - Devuelve SOLO los productos nuevos o los que cambian. Los demás no los incluyas.
        - Para cambiar un producto usa su "ref" y devuelve su estado final COMPLETO: nombre, precio,
          descripción y todos sus grupos, incluso lo que no cambia. Para uno nuevo deja "ref" vacío.
        - "Todos los tacos" o similar significa cada producto de la lista que corresponda.
        - Si piden un precio total o final, ese es price. Si piden un extra con costo, va en extraPrice.
        - Para eliminar un producto (solo si el usuario lo pide) devuelve {"ref":"<su ref>","delete":true}.
        - Para eliminar una categoría completa devuelve {"category":"<nombre exacto>","delete":true}, sin ref ni name.
        - Para cambiar de nombre una categoría, cambia la "category" de sus productos y elimina la anterior.
        - "active": false desactiva un producto (no se vende) y true lo activa. Si no lo piden, usa null.
        - Escribe en español. No inventes productos que no aparezcan.
        - price y extraPrice son números sin símbolo. Si no se ven ni se dicen, usa null. Nunca los inventes.
        - description: qué lleva el producto, solo si se ve o se dice; si no, "".
        - groups: ingredientes, sabores, tamaños o extras que el cliente puede elegir. Si no hay, [].
        - selectionType: "single_option" (elegir uno) o "multiple_checkboxes" (elegir varios).
        - Usa una de las categorías existentes cuando corresponda.
        - emoji: un emoji. Para material de construcción puedes usar uno de estos dibujos, escrito tal cual:
          ${Drawing.entries.joinToString(" ") { ":${it.tag}:" }}. Si no piden cambiarlo, devuelve el mismo.
        - parts: true si piden que se pueda vender por partes, mitades o fracciones; false para quitarlo; si no, null.
        - inventory: null si el usuario no habla de inventario, existencias ni recetas (así no cambia). Si lo pide:
          {"mode":"product","unit":"pieza","stock":24,"perSale":1} cuando se cuenta el producto tal cual (refrescos);
          {"mode":"recipe","supplies":[{"name":"Carne","unit":"g","amount":100}]} cuando cada venta gasta ingredientes;
          {"mode":"none"} para dejar de llevarlo. En una receta devuelve siempre todos sus ingredientes.
          Unidades: pieza, kg, g, ton (tonelada), L, ml, oz (onza líquida), gal, m³, m (metro), docena, paquete, caja, bolsa. También sirven las "Medidas propias".
          Usa el nombre exacto de los "Ingredientes existentes"
          cuando sea el mismo. No inventes existencias ni cantidades: si no se dicen, usa null.
    """.trimIndent()

    fun requestBody(
        userText: String,
        jpegBase64: List<String>,
        existingCategories: List<String>,
        currentProducts: List<AiProduct> = emptyList(),
        pantry: Pantry = Pantry()
    ): String =
        buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", PROMPT) }
                        addJsonObject {
                            put("text", "Categorías existentes: ${existingCategories.joinToString().ifBlank { "ninguna" }}")
                        }
                        val ownUnits = pantry.units.filter { it.isCustom }
                        if (ownUnits.isNotEmpty()) addJsonObject {
                            put("text", "Medidas propias: " + ownUnits.joinToString { unit ->
                                unit.label + unit.equals?.let { " (1 = $it)" }.orEmpty()
                            })
                        }
                        if (pantry.supplies.isNotEmpty()) addJsonObject {
                            put("text", "Ingredientes existentes: ${pantry.supplies.joinToString { "${it.name} (${it.unit.short})" }}")
                        }
                        if (currentProducts.isNotEmpty()) addJsonObject {
                            val list = json.encodeToString(AiResponse.serializer(), AiResponse(currentProducts))
                            put("text", "Productos actuales: $list")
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
        return response.products.filter {
            it.name.isNotBlank() || it.ref.isNotBlank() || (it.delete == true && it.category.isNotBlank())
        }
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
