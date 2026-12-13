package com.example.puntodeventa.data.local

import androidx.room.withTransaction
import java.util.UUID

/**
 * Gives a new installation one empty menu with one category, the minimum needed to start adding
 * products. No sample products: each business loads its own catalog.
 */
class DatabaseSeeder {

    private fun deterministicId(namespace: String, name: String): String =
        UUID.nameUUIDFromBytes("$namespace:$name".toByteArray(Charsets.UTF_8)).toString()

    /**
     * If menu_items has rows, returns immediately (no-op). Otherwise inserts the initial menu and
     * category in a single transaction.
     */
    suspend fun seedIfEmpty(database: AppDatabase) {
        val cursor = database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM menu_items")
        val count = cursor.use {
            it.moveToFirst()
            it.getInt(0)
        }
        if (count > 0) return

        val menuId = deterministicId("menu", "Mi Negocio")
        database.withTransaction {
            database.menuItemDao().insert(MenuItemEntity(id = menuId, emoji = "🛒", name = "Mi Negocio"))
            database.categoryDao().insert(
                CategoryEntity(deterministicId("category", "General"), "General", menuId)
            )
        }
    }
}
