package com.example.puntodeventa.data.model

import com.example.puntodeventa.data.ai.AiCatalogProtocol
import com.example.puntodeventa.data.ai.AiInventory
import com.example.puntodeventa.data.ai.AiProduct
import com.example.puntodeventa.data.ai.AiSupply
import com.example.puntodeventa.data.ai.applyChanges
import com.example.puntodeventa.data.ai.describeChanges
import com.example.puntodeventa.data.json.InventoryUseDto
import com.example.puntodeventa.data.json.ProductDto
import com.example.puntodeventa.data.local.UseRow
import com.example.puntodeventa.data.repository.CatalogJsonRepository
import com.example.puntodeventa.data.repository.InventoryRepository
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain

class InventoryTest : StringSpec({

    val meat = SupplyOption("s1", "Carne", StockUnit.KILO)

    "grams go into kilos and milliliters into liters, but pieces do not go into kilos" {
        StockUnit.GRAM.convert(100.0, StockUnit.KILO)!! shouldBe (0.1 plusOrMinus 1e-9)
        StockUnit.LITER.convert(1.5, StockUnit.MILLILITER) shouldBe 1500.0
        StockUnit.PIECE.convert(1.0, StockUnit.KILO) shouldBe null
        StockUnit.PACK.convert(1.0, StockUnit.BOX) shouldBe null
    }

    "a unit is understood however it is written" {
        for ((text, unit) in listOf(
            "kg" to StockUnit.KILO, "Kilos" to StockUnit.KILO, "kilo" to StockUnit.KILO, "gr." to StockUnit.GRAM,
            "Pieza" to StockUnit.PIECE, "PZA" to StockUnit.PIECE, "L" to StockUnit.LITER, "litros" to StockUnit.LITER,
            "ml" to StockUnit.MILLILITER, "caja" to StockUnit.BOX, "bolsas" to StockUnit.BAG, "paquete" to StockUnit.PACK
        )) StockUnit.parse(text) shouldBe unit
        for ((text, unit) in listOf(
            "m3" to StockUnit.CUBIC_METER, "m³" to StockUnit.CUBIC_METER, "Metro cúbico" to StockUnit.CUBIC_METER,
            "metros cubicos" to StockUnit.CUBIC_METER, "metros" to StockUnit.METER, "m" to StockUnit.METER,
            "docena" to StockUnit.DOZEN, "galón" to StockUnit.GALLON, "galones" to StockUnit.GALLON,
            "oz" to StockUnit.FLUID_OUNCE, "onzas" to StockUnit.FLUID_OUNCE
        )) StockUnit.parse(text) shouldBe unit
        StockUnit.parse("costal") shouldBe null
        StockUnit.parse(null) shouldBe null
    }

    "quantities have no useless decimals" {
        quantityText(5.0) shouldBe "5"
        quantityText(100.0) shouldBe "100"
        quantityText(0.1 + 0.2) shouldBe "0.3"
        quantityText(-0.0001) shouldBe "0"
        cleanQuantity("1,5kg") shouldBe "1.5"
        cleanQuantity("1.2.3") shouldBe "1.23"
        cleanQuantity("-3") shouldBe "-3"
    }

    "what is missing is said before saving" {
        InventoryDraft().error shouldBe null
        InventoryDraft(StockMode.PRODUCT).error shouldNotBe null
        InventoryDraft(StockMode.PRODUCT, stockText = "0").error shouldBe null
        InventoryDraft(StockMode.PRODUCT, stockText = "5", perSaleText = "0").error shouldNotBe null
        InventoryDraft(StockMode.RECIPE).error shouldNotBe null
        val use = SupplyUse("Carne", StockUnit.KILO, "100", StockUnit.GRAM)
        InventoryDraft(StockMode.RECIPE, uses = listOf(use)).error shouldBe null
        InventoryDraft(StockMode.RECIPE, uses = listOf(use, use.copy(name = "carne "))).error shouldNotBe null
    }

    "a recipe opens with the amount the way people say it" {
        val draft = InventoryRepository.draftOf(listOf(UseRow("p", "s1", "Carne", "KILO", 5.0, false, 0.1)))
        draft.mode shouldBe StockMode.RECIPE
        draft.uses.single().amountText shouldBe "100"
        draft.uses.single().amountUnit shouldBe StockUnit.GRAM
        draft.uses.single().amount!! shouldBe (0.1 plusOrMinus 1e-9)
    }

    "a count that nobody touched is not written again" {
        val draft = InventoryRepository.draftOf(listOf(UseRow("p", "o", "", "PIECE", 24.0, true, 1.0)))
        draft.mode shouldBe StockMode.PRODUCT
        draft.stockEdited shouldBe false
        draft.copy(stockText = "30").stockEdited shouldBe true
    }

    // ── AI (Req 4) ──────────────────────────────────────────────────────────

    "the AI uses the supplies that exist and buys the new ones by the kilo" {
        val answer = AiProduct(
            category = "Tacos", name = "Taco", price = 20.0,
            inventory = AiInventory("recipe", supplies = listOf(
                AiSupply("carne", "g", 100.0), AiSupply("Queso", "g", 30.0), AiSupply("Tortilla", "pieza", null)
            ))
        )
        val draft = applyChanges(emptyList(), emptyList(), listOf(answer), Pantry(listOf(meat))).single()
        val (first, cheese, tortilla) = draft.inventory.uses
        first.supplyId shouldBe "s1"
        first.name shouldBe "Carne"
        cheese.unit shouldBe StockUnit.KILO
        cheese.amountUnit shouldBe StockUnit.GRAM
        // It does not make up amounts: the user has to fill it in.
        tortilla.amountText shouldBe ""
        draft.isComplete shouldBe false
    }

    "the AI leaves the inventory alone unless it is asked" {
        val counted = AiProduct(category = "Bebidas", name = "Coca", price = 25.0, inventory = AiInventory("product", "pieza", 24.0))
        val first = applyChanges(emptyList(), emptyList(), listOf(counted))
        first.single().inventory.summary shouldBe "hay 24 pza, gasta 1 por venta"
        val second = applyChanges(first, emptyList(), listOf(AiProduct(ref = "D1", price = 30.0)))
        second.single().inventory shouldBe first.single().inventory
        val third = applyChanges(second, emptyList(), listOf(AiProduct(ref = "D1", inventory = AiInventory("none"))))
        third.single().inventory.mode shouldBe StockMode.NONE
        describeChanges(second.single(), third.single()).joinToString() shouldContain "Inventario"
    }

    "the AI is told which supplies exist" {
        AiCatalogProtocol.requestBody("x", emptyList(), emptyList(), pantry = Pantry(listOf(meat))) shouldContain "Carne (kg)"
    }

    // ── The user's own units (spec 22) ──────────────────────────────────────

    val bucket = StockUnit.custom("u1", "Cubeta", StockUnit.LITER, 19.0)
    val dozen = StockUnit.custom("u2", "Docena", StockUnit.PIECE, 12.0)
    val cube = StockUnit.custom("u3", "Pieza cúbica", null, 1.0)
    val units = StockUnit.with(listOf(bucket, dozen, cube))

    "a unit of the user converts into the ones it equals" {
        bucket.convert(2.0, StockUnit.LITER) shouldBe 38.0
        StockUnit.MILLILITER.convert(950.0, bucket)!! shouldBe (0.05 plusOrMinus 1e-9)
        dozen.convert(2.0, StockUnit.PIECE) shouldBe 24.0
        bucket.convert(1.0, StockUnit.KILO) shouldBe null
        bucket.equals shouldBe "19 L"
        units.compatibleWith(StockUnit.LITER) shouldBe listOf(
            StockUnit.LITER, StockUnit.MILLILITER, StockUnit.FLUID_OUNCE, StockUnit.GALLON, StockUnit.CUBIC_METER, bucket
        )
    }

    // ── Cubic meter and four more (spec 29) ─────────────────────────────────

    "the new units convert into the ones people already use" {
        StockUnit.CUBIC_METER.convert(2.0, StockUnit.LITER) shouldBe 2000.0
        StockUnit.TON.convert(1.5, StockUnit.KILO) shouldBe 1500.0
        StockUnit.KILO.convert(50.0, StockUnit.TON) shouldBe 0.05
        StockUnit.parse("Tonelada") shouldBe StockUnit.TON
        StockUnit.TON.small shouldBe StockUnit.KILO
        StockUnit.TON.bought shouldBe StockUnit.TON
        StockUnit.DOZEN.convert(3.0, StockUnit.PIECE) shouldBe 36.0
        StockUnit.GALLON.convert(1.0, StockUnit.LITER)!! shouldBe (3.785 plusOrMinus 0.001)
        StockUnit.FLUID_OUNCE.convert(8.0, StockUnit.MILLILITER)!! shouldBe (236.588 plusOrMinus 0.001)
        StockUnit.METER.convert(1.0, StockUnit.CUBIC_METER) shouldBe null
        readableAmount(0.05, StockUnit.CUBIC_METER).let { (amount, unit) ->
            amount shouldBe (50.0 plusOrMinus 1e-9)
            unit shouldBe StockUnit.LITER
        }
    }

    "a unit the user already had with the same name is not shown twice" {
        units.filter { it.label.startsWith("Docena") } shouldBe listOf(dozen)
        StockUnit.with(emptyList()) shouldBe StockUnit.entries
        // Something already counted in the one of the app is still understood.
        StockUnit.of("DOZEN", units) shouldBe StockUnit.DOZEN
    }

    "the AI still buys milk by the liter and eggs by the piece" {
        val answer = AiProduct(category = "Café", name = "Latte", price = 50.0, inventory = AiInventory(
            "recipe", supplies = listOf(AiSupply("Leche", "oz", 8.0), AiSupply("Huevo", "docena", 1.0))
        ))
        val (milk, egg) = applyChanges(emptyList(), emptyList(), listOf(answer)).single().inventory.uses
        milk.unit shouldBe StockUnit.LITER
        milk.amount!! shouldBe (0.2366 plusOrMinus 0.0001)
        egg.unit shouldBe StockUnit.PIECE
        egg.amount shouldBe 12.0
    }

    "a unit that equals nothing only goes with itself" {
        cube.convert(3.0, cube) shouldBe 3.0
        cube.convert(3.0, StockUnit.PIECE) shouldBe null
        cube.small shouldBe cube
        units.compatibleWith(cube) shouldBe listOf(cube)
    }

    "a recipe of something counted in buckets is read in milliliters" {
        val draft = InventoryRepository.draftOf(listOf(UseRow("p", "s", "Salsa", "u1", 1.0, false, 0.05)), units)
        draft.uses.single().amountUnit shouldBe StockUnit.MILLILITER
        draft.uses.single().amountText shouldBe "950"
    }

    "the AI knows the units of the user" {
        val pantry = Pantry(units = units)
        AiCatalogProtocol.requestBody("x", emptyList(), emptyList(), pantry = pantry) shouldContain "Cubeta (1 = 19 L)"
        val answer = AiProduct(
            category = "Huevo", name = "Huevos", price = 40.0, inventory = AiInventory("product", "docenas", 3.0)
        )
        applyChanges(emptyList(), emptyList(), listOf(answer), pantry).single().inventory.unit shouldBe dozen
    }

    // ── Catalog copies (Req 5.3) ────────────────────────────────────────────

    fun product(inventory: List<InventoryUseDto>?) = ProductDto("p", "x", "Coca", "", 25.0, true, emptyList(), inventory)
    val today = listOf(UseRow("p", "o", "", "PIECE", 7.0, true, 1.0))

    "an old copy keeps the inventory, and a new one keeps what there is today" {
        CatalogJsonRepository.usesToRestore(product(null), today) shouldBe today
        CatalogJsonRepository.usesToRestore(product(emptyList()), today) shouldBe emptyList()
        val saved = InventoryUseDto(unit = "PIECE", amount = 2.0, stock = 24.0, own = true)
        CatalogJsonRepository.usesToRestore(product(listOf(saved)), today).single().let {
            it.stock shouldBe 7.0
            it.amount shouldBe 2.0
        }
        CatalogJsonRepository.usesToRestore(product(listOf(saved)), emptyList()).single().stock shouldBe 24.0
    }
})
