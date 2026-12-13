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
    val groups: List<DraftGroup>,
    /** Set when this draft changes a product that is already in the menu. */
    val existingId: String? = null,
    /** How that product looks today, to show the difference. */
    val before: DraftProduct? = null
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

fun priceText(value: Double?): String = when {
    value == null || value < 0 -> ""
    value % 1.0 == 0.0 -> value.toLong().toString()
    else -> value.toString()
}

fun nameKey(value: String): String = value.trim().lowercase()

/** A product already in the menu, as an editable snapshot. */
data class ExistingProduct(val id: String, val draft: DraftProduct)

private fun toDraftGroups(groups: List<AiGroup>, previous: List<DraftGroup>): List<DraftGroup> =
    groups.filter { it.options.isNotEmpty() }.map { group ->
        val name = group.name.trim().ifBlank { "Opciones" }
        val old = previous.firstOrNull { nameKey(it.name) == nameKey(name) }
        DraftGroup(
            name = name,
            multiple = group.selectionType != "single_option",
            options = group.options.filter { it.name.isNotBlank() }.map { option ->
                // A missing extra price keeps the one the option already had.
                val oldPrice = old?.options?.firstOrNull { nameKey(it.name) == nameKey(option.name) }?.extraPrice
                DraftOption(option.name.trim(), priceText(option.extraPrice).ifBlank { oldPrice.orEmpty() })
            }
        )
    }

/** Applies the model's answer on top of [base]; whatever it leaves out stays as it was. */
private fun merge(base: DraftProduct, change: AiProduct): DraftProduct = base.copy(
    category = change.category.trim().ifBlank { base.category },
    emoji = change.emoji.trim().ifBlank { base.emoji }.take(8),
    name = change.name.trim().ifBlank { base.name }.take(120),
    description = change.description?.trim()?.take(500) ?: base.description,
    price = priceText(change.price).ifBlank { base.price },
    groups = change.groups?.let { toDraftGroups(it, base.groups) } ?: base.groups
)

/** The list sent to the model: pending drafts as D1.. and untouched menu products as E1.. */
fun promptProducts(drafts: List<DraftProduct>, existing: List<ExistingProduct>): List<AiProduct> {
    fun toAi(ref: String, draft: DraftProduct) = AiProduct(
        ref = ref,
        category = draft.category,
        emoji = draft.emoji,
        name = draft.name,
        description = draft.description,
        price = parsePrice(draft.price),
        groups = draft.groups.map { group ->
            AiGroup(
                name = group.name,
                selectionType = if (group.multiple) "multiple_checkboxes" else "single_option",
                options = group.options.map { AiOption(it.name, parsePrice(it.extraPrice) ?: 0.0) }
            )
        }
    )
    val pending = drafts.mapNotNull { it.existingId }.toSet()
    return drafts.mapIndexed { i, draft -> toAi("D${i + 1}", draft) } +
        existing.mapIndexedNotNull { i, item ->
            if (item.id in pending) null else toAi("E${i + 1}", item.draft)
        }
}

/** Returns the review list after the model's [changes]; [drafts] and [existing] are what it was sent. */
fun applyChanges(
    drafts: List<DraftProduct>,
    existing: List<ExistingProduct>,
    changes: List<AiProduct>
): List<DraftProduct> {
    val result = drafts.toMutableList()
    for (change in changes) {
        val ref = change.ref.trim().uppercase()
        val number = ref.drop(1).toIntOrNull()?.minus(1) ?: -1
        val draftIndex = if (ref.startsWith("D") && number in drafts.indices) number else -1
        val target = if (ref.startsWith("E")) existing.getOrNull(number) else null
        when {
            draftIndex >= 0 -> result[draftIndex] = merge(result[draftIndex], change).copy(include = true)
            target != null -> {
                val updated = merge(target.draft, change).copy(
                    include = true, alreadyExists = false, existingId = target.id, before = target.draft
                )
                val at = result.indexOfFirst { it.existingId == target.id }
                if (at >= 0) result[at] = updated
                else if (describeChanges(target.draft, updated).isNotEmpty()) result.add(updated)
            }
            change.name.isNotBlank() -> {
                val category = change.category.trim().ifBlank { "General" }
                // Same name without a ref is a repeat (for example, read again from a photo).
                val exists = existing.any {
                    nameKey(it.draft.category) == nameKey(category) && nameKey(it.draft.name) == nameKey(change.name)
                }
                val blank = DraftProduct(!exists, exists, category, "🍽️", "", "", "", emptyList())
                result.add(merge(blank, change).copy(category = category))
            }
        }
    }
    return result
}

/** Human readable differences; empty when nothing really changes. */
fun describeChanges(before: DraftProduct, after: DraftProduct): List<String> {
    val lines = mutableListOf<String>()
    fun field(label: String, old: String, new: String) {
        if (old.trim() != new.trim()) lines += "$label: ${old.ifBlank { "—" }} → ${new.ifBlank { "—" }}"
    }
    field("Nombre", before.name, after.name)
    field("Categoría", before.category, after.category)
    if (parsePrice(before.price) != parsePrice(after.price)) lines += "Precio: ${before.price} → ${after.price}"
    field("Qué tiene", before.description, after.description)

    fun options(draft: DraftProduct) = draft.groups.flatMap { group ->
        group.options.filter { it.name.isNotBlank() }.map { option ->
            val extra = parsePrice(option.extraPrice) ?: 0.0
            "${group.name}: ${option.name}" + if (extra > 0) " (+${priceText(extra)})" else ""
        }
    }
    val old = options(before)
    val new = options(after)
    (old - new.toSet()).forEach { lines += "Quita $it" }
    (new - old.toSet()).forEach { lines += "Agrega $it" }
    after.groups.forEach { group ->
        val previous = before.groups.firstOrNull { nameKey(it.name) == nameKey(group.name) }
        if (previous != null && previous.multiple != group.multiple) {
            lines += "${group.name}: ahora se elige " + if (group.multiple) "varias" else "una"
        }
    }
    return lines
}
