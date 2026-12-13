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

        val added = AiCatalogSaver(database).save(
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

    @Test
    fun updatesAnApprovedProductAndReplacesItsOptions() = runBlocking {
        database.menuItemDao().insert(MenuItemEntity(id = "menu", emoji = "🌮", name = "Tacos"))
        database.categoryDao().insert(CategoryEntity("cat", "Tacos", "menu"))
        database.productDao().insert(ProductEntity("old", "🌮", "Taco de Bistec", "", 16.0, false, "cat"))
        val saver = AiCatalogSaver(database)
        val before = saver.existingProducts("menu").single()
        val change = before.draft.copy(
            price = "20",
            groups = listOf(DraftGroup("Extras", true, listOf(DraftOption("Queso", "5")))),
            existingId = before.id
        )

        assertEquals(1, saver.save("menu", listOf(change)))
        assertEquals(1, saver.save("menu", listOf(change.copy(price = "22"))))

        val product = database.productDao().getProductsByCategoryOnce("cat").single()
        assertEquals("old", product.id)
        assertEquals(22.0, product.basePrice, 0.0)
        assertEquals(false, product.isActive)
        val group = database.customizationGroupDao().getGroupsByProductOnce("old").single()
        assertEquals("Queso", database.customizationOptionDao().getOptionsByGroupOnce(group.id).single().optionName)
    }

    @Test
    fun deletesProductsAndCategoriesButKeepsMovedProducts() = runBlocking {
        database.menuItemDao().insert(MenuItemEntity(id = "menu", emoji = "🌮", name = "Tacos"))
        database.categoryDao().insert(CategoryEntity("cat", "Tacos", "menu"))
        database.categoryDao().insert(CategoryEntity("old-cat", "Vieja", "menu"))
        database.productDao().insert(ProductEntity("gone", "🌮", "Taco de Tripa", "", 16.0, true, "cat"))
        database.productDao().insert(ProductEntity("moved", "🌮", "Taco de Suadero", "", 16.0, true, "old-cat"))
        val saver = AiCatalogSaver(database)
        val existing = saver.existingProducts("menu").associateBy { it.id }

        val applied = saver.save(
            "menu",
            listOf(
                existing.getValue("gone").draft.copy(delete = true, existingId = "gone"),
                existing.getValue("moved").draft.copy(category = "Tacos", existingId = "moved"),
                draft("", "Vieja", "").copy(delete = true)
            )
        )

        assertEquals(3, applied)
        assertEquals(listOf("moved"), database.productDao().getProductsByCategoryOnce("cat").map { it.id })
        assertEquals(listOf("cat"), database.categoryDao().getCategoriesByMenuOnce("menu").map { it.id })
    }
}
