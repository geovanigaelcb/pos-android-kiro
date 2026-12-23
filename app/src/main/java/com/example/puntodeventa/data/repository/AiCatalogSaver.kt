package com.example.puntodeventa.data.repository

import androidx.room.withTransaction
import com.example.puntodeventa.data.ai.DraftGroup
import com.example.puntodeventa.data.ai.DraftOption
import com.example.puntodeventa.data.ai.DraftProduct
import com.example.puntodeventa.data.ai.ExistingProduct
import com.example.puntodeventa.data.ai.describeChanges
import com.example.puntodeventa.data.ai.nameKey
import com.example.puntodeventa.data.ai.parsePrice
import com.example.puntodeventa.data.ai.priceText
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.local.CategoryEntity
import com.example.puntodeventa.data.local.CustomizationGroupEntity
import com.example.puntodeventa.data.local.CustomizationOptionEntity
import com.example.puntodeventa.data.local.ProductEntity
import com.example.puntodeventa.data.local.SelectionType
import java.util.UUID

/** Saves reviewed AI drafts into a menu: inserts new products and updates the ones the user approved. */
class AiCatalogSaver(private val database: AppDatabase) {

    private val inventory = InventoryRepository(database)

    suspend fun pantry() = inventory.pantryOnce()

    suspend fun saveUnit(unit: NewUnit) = inventory.saveUnit(unit)

    suspend fun categoryNames(menuId: String): List<String> =
        database.categoryDao().getCategoriesByMenuOnce(menuId).map { it.name }

    /** Every product of the menu with its options. */
    suspend fun existingProducts(menuId: String): List<ExistingProduct> = database.withTransaction {
        database.categoryDao().getCategoriesByMenuOnce(menuId).flatMap { category ->
            database.productDao().getProductsByCategoryOnce(category.id).map { product ->
                val groups = database.customizationGroupDao().getGroupsByProductOnce(product.id).map { group ->
                    DraftGroup(
                        name = group.groupName,
                        multiple = group.selectionType != SelectionType.SINGLE_OPTION.value,
                        options = database.customizationOptionDao().getOptionsByGroupOnce(group.id)
                            .map { DraftOption(it.optionName, priceText(it.extraPrice)) }
                    )
                }
                ExistingProduct(
                    product.id,
                    DraftProduct(
                        include = true, alreadyExists = false, category = category.name, emoji = product.emoji,
                        name = product.name, description = product.description,
                        price = priceText(product.basePrice), groups = groups, active = product.isActive,
                        inventory = inventory.load(product.id), sellsParts = product.sellsParts
                    )
                )
            }
        }
    }

    /** Returns how many changes (added, edited or deleted) were applied. */
    suspend fun save(menuId: String, drafts: List<DraftProduct>): Int = database.withTransaction {
        val categoryIds = database.categoryDao().getCategoriesByMenuOnce(menuId)
            .associate { nameKey(it.name) to it.id }
            .toMutableMap()
        val current = existingProducts(menuId)
        val names = current.map { nameKey(it.draft.category) to nameKey(it.draft.name) }.toMutableSet()

        suspend fun categoryId(name: String): String = categoryIds.getOrPut(nameKey(name)) {
            newId().also { database.categoryDao().insert(CategoryEntity(it, name.trim(), menuId)) }
        }

        var saved = 0
        val chosen = drafts.filter { it.include && it.isComplete }
        for (draft in chosen.filterNot { it.delete }) {
            if (draft.existingId == null) {
                if (!names.add(nameKey(draft.category) to nameKey(draft.name))) continue
                val productId = newId()
                database.productDao().insert(
                    ProductEntity(
                        id = productId,
                        emoji = draft.emoji,
                        name = draft.name.trim(),
                        description = draft.description.trim(),
                        basePrice = parsePrice(draft.price)!!,
                        isActive = draft.active,
                        categoryId = categoryId(draft.category),
                        sellsParts = draft.sellsParts
                    )
                )
                insertGroups(productId, draft.groups)
                inventory.save(productId, draft.inventory)
            } else {
                // Only products of this menu can be changed, and only if something really differs.
                val old = current.firstOrNull { it.id == draft.existingId } ?: continue
                if (describeChanges(old.draft, draft).isEmpty()) continue
                val stored = database.productDao()
                    .getProductsByCategoryOnce(categoryIds.getValue(nameKey(old.draft.category)))
                    .firstOrNull { it.id == old.id } ?: continue
                // Replacing the row may cascade to its options, so they are always written again.
                database.productDao().insert(
                    stored.copy(
                        emoji = draft.emoji,
                        name = draft.name.trim(),
                        description = draft.description.trim(),
                        basePrice = parsePrice(draft.price)!!,
                        isActive = draft.active,
                        categoryId = categoryId(draft.category),
                        sellsParts = draft.sellsParts
                    )
                )
                // The draft says nothing about what an option spends, so it keeps it. (spec 27, Req 2.2)
                val before = database.customizationGroupDao().getGroupsByProductOnce(old.id).flatMap { group ->
                    database.customizationOptionDao().getOptionsByGroupOnce(group.id)
                        .map { (nameKey(group.groupName) to nameKey(it.optionName)) to it }
                }.toMap()
                database.customizationGroupDao().getGroupsByProductOnce(old.id)
                    .forEach { database.customizationGroupDao().deleteById(it.id) }
                insertGroups(old.id, draft.groups, before)
                inventory.save(old.id, draft.inventory)
            }
            saved++
        }

        for (draft in chosen.filter { it.delete && !it.deletesCategory }) {
            // Only products of this menu can be deleted.
            val old = current.firstOrNull { it.id == draft.existingId } ?: continue
            database.productDao().deleteById(old.id)
            saved++
        }
        // Categories go last, so products moved out of them above survive the cascade.
        val stillUsed = chosen.filterNot { it.delete }.map { nameKey(it.category) }.toSet()
        for (draft in chosen.filter { it.deletesCategory }) {
            val key = nameKey(draft.category)
            if (key in stillUsed) continue
            val id = categoryIds.remove(key) ?: continue
            database.categoryDao().deleteById(id)
            saved++
        }
        saved
    }

    private suspend fun insertGroups(
        productId: String,
        groups: List<DraftGroup>,
        before: Map<Pair<String, String>, CustomizationOptionEntity> = emptyMap()
    ) {
        for (group in groups) {
            val options = group.options.filter { it.name.isNotBlank() }
            if (options.isEmpty()) continue
            val groupId = newId()
            val type = if (group.multiple) SelectionType.MULTIPLE_CHECKBOXES else SelectionType.SINGLE_OPTION
            database.customizationGroupDao().insertInternal(
                CustomizationGroupEntity(groupId, productId, group.name.trim(), type.value)
            )
            for (option in options) {
                val old = before[nameKey(group.name) to nameKey(option.name)]
                database.customizationOptionDao().insert(
                    CustomizationOptionEntity(
                        newId(), groupId, option.name.trim(), parsePrice(option.extraPrice) ?: 0.0,
                        supplyId = old?.supplyId, supplyAmount = old?.supplyAmount ?: 0.0
                    )
                )
            }
        }
    }

    private fun newId() = UUID.randomUUID().toString()
}
