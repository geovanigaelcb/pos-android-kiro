package com.example.puntodeventa.data.model

import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.local.ProductGives
import com.example.puntodeventa.data.local.UseRow
import com.example.puntodeventa.data.repository.InventoryRepository
import com.example.puntodeventa.ui.common.EMOJI_GROUPS
import com.example.puntodeventa.ui.common.emojisIn
import com.example.puntodeventa.ui.common.searchEmojis
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import io.mockk.verify

/** Spec 31. */
class GivesAndDrawingsTest : StringSpec({

    "what is given is said the way people say it" {
        Gives(1.0, StockUnit.TON).text() shouldBe "1 tonelada"
        Gives(1.0, StockUnit.TON).text(0.5) shouldBe "1/2 tonelada (500 kg)"
        Gives(1.0, StockUnit.TON).text(0.1) shouldBe "0.1 toneladas (100 kg)"
        Gives(1.0, StockUnit.TON).text(2.0) shouldBe "2 toneladas"
        Gives(1.0, StockUnit.PIECE).text() shouldBe "1 pieza"
        Gives(50.0, StockUnit.KILO).text(3.0) shouldBe "150 kilos"
        Gives(7.0, StockUnit.CUBIC_METER).text() shouldBe "7 metros cúbicos"
        Gives(1.0, StockUnit.custom("u", "Viaje", null, 1.0)).text() shouldBe "1 Viaje"
    }

    "every built-in unit has a name for a single one" {
        StockUnit.entries.filter { it.singular == it.label }.shouldBeEmpty()
    }

    "what was told wins over the product's own count, and a recipe says nothing" {
        val uses = listOf(
            UseRow("cemento", "s1", "", "PIECE", 50.0, true, 1.0),
            UseRow("arena", "s2", "", "PIECE", 9.0, true, 1.0),
            UseRow("taco", "s3", "Carne", "KILO", 5.0, false, 0.1)
        )
        val gives = InventoryRepository.givesOf(listOf(ProductGives("arena", 1.0, "TON")), uses, StockUnit.entries)
        gives.mapValues { it.value.text() } shouldBe mapOf("cemento" to "1 pieza", "arena" to "1 tonelada")
    }

    "updating the database only adds two empty columns" {
        val db = mockk<SupportSQLiteDatabase>(relaxed = true)
        AppDatabase.MIGRATION_9_10.migrate(db)
        verify(exactly = 1) { db.execSQL("ALTER TABLE products ADD COLUMN givesAmount REAL") }
        verify(exactly = 1) { db.execSQL("ALTER TABLE products ADD COLUMN givesUnit TEXT") }
        verify(exactly = 2) { db.execSQL(any()) }
    }

    "each drawing keeps its own code, because it is saved with the products" {
        Drawing.entries.map { it.code.code } shouldBe (0xE100..0xE117).toList()
        Drawing.CEMENT.code shouldBe '\uE100'
        Drawing.MANHOLE.code shouldBe '\uE117'
    }

    "the AI reads and writes drawings by name" {
        Drawing.toTags(Drawing.CEMENT.text) shouldBe ":cemento:"
        Drawing.toTags("🌮") shouldBe "🌮"
        Drawing.fromTags(":Anillo:") shouldBe Drawing.RING.text
        Drawing.fromTags("🌮") shouldBe "🌮"
        Drawing.fromTags(":inventado:") shouldBe ""
    }

    "every choice is a single picture, fits in the product and is not repeated" {
        val all = EMOJI_GROUPS.flatMap { it.choices }
        all.filter { emojisIn(it.emoji) != listOf(it.emoji) || it.emoji.length > 8 || it.words.isBlank() }.shouldBeEmpty()
        EMOJI_GROUPS.forEach { group -> group.choices.groupBy { it.emoji }.filter { it.value.size > 1 }.keys.shouldBeEmpty() }
        all.groupBy { it.emoji }.filter { it.value.size > 1 }.keys.shouldBeEmpty()
        (all.size > 500) shouldBe true
    }

    "the search does not care about accents or capitals" {
        searchEmojis("CAMION").flatMap { it.choices }.map { it.emoji }.contains("🚚") shouldBe true
        searchEmojis("cemento").first().choices.first().emoji shouldBe Drawing.CEMENT.text
        searchEmojis("zzz").shouldBeEmpty()
    }
})
