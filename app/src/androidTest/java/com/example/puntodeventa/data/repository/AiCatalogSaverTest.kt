package com.example.puntodeventa.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.puntodeventa.data.ai.DraftGroup
import com.example.puntodeventa.data.ai.DraftOption
import com.example.puntodeventa.data.ai.DraftProduct
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.local.CategoryEntity
import com.example.puntodeventa.data.local.MenuItemEntity
import com.example.puntodeventa.data.local.ProductEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AiCatalogSaverTest {

    private val database = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        AppDatabase::class.java
    ).build()

    @After
    fun close() = database.close()

    private fun draft(name: String, category: String, price: String) = DraftProduct(
        include = true, alreadyExists = false, category = category, emoji = "🌮", name = name,
        description = "", price = price,
        groups = listOf(DraftGroup("Extras", true, listOf(DraftOption("Queso", "5"), DraftOption("", ""))))
    )

    @Test
    fun addsWithoutChangingExistingProducts() = runBlocking {
        database.menuItemDao().insert(MenuItemEntity(id = "menu", emoji = "🌮", name = "Tacos"))
        database.categoryDao().insert(CategoryEntity("cat", "Tacos", "menu"))
        database.productDao().insert(ProductEntity("old", "🌮", "Taco de Bistec", "", 16.0, true, "cat"))

        val added = AiCatalogSaver(database).add(
            "menu",
            listOf(
                draft("taco de bistec", "tacos", "99"),
                draft("Taco de Pastor", "TACOS", "18"),
                draft("Agua", "Bebidas", "12"),
                draft("Sin precio", "Bebidas", "")
            )
        )

        assertEquals(2, added)
        val products = database.productDao().getProductsByCategoryOnce("cat")
        assertEquals(2, products.size)
        assertEquals(16.0, products.first { it.id == "old" }.basePrice, 0.0)
        assertEquals(2, database.categoryDao().getCategoriesByMenuOnce("menu").size)
        val pastor = products.first { it.name == "Taco de Pastor" }
        val group = database.customizationGroupDao().getGroupsByProductOnce(pastor.id).single()
        assertEquals(1, database.customizationOptionDao().getOptionsByGroupOnce(group.id).size)
    }
}
