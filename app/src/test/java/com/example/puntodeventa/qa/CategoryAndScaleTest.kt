package com.example.puntodeventa.qa

import android.content.SharedPreferences
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.puntodeventa.data.json.CategoryDto
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.repository.CategoryRepository
import com.example.puntodeventa.data.repository.FakeCategoryDao
import com.example.puntodeventa.data.repository.ProductRepository
import com.example.puntodeventa.data.repository.UiScaleRepository
import com.example.puntodeventa.ui.common.emojisIn
import com.example.puntodeventa.ui.common.typedEmoji
import com.example.puntodeventa.ui.configuration.ConfigurationViewModel
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryAndScaleTest : StringSpec({

    val dispatcher = StandardTestDispatcher()
    beforeSpec { Dispatchers.setMain(dispatcher) }
    afterSpec { Dispatchers.resetMain() }

    val tacos = Category("c1", "Tacos", "m")
    val tortas = Category("c2", "Tortas", "m", "🥪")

    suspend fun screen(repository: CategoryRepository): ConfigurationViewModel {
        val products = mockk<ProductRepository>()
        every { products.getProductsByCategory(any()) } returns flowOf(emptyList())
        return ConfigurationViewModel(repository, products, mockk(relaxed = true), "m")
            .also { dispatcher.scheduler.advanceUntilIdle() }
    }

    suspend fun stored() = CategoryRepository(FakeCategoryDao()).apply {
        insert(tacos)
        insert(tortas)
    }

    // ── Editing a category ──────────────────────────────────────────────────

    "a category gets a new name and emoji, and the screen shows them at once" {
        val repository = stored()
        val vm = screen(repository)
        vm.selectCategory(tacos)

        vm.updateCategory(tacos, "  Taquitos ", "🌮") shouldBe null
        dispatcher.scheduler.advanceUntilIdle()

        val edited = Category("c1", "Taquitos", "m", "🌮")
        repository.getCategoriesByMenu("m").first().toSet() shouldBe setOf(edited, tortas)
        vm.uiState.value.selectedCategory shouldBe edited
        edited.label shouldBe "🌮 Taquitos"
    }

    "the emoji can be removed, and only the emoji can change" {
        val repository = stored()
        val vm = screen(repository)
        vm.updateCategory(tortas, "Tortas", "") shouldBe null
        dispatcher.scheduler.advanceUntilIdle()

        val edited = repository.getCategoriesByMenu("m").first().single { it.id == "c2" }
        edited shouldBe tortas.copy(emoji = "")
        edited.label shouldBe "Tortas"
    }

    "an empty or repeated name is refused and nothing is saved" {
        val repository = stored()
        val vm = screen(repository)
        vm.updateCategory(tacos, "   ", "🌮") shouldNotBe null
        vm.updateCategory(tacos, " TORTAS", "🌮") shouldNotBe null
        dispatcher.scheduler.advanceUntilIdle()

        repository.getCategoriesByMenu("m").first() shouldBe listOf(tacos, tortas)
    }

    "a database error is shown instead of closing the app" {
        val repository = mockk<CategoryRepository>()
        every { repository.getCategoriesByMenu("m") } returns flowOf(listOf(tacos))
        coEvery { repository.insert(any()) } throws IllegalStateException("disco lleno")
        val vm = screen(repository)
        vm.updateCategory(tacos, "Taquitos", "")
        dispatcher.scheduler.advanceUntilIdle()

        vm.uiState.value.error.orEmpty() shouldContain "disco lleno"
    }

    // ── Typing an emoji ─────────────────────────────────────────────────────

    "only whole emojis are taken from what is typed" {
        emojisIn("Tacos 123 ñ * 肉").shouldBeEmpty()
        emojisIn("a🌮b❤️ 👨‍🍳🇲🇽1️⃣👍🏽") shouldBe listOf("🌮", "❤️", "👨‍🍳", "🇲🇽", "1️⃣", "👍🏽")
    }

    "the box keeps the newest emoji, wherever it was typed" {
        typedEmoji("🌮", "") shouldBe "🌮"
        typedEmoji("🌮🍔", "🌮") shouldBe "🍔"
        typedEmoji("🍔🌮", "🌮") shouldBe "🍔"
        typedEmoji("🌮x", "🌮") shouldBe "🌮"
        typedEmoji("x", "") shouldBe ""
        typedEmoji("", "🌮") shouldBe ""
    }

    // ── Old data ────────────────────────────────────────────────────────────

    "updating the database only adds a column" {
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        AppDatabase.MIGRATION_5_6.migrate(db)
        verify(exactly = 1) { db.execSQL("ALTER TABLE categories ADD COLUMN emoji TEXT NOT NULL DEFAULT ''") }
        verify(exactly = 1) { db.execSQL(any()) }
    }

    "a copy saved before categories had an emoji still loads, and a new one keeps it" {
        val old = Json.decodeFromString(CategoryDto.serializer(), """{"id":"c","name":"Tacos","products":[]}""")
        old.emoji shouldBe ""
        val new = old.copy(emoji = "🌮")
        Json.decodeFromString(CategoryDto.serializer(), Json.encodeToString(CategoryDto.serializer(), new)) shouldBe new
    }

    // ── Size of the app ─────────────────────────────────────────────────────

    "the size is remembered and never leaves the safe range" {
        var stored: Int? = null
        val prefs = mockk<SharedPreferences>()
        val editor = mockk<SharedPreferences.Editor>()
        every { prefs.getInt(any(), any()) } answers { stored ?: secondArg() }
        every { prefs.edit() } returns editor
        every { editor.putInt(any(), any()) } answers { stored = secondArg(); editor }
        every { editor.commit() } returns true
        val scale = UiScaleRepository(prefs)

        scale.percent shouldBe 100
        scale.percent = 120
        UiScaleRepository(prefs).percent shouldBe 120
        scale.percent = 900
        scale.percent shouldBe UiScaleRepository.MAX
        stored = -5
        scale.percent shouldBe UiScaleRepository.MIN
    }
})
