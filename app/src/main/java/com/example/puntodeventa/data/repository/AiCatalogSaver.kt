package com.example.puntodeventa.data.repository

import androidx.room.withTransaction
import com.example.puntodeventa.data.ai.DraftProduct
import com.example.puntodeventa.data.ai.nameKey
import com.example.puntodeventa.data.ai.parsePrice
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.local.CategoryEntity
import com.example.puntodeventa.data.local.CustomizationGroupEntity
import com.example.puntodeventa.data.local.CustomizationOptionEntity
import com.example.puntodeventa.data.local.ProductEntity
import com.example.puntodeventa.data.local.SelectionType
import java.util.UUID

/** Adds reviewed AI products to a menu. It only inserts: nothing existing is changed or removed. */
class AiCatalogSaver(private val database: AppDatabase) {

    /** Category name key to product name keys, for one menu. */
    suspend fun existingProducts(menuId: String): Map<String, Set<String>> =
        database.categoryDao().getCategoriesByMenuOnce(menuId)
            .groupBy { nameKey(it.name) }
            .mapValues { (_, categories) ->
                categories.flatMap { database.productDao().getProductsByCategoryOnce(it.id) }
                    .map { nameKey(it.name) }
                    .toSet()
            }

    suspend fun categoryNames(menuId: String): List<String> =
        database.categoryDao().getCategoriesByMenuOnce(menuId).map { it.name }

    /** Returns how many products were added. */
    suspend fun add(menuId: String, drafts: List<DraftProduct>): Int = database.withTransaction {
        val categoryIds = database.categoryDao().getCategoriesByMenuOnce(menuId)
            .associate { nameKey(it.name) to it.id }
            .toMutableMap()
        val names = existingProducts(menuId).mapValues { it.value.toMutableSet() }.toMutableMap()
        var added = 0

        for (draft in drafts.filter { it.include && it.isComplete }) {
            val categoryKey = nameKey(draft.category)
            if (!names.getOrPut(categoryKey) { mutableSetOf() }.add(nameKey(draft.name))) continue

            val categoryId = categoryIds.getOrPut(categoryKey) {
                newId().also { database.categoryDao().insert(CategoryEntity(it, draft.category.trim(), menuId)) }
            }
            val productId = newId()
            database.productDao().insert(
                ProductEntity(
                    id = productId,
                    emoji = draft.emoji,
                    name = draft.name.trim(),
                    description = draft.description.trim(),
                    basePrice = parsePrice(draft.price)!!,
                    isActive = true,
                    categoryId = categoryId
                )
            )
            for (group in draft.groups) {
                val options = group.options.filter { it.name.isNotBlank() }
                if (options.isEmpty()) continue
                val groupId = newId()
                val type = if (group.multiple) SelectionType.MULTIPLE_CHECKBOXES else SelectionType.SINGLE_OPTION
                database.customizationGroupDao().insertInternal(
                    CustomizationGroupEntity(groupId, productId, group.name.trim(), type.value)
                )
                for (option in options) {
                    database.customizationOptionDao().insert(
                        CustomizationOptionEntity(newId(), groupId, option.name.trim(), parsePrice(option.extraPrice) ?: 0.0)
                    )
                }
            }
            added++
        }
        added
    }

    private fun newId() = UUID.randomUUID().toString()
}
