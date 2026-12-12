package com.example.puntodeventa.data.ai

/** Editable review model. Prices stay as text until they are saved. */
data class DraftProduct(
    val include: Boolean,
    val alreadyExists: Boolean,
    val category: String,
    val emoji: String,
    val name: String,
    val description: String,
    val price: String,
    val groups: List<DraftGroup>
) {
    /** A price is mandatory; extras may be left empty (no extra charge). */
    val isComplete: Boolean
        get() = name.isNotBlank() && category.isNotBlank() && parsePrice(price) != null &&
            groups.all { group -> group.options.all { it.extraPrice.isBlank() || parsePrice(it.extraPrice) != null } }
}

data class DraftGroup(val name: String, val multiple: Boolean, val options: List<DraftOption>)

data class DraftOption(val name: String, val extraPrice: String)

fun parsePrice(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0.0 && it.isFinite() }

private fun priceText(value: Double?): String = when {
    value == null || value < 0 -> ""
    value % 1.0 == 0.0 -> value.toLong().toString()
    else -> value.toString()
}

fun nameKey(value: String): String = value.trim().lowercase()

/** [existing] maps a category name key to the name keys of its products. */
fun toDrafts(products: List<AiProduct>, existing: Map<String, Set<String>>): List<DraftProduct> =
    products.map { product ->
        val category = product.category.trim().ifBlank { "General" }
        val exists = nameKey(product.name) in existing[nameKey(category)].orEmpty()
        DraftProduct(
            include = !exists,
            alreadyExists = exists,
            category = category,
            emoji = product.emoji.trim().ifBlank { "🍽️" }.take(8),
            name = product.name.trim().take(120),
            description = product.description.trim().take(500),
            price = priceText(product.price),
            groups = product.groups.filter { it.options.isNotEmpty() }.map { group ->
                DraftGroup(
                    name = group.name.trim().ifBlank { "Opciones" },
                    multiple = group.selectionType != "single_option",
                    options = group.options.filter { it.name.isNotBlank() }
                        .map { DraftOption(it.name.trim(), priceText(it.extraPrice)) }
                )
            }
        )
    }
