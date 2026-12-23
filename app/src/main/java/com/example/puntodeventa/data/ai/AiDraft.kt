package com.example.puntodeventa.data.ai

import com.example.puntodeventa.data.model.Drawing
import com.example.puntodeventa.data.model.InventoryDraft
import com.example.puntodeventa.data.model.StockMode
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.Pantry
import com.example.puntodeventa.data.model.SupplyUse
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.quantityText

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
    val before: DraftProduct? = null,
    /** Removes [existingId], or the whole [category] when [deletesCategory]. */
    val delete: Boolean = false,
    val active: Boolean = true,
    val inventory: InventoryDraft = InventoryDraft(),
    val sellsParts: Boolean = false
) {
    val deletesCategory: Boolean get() = delete && existingId == null

    /** A price is mandatory; extras may be left empty (no extra charge). */
    val isComplete: Boolean
        get() = delete || (inventory.error == null && name.isNotBlank() && category.isNotBlank() && parsePrice(price) != null &&
            groups.all { group -> group.options.all { it.extraPrice.isBlank() || parsePrice(it.extraPrice) != null } })
}

data class DraftGroup(val name: String, val multiple: Boolean, val options: List<DraftOption>)

data class DraftOption(val name: String, val extraPrice: String)

fun parsePrice(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..999_999.99 }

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

/** The inventory the model proposes; what it does not say is left empty for the user to type. (spec 21, Req 4) */
private fun mergeInventory(base: InventoryDraft, change: AiInventory?, pantry: Pantry): InventoryDraft =
    when (change?.mode?.trim()?.lowercase()) {
        "none" -> InventoryDraft()
        "product" -> {
            val old = if (base.mode == StockMode.PRODUCT) base else InventoryDraft(mode = StockMode.PRODUCT)
            old.copy(
                unit = StockUnit.parse(change.unit, pantry.units) ?: old.unit,
                stockText = change.stock?.let(::quantityText) ?: old.stockText,
                perSaleText = change.perSale?.let(::quantityText) ?: old.perSaleText
            )
        }
        "recipe" -> if (change.supplies == null) base else InventoryDraft(
            mode = StockMode.RECIPE,
            uses = change.supplies.filter { it.name.isNotBlank() }.map { supply ->
                val typed = StockUnit.parse(supply.unit, pantry.units)
                val known = pantry.supplies.firstOrNull { nameKey(it.name) == nameKey(supply.name) }
                // One already in this review but not saved yet keeps its unit too.
                val counted = known?.unit
                    ?: base.uses.firstOrNull { nameKey(it.name) == nameKey(supply.name) }?.unit
                    // Bought by the kilo or the liter, spent by the gram or the milliliter.
                    ?: typed?.bought
                    ?: StockUnit.PIECE
                val fits = typed == null || typed.measure == counted.measure
                SupplyUse(
                    name = known?.name ?: supply.name.trim().take(60),
                    unit = counted,
                    amountText = supply.amount?.takeIf { fits }?.let(::quantityText).orEmpty(),
                    amountUnit = typed?.takeIf { fits } ?: counted,
                    supplyId = known?.id
                )
            }
        )
        else -> base
    }

private fun toAi(inventory: InventoryDraft): AiInventory? = when (inventory.mode) {
    StockMode.NONE -> null
    StockMode.PRODUCT -> AiInventory(
        "product", inventory.unit.short, parseQuantity(inventory.stockText), parseQuantity(inventory.perSaleText)
    )
    StockMode.RECIPE -> AiInventory(
        "recipe",
        supplies = inventory.uses.map { AiSupply(it.name, it.amountUnit.short, parseQuantity(it.amountText)) }
    )
}

/** Applies the model's answer on top of [base]; whatever it leaves out stays as it was. */
private fun merge(base: DraftProduct, change: AiProduct, pantry: Pantry): DraftProduct = base.copy(
    category = change.category.trim().ifBlank { base.category },
    emoji = Drawing.fromTags(change.emoji).trim().ifBlank { base.emoji }.take(8),
    name = change.name.trim().ifBlank { base.name }.take(120),
    description = change.description?.trim()?.take(500) ?: base.description,
    price = priceText(change.price).ifBlank { base.price },
    groups = change.groups?.let { toDraftGroups(it, base.groups) } ?: base.groups,
    delete = change.delete ?: base.delete,
    active = change.active ?: base.active,
    inventory = mergeInventory(base.inventory, change.inventory, pantry),
    sellsParts = change.parts ?: base.sellsParts
)

