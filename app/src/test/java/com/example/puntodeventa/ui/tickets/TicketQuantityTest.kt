package com.example.puntodeventa.ui.tickets

import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.data.model.InventoryDraft
import com.example.puntodeventa.data.model.QuantityAs
import com.example.puntodeventa.data.model.StockMode
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.SupplyUse
import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.data.model.parseMeasure
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.data.repository.ProductStock
import com.example.puntodeventa.ui.inventory.SupplyUsers
import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.TicketLineItem
import com.example.puntodeventa.ui.pos.TicketMoney
import com.example.puntodeventa.ui.pos.calculateItemTotal
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

/** spec 32 */
class TicketQuantityTest : StringSpec({

    val sand = TicketLineItem(0.125, "Viaje de arena", 375.0, gives = Gives(8.0, StockUnit.CUBIC_METER))
    val soda = TicketLineItem(2.0, "Refresco", 40.0, gives = Gives(1.0, StockUnit.PIECE))

    fun client(mode: QuantityAs, vararg items: TicketLineItem) = TicketFormatter.formatClientTicket(
        "001", "hoy", "Ana", "Pagado", items.toList(), items.sumOf { it.lineTotal }, design = TicketDesign(quantityAs = mode)
    )

    fun kitchen(mode: QuantityAs, vararg items: TicketLineItem) = TicketFormatter.formatInternalTicketSegmented(
        "001", "hoy", "Ana", "Pagado", items.toList(), TicketDesign(quantityAs = mode)
    )

    fun printed(text: String, paper: Int, size: TicketSize) =
        paperRows(EscPosPrinterLan.clientTicket(text, paper, TicketDesign(bodySize = size))).map { it.text.trimEnd() }

    "what is given is said in whole numbers when it can (Req 2.4)" {
        Gives(8.0, StockUnit.CUBIC_METER).ticketText(0.125) shouldBe "1 metro cúbico"
        Gives(8.0, StockUnit.CUBIC_METER).ticketText(0.25) shouldBe "2 metros cúbicos"
        Gives(1.0, StockUnit.CUBIC_METER).ticketText(0.5) shouldBe "1/2 metro cúbico"
        Gives(1.0, StockUnit.TON).ticketText(0.5) shouldBe "500 kilos"
        Gives(1.0, StockUnit.TON).ticketText(1.5) shouldBe "1 1/2 toneladas"
        Gives(8.0, StockUnit.CUBIC_METER).ticketText(0.125, short = true) shouldBe "1 m³"
        Gives(1.0, StockUnit.PIECE).ticketText(3.0) shouldBe null
    }

    "the usual ticket does not change (Req 2.2)" {
        client(QuantityAs.SOLD, sand, soda) shouldBe client(QuantityAs.SOLD, sand.copy(gives = null), soda.copy(gives = null))
    }

    "the client ticket says what is given, in any size and paper (Req 2.1)" {
        val text = client(QuantityAs.GIVEN, sand, soda)
        text shouldContain " 1 metro cúbico de Viaje de arena "
        text shouldNotContain "1/8"
        text.lines().forEach { it.length shouldBeLessThanOrEqual 48 }
        printed(text, 80, TicketSize.TALL) shouldContain "1 metro cúbico de Viaje de arena         $375.00"
        val big = printed(text, 80, TicketSize.BIG)
        big shouldContain "1 metro cúbico de Viaje"
        big.joinToString("\n") shouldContain "2 x Refresco"
        big.joinToString("\n") shouldNotContain " x metro"
        val small = printed(text, 58, TicketSize.NORMAL)
        small.forEach { it.length shouldBeLessThanOrEqual 32 }
        small.joinToString("\n") shouldContain "$375.00"
    }

    "a long name leaves room by shortening the unit" {
        client(QuantityAs.GIVEN, sand.copy(productName = "Arena de río cernida")) shouldContain " 1 m³ de Arena de río cernida "
    }

    "both keeps the quantity and adds what is given under it (Req 2.1)" {
        client(QuantityAs.BOTH, sand) shouldContain "1/8  Viaje de arena"
        client(QuantityAs.BOTH, sand) shouldContain "      - 1 metro cúbico"
        kitchen(QuantityAs.BOTH, sand).items shouldBe "1/8 x Viaje de arena\n- 1 metro cúbico"
    }

    "the kitchen counts what is given as one article" {
        val ticket = kitchen(QuantityAs.GIVEN, sand, soda)
        ticket.items shouldBe "1 metro cúbico de Viaje de arena\n2 x Refresco"
        ticket.footer shouldContain "Total: 3 Artículos"
    }

    "a corrected order uses what was chosen (Req 2.5)" {
        TicketFormatter.rewriteClientTicket(
            client(QuantityAs.SOLD, soda), "Paga después", listOf(sand), 375.0, TicketMoney(), QuantityAs.GIVEN
        ) shouldContain " 1 metro cúbico de Viaje de arena "
    }

    "12.213 cubic meters of a 6 m³ trip are charged and printed exactly (spec 33, Req 1.3, 2.1)" {
        val trip = Gives(6.0, StockUnit.CUBIC_METER)
        val quantity = trip.quantityFor(parseMeasure("12.213")!!, StockUnit.CUBIC_METER)!!
        calculateItemTotal(3000.0, emptyList(), quantity) shouldBe 6106.5
        trip.amountIn(quantity, StockUnit.CUBIC_METER) shouldBe 12.213
        val line = TicketLineItem(quantity, "Viaje de arena", 6106.5, gives = trip)
        client(QuantityAs.SOLD, line) shouldContain " 12.213 m³ de Viaje de arena "
        kitchen(QuantityAs.SOLD, line).items shouldBe "12.213 metros cúbicos de Viaje de arena"
        // One meter is 1/6 of a trip, which has no short way to be said.
        kitchen(QuantityAs.SOLD, line.copy(quantity = 1.0 / 6)).items shouldBe "1 metro cúbico de Viaje de arena"
        kitchen(QuantityAs.SOLD, line.copy(quantity = 0.5)).items shouldBe "1/2 x Viaje de arena"
        kitchen(QuantityAs.SOLD, line.copy(quantity = 1.0 / 6, gives = null)).items shouldBe "0.167 x Viaje de arena"
    }

    "it can be written in another unit, up to 999 products (spec 33, Req 1.2)" {
        val ton = Gives(1.0, StockUnit.TON)
        ton.quantityFor(parseMeasure("750")!!, StockUnit.KILO) shouldBe 0.75
        ton.amountIn(0.75, StockUnit.KILO) shouldBe 750.0
        ton.ticketText(0.75) shouldBe "750 kilos"
        parseMeasure("12500") shouldBe 12500.0
        parseMeasure("1/2") shouldBe 0.5
        parseMeasure("0") shouldBe null
        ton.quantityFor(1000.0, StockUnit.TON) shouldBe null
        ton.quantityFor(1.0, StockUnit.LITER) shouldBe null
        Gives(1.0, StockUnit.PIECE).canBeMeasured shouldBe false
        Gives(100.0, StockUnit.PIECE).canBeMeasured shouldBe true
    }

    "every measure comes back as it was written" {
        for (size in listOf(6.0, 7.0, 0.35)) for (text in listOf("12.213", "0.001", "1", "3.7", "99.999")) {
            val trip = Gives(size, StockUnit.CUBIC_METER)
            quantityText(trip.amountIn(trip.quantityFor(parseMeasure(text)!!, trip.unit)!!, trip.unit)) shouldBe text
        }
    }

    "only the products that changed are written (Req 1.4)" {
        val bread = StockUnit.KILO
        fun torta(id: String, grams: String?) = ProductStock(
            id, "", id, if (grams == null) InventoryDraft() else InventoryDraft(
                StockMode.RECIPE, uses = listOf(SupplyUse("Pan", bread, grams, StockUnit.GRAM, "pan"))
            ), null, null
        )
        val users = SupplyUsers("pan", bread, listOf(torta("a", "100"), torta("b", "50"), torta("c", "70"), torta("d", null)))
        val start = users.start(StockUnit.GRAM)
        start shouldBe mapOf("a" to "100", "b" to "50", "c" to "70")
        users.changes(start, StockUnit.GRAM) shouldBe emptyMap()
        users.changes(start - "b" + ("c" to "80") + ("d" to "100"), StockUnit.GRAM) shouldBe
            mapOf("b" to null, "c" to 0.08, "d" to 0.1)
    }
})
