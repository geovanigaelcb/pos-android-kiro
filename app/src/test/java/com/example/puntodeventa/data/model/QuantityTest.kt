package com.example.puntodeventa.data.model

import com.example.puntodeventa.data.ai.AiProduct
import com.example.puntodeventa.data.ai.applyChanges
import com.example.puntodeventa.data.ai.describeChanges
import com.example.puntodeventa.data.local.OrderItemEntity
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.ui.pos.CartItem
import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.TicketLineItem
import com.example.puntodeventa.ui.pos.TicketMoney
import com.example.puntodeventa.ui.pos.calculateItemTotal
import com.example.puntodeventa.ui.pos.canTakeOne
import com.example.puntodeventa.ui.pos.clampQuantity
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlinx.serialization.json.Json

/** Selling parts of a product and paying one product of an order. (spec 30) */
class QuantityTest : StringSpec({

    "half a trip of cement of 3000 is 1500" {
        calculateItemTotal(3000.0, emptyList(), parseParts("1/2")!!) shouldBe 1500.0
        calculateItemTotal(3000.0, emptyList(), parseParts("0.5")!!) shouldBe 1500.0
        calculateItemTotal(3000.0, emptyList(), parseParts("1/3")!!) shouldBe 1000.0
        calculateItemTotal(3000.0, emptyList(), parseParts("2/3")!!) shouldBe 2000.0
        calculateItemTotal(3000.0, listOf(200.0), parseParts("1 1/2")!!) shouldBe 4800.0
    }

    "any amount can be written, not only the buttons" {
        calculateItemTotal(3000.0, emptyList(), parseParts("0.10")!!) shouldBe 300.0
        calculateItemTotal(3000.0, emptyList(), parseParts("1/10")!!) shouldBe 300.0
        calculateItemTotal(3000.0, emptyList(), parseParts("1/8")!!) shouldBe 375.0
        calculateItemTotal(3000.0, emptyList(), parseParts("0.05")!!) shouldBe 150.0
        quantityLabel(parseParts("0.10")!!) shouldBe "0.1"
        quantityLabel(parseParts("1/8")!!) shouldBe "1/8"
        quantityLabel(parseParts("2 5/8")!!) shouldBe "2 5/8"
    }

    "a quantity is read however it is written" {
        parseParts(" 0,25 ") shouldBe 0.25
        parseParts("2.75") shouldBe 2.75
        parseParts(".5") shouldBe 0.5
        parseParts("3/4") shouldBe 0.75
        parseParts("12") shouldBe 12.0
        for (wrong in listOf("", "0", "0/2", "1/0", "-1", "a", "1/", "1 2", "1000", "0.0001")) parseParts(wrong) shouldBe null
    }

    "a quantity is shown the way people say it" {
        quantityLabel(2.0) shouldBe "2"
        quantityLabel(0.5) shouldBe "1/2"
        quantityLabel(1.5) shouldBe "1 1/2"
        quantityLabel(1.0 / 3) shouldBe "1/3"
        quantityLabel(4.0 / 3 + 1) shouldBe "2 1/3"
        quantityLabel(0.35) shouldBe "0.35"
        quantityLabel(0.1 + 0.2 + 0.7) shouldBe "1"
        quantityLabel(0.0) shouldBe "0"
    }

    "minus never leaves nothing" {
        clampQuantity(1.5, -1) shouldBe 0.5
        clampQuantity(0.5, -1) shouldBe 0.5
        clampQuantity(0.5, 1) shouldBe 1.5
        clampQuantity(1.0, -1) shouldBe 1.0
        canTakeOne(1.0) shouldBe false
        canTakeOne(1.5) shouldBe true
    }

    "an order left open by the previous version is still read" {
        val old = """{"id":"a","productId":"p","productName":"Taco","emoji":"","basePrice":17.0,"quantity":3,""" +
            """"selectedCustomizations":[],"extraNotes":"","totalPrice":51.0}"""
        Json.decodeFromString<CartItem>(old).quantity shouldBe 3.0
    }

    // ── Promotions (Req 1.3) ────────────────────────────────────────────────

    fun half(id: String) = PriceLine(id, "p", "c", 3000.0, 0.5, 1500.0)

    "discounts go in proportion and a 2x1 only counts whole ones" {
        fun promo(kind: PromoKind, value: Double = 0.0) = Promotion("x", "x", kind, value)
        priceOf(listOf(half("a")), listOf(promo(PromoKind.PERCENT, 10.0))).total shouldBe 1350.0
        priceOf(listOf(half("a")), listOf(promo(PromoKind.AMOUNT, 100.0))).total shouldBe 1450.0
        priceOf(listOf(half("a"), half("b")), listOf(promo(PromoKind.BUNDLE))).total shouldBe 3000.0
    }

    // ── Tickets (Req 1.5) ───────────────────────────────────────────────────

    val items = listOf(TicketLineItem(0.5, "Viaje de cemento", 1500.0), TicketLineItem(10.5, "Arena de río muy fina para enjarre", 5250.0))

    "both tickets say the part" {
        val client = TicketFormatter.formatClientTicket("001", "hoy", "Jaime", "Pagado", items, 6750.0, 0.0, 0.0)
        client shouldContain "1/2  Viaje de cemento"
        client shouldContain "10 1/2 Arena de río"
        client.lines().filter { it.endsWith("00") && "Viaje" in it || "Arena" in it }.forEach { it.length shouldBe 48 }
        val kitchen = TicketFormatter.formatInternalTicketSegmented("001", "hoy", "Jaime", "Pagado", items)
        kitchen.items.lines().first() shouldBe "1/2 x Viaje de cemento"
        kitchen.footer shouldContain "Total: 11 Artículos"
    }

    "the part is also big in the client ticket with big letters" {
        val text = TicketFormatter.rewriteClientTicket(
            TicketFormatter.formatClientTicket("001", "hoy", "Jaime", "Pagado", items, 6750.0, 0.0, 0.0),
            "Pagado", items, 6750.0, TicketMoney()
        )
        val design = TicketStyle().client.copy(bodySize = TicketSize.BIG, quantitySymbol = "x")
        val printed = String(EscPosPrinterLan.clientTicket(text, 80, design), Charsets.ISO_8859_1)
        printed shouldContain "1/2 x Viaje"
        printed shouldContain "10 1/2 x Arena"
    }

    // ── Paying one product (Req 2) ──────────────────────────────────────────

    val cement = OrderItemEntity("i", "o", "p", "Cemento", 0.5, 3000.0, 1500.0, null)

    "a product never owes more than its order" {
        cement.owed(4000.0) shouldBe 1500.0
        cement.owed(1000.0) shouldBe 1000.0
        cement.copy(paid = 1500.0).owed(4000.0) shouldBe 0.0
        cement.copy(paid = 500.0, discount = 100.0).owed(4000.0) shouldBe (900.0 plusOrMinus 1e-9)
    }

    "what was paid too much of a product is freed for the rest" {
        cement.copy(paid = 1500.0, totalPrice = 750.0).withPaidInRange().paid shouldBe 750.0
        cement.copy(paid = 200.0).withPaidInRange().paid shouldBe 200.0
    }

    // ── AI (Req 1.6) ────────────────────────────────────────────────────────

    "the AI can turn the parts on, and leaves them alone if it says nothing" {
        val first = applyChanges(emptyList(), emptyList(), listOf(AiProduct(category = "Material", name = "Cemento", price = 3000.0, parts = true)))
        first.single().sellsParts shouldBe true
        val second = applyChanges(first, emptyList(), listOf(AiProduct(ref = "D1", price = 3200.0)))
        second.single().sellsParts shouldBe true
        describeChanges(first.single(), first.single().copy(sellsParts = false)).single() shouldBe "Ya no se vende por partes"
    }
})