/** The list sent to the model: pending drafts as D1.. and untouched menu products as E1.. */
fun promptProducts(drafts: List<DraftProduct>, existing: List<ExistingProduct>): List<AiProduct> {
    fun toAi(ref: String, draft: DraftProduct) = AiProduct(
        ref = ref,
        category = draft.category,
        emoji = Drawing.toTags(draft.emoji),
        name = draft.name,
        description = draft.description,
        price = parsePrice(draft.price),
        groups = draft.groups.map { group ->
            AiGroup(
                name = group.name,
                selectionType = if (group.multiple) "multiple_checkboxes" else "single_option",
                options = group.options.map { AiOption(it.name, parsePrice(it.extraPrice) ?: 0.0) }
            )
        },
        delete = if (draft.delete) true else null,
        active = draft.active,
        inventory = toAi(draft.inventory),
        parts = if (draft.sellsParts) true else null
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
    changes: List<AiProduct>,
    pantry: Pantry = Pantry()
): List<DraftProduct> {
    val result = drafts.toMutableList()
    val dropped = mutableSetOf<Int>()
    for (change in changes) {
        val ref = change.ref.trim().uppercase()
        val number = ref.drop(1).toIntOrNull()?.minus(1) ?: -1
        val draftIndex = if (ref.startsWith("D") && number in drafts.indices) number else -1
        val target = if (ref.startsWith("E")) existing.getOrNull(number) else null
        when {
            draftIndex >= 0 -> {
                val old = result[draftIndex]
                val updated = merge(old, change, pantry).copy(include = true)
                // Deleting something not saved yet, or taking a category deletion back, just drops the card.
                if ((change.delete == true && old.existingId == null) || (old.deletesCategory && change.delete == false)) {
                    dropped += draftIndex
                } else {
                    result[draftIndex] = updated
                }
            }
            target != null && change.delete == true -> {
                val removal = target.draft.copy(
                    include = true, delete = true, existingId = target.id, before = target.draft
                )
                val at = result.indexOfFirst { it.existingId == target.id }
                if (at >= 0) result[at] = removal else result.add(removal)
            }
            change.delete == true -> {
                val category = change.category.trim()
                val repeated = result.any { it.deletesCategory && nameKey(it.category) == nameKey(category) }
                if (change.name.isBlank() && category.isNotBlank() && !repeated) {
                    result.add(DraftProduct(true, false, category, "", "", "", "", emptyList(), delete = true))
                }
            }
            target != null -> {
                val updated = merge(target.draft, change, pantry).copy(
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
                val blank = DraftProduct(!exists, exists, category, "📦", "", "", "", emptyList())
                result.add(merge(blank, change, pantry).copy(category = category))
            }
        }
    }
    return result.filterIndexed { index, _ -> index !in dropped }
}

/** Human readable differences; empty when nothing really changes. */
fun describeChanges(before: DraftProduct, after: DraftProduct): List<String> {
    val lines = mutableListOf<String>()
    fun field(label: String, old: String, new: String) {
        if (old.trim() != new.trim()) lines += "$label: ${old.ifBlank { "—" }} → ${new.ifBlank { "—" }}"
    }
    if (after.delete) return listOf("Se elimina")
    if (before.active != after.active) lines += if (after.active) "Se activa" else "Se desactiva"
    if (before.sellsParts != after.sellsParts) lines += if (after.sellsParts) "Se puede vender por partes" else "Ya no se vende por partes"
    field("Nombre", before.name, after.name)
    field("Categoría", before.category, after.category)
    if (parsePrice(before.price) != parsePrice(after.price)) lines += "Precio: ${before.price} → ${after.price}"
    field("Qué tiene", before.description, after.description)
    field("Inventario", before.inventory.summary, after.inventory.summary)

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
