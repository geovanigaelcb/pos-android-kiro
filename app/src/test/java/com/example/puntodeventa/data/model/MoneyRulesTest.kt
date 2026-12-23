package com.example.puntodeventa.data.model

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.doubles.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.double
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll

private fun line(id: String, price: Double, quantity: Number = 1, extras: Double = 0.0, category: String = "c") =
    PriceLine(id, id, category, price, quantity.toDouble(), (price + extras) * quantity.toDouble())

/** Payments in parts (spec 25) and promotions (spec 26). */
class MoneyRulesTest : StringSpec({

    "a payment in parts that covers the total owes nothing" {
        val result = settle(100.0, mapOf(PaymentMethod.CASH to 40.0, PaymentMethod.CARD to 60.0))
        result.payments shouldBe listOf(Payment(PaymentMethod.CASH, 40.0), Payment(PaymentMethod.CARD, 60.0))
        listOf(result.owed, result.change) shouldBe listOf(0.0, 0.0)
        result.valid shouldBe true
    }

    "less than the total leaves the rest owed" {
        settle(100.0, mapOf(PaymentMethod.TRANSFER to 30.5)).owed shouldBe 69.5
    }

    "only cash gives change, and it never counts as a sale" {
        val cash = settle(100.0, mapOf(PaymentMethod.CARD to 50.0, PaymentMethod.CASH to 100.0))
        cash.change shouldBe 50.0
        cash.payments.sumOf { it.amount } shouldBe 100.0
        settle(100.0, mapOf(PaymentMethod.CARD to 120.0)).valid shouldBe false
        settle(100.0, emptyMap()).valid shouldBe false
    }

    "a shared discount adds up to the cent" {
        checkAll(Arb.double(0.0, 500.0), Arb.int(1, 900), Arb.int(1, 900), Arb.int(1, 900)) { raw, a, b, c ->
            val weights = mapOf("a" to a / 10.0, "b" to b / 10.0, "c" to c / 10.0)
            val amount = cents(minOf(raw, weights.values.sum()))
            val parts = share(amount, weights)
            cents(parts.values.sum()) shouldBe amount
            parts.forEach { (id, part) -> part shouldBeLessThanOrEqual weights.getValue(id) }
        }
    }

    "2x1 gives the cheapest for free and charges the extras" {
        val promo = Promotion("1", "2x1", PromoKind.BUNDLE)
        val price = priceOf(listOf(line("a", 30.0), line("b", 20.0, extras = 5.0)), listOf(promo))
        price.discount shouldBe 20.0
        price.total shouldBe 35.0
        priceOf(listOf(line("a", 30.0)), listOf(promo)).discount shouldBe 0.0
        priceOf(listOf(line("a", 30.0, 5)), listOf(promo)).discount shouldBe 60.0
    }

    "a product gets only the promotion that takes the most off" {
        val ten = Promotion("1", "10%", PromoKind.PERCENT, value = 10.0)
        val five = Promotion("2", "5 menos", PromoKind.AMOUNT, value = 5.0)
        priceOf(listOf(line("a", 30.0)), listOf(ten, five)).discount shouldBe 5.0
        priceOf(listOf(line("a", 80.0)), listOf(ten, five)).discount shouldBe 8.0
    }

    "a promotion stays in its category and in its days" {
        val promo = Promotion("1", "x", PromoKind.PERCENT, value = 50.0, scope = PromoScope.CATEGORY, targetId = "tacos", days = setOf(2))
        priceOf(listOf(line("a", 10.0, category = "tacos"), line("b", 10.0)), listOf(promo)).discount shouldBe 5.0
        promo.appliesOn(2) shouldBe true
        promo.appliesOn(3) shouldBe false
        promo.copy(active = false).appliesOn(2) shouldBe false
    }

    "a typed discount goes after the promotions and never below zero" {
        val lines = listOf(line("a", 60.0), line("b", 40.0))
        priceOf(lines, emptyList(), ManualDiscount(10.0, true)).total shouldBe 90.0
        priceOf(lines, emptyList(), ManualDiscount(500.0, false)).total shouldBe 0.0
        val price = priceOf(lines, listOf(Promotion("1", "x", PromoKind.PERCENT, value = 50.0)), ManualDiscount(10.0, true))
        price.total shouldBe 45.0
        cents(price.perLine.values.sum()) shouldBe price.discount
    }
})
