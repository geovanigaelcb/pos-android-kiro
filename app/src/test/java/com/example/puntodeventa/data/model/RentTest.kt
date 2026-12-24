package com.example.puntodeventa.data.model

import com.example.puntodeventa.ui.inventory.Adjust
import com.example.puntodeventa.ui.pos.CartItem
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDateTime
import java.time.ZoneId

class RentTest : StringSpec({
    val zone = ZoneId.of("America/Mexico_City")
    fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    "a rental is due after the time chosen" {
        val from = at("2026-12-23T17:39")
        shortDate(RentPer.HOUR.until(from, 8, zone), zone) shouldBe "24/12 01:39"
        shortDate(RentPer.DAY.until(from, 3, zone), zone) shouldBe "26/12 17:39"
        shortDate(RentPer.WEEK.until(from, 1, zone), zone) shouldBe "30/12 17:39"
        RentPer.MONTH.until(at("2026-01-31T10:00"), 1, zone) shouldBe at("2026-02-28T10:00")
    }

    "time is said in the biggest unit that fits" {
        timeBetween(0, 59 * 60_000L) shouldBe "59 minutos"
        timeBetween(60 * 60_000L, 0) shouldBe "1 hora"
        timeBetween(0, 49 * 60 * 60_000L) shouldBe "2 días"
    }

    "only a rented line says when it comes back" {
        val line = CartItem(
            id = "1", productId = "p", productName = "Revolvedora", emoji = "", basePrice = 900.0, quantity = 1.0,
            selectedCustomizations = emptyList(), extraNotes = "con gasolina", totalPrice = 900.0
        )
        line.notesAt(0) shouldBe "con gasolina"
        line.rentUntil(0) shouldBe null
        val rented = line.copy(rentPer = "DAY", rentTimes = 3)
        rented.rentUntil(0) shouldBe RentPer.DAY.until(0, 3)
        rented.notesAt(0) shouldBe "Renta 3 días, regresa ${shortDate(RentPer.DAY.until(0, 3))}. con gasolina"
    }

    "the inventory can be added to, taken from or set" {
        Adjust.ADD.result(10.0, 2.0) shouldBe 12.0
        Adjust.TAKE.result(10.0, 2.0) shouldBe 8.0
        Adjust.SET.result(10.0, 2.0) shouldBe 2.0
    }
})
