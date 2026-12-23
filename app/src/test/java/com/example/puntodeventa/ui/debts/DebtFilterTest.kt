package com.example.puntodeventa.ui.debts

import com.example.puntodeventa.data.local.Debt
import com.example.puntodeventa.data.local.OrderEntity
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.time.LocalDate
import java.time.ZoneId

class DebtFilterTest : StringSpec({
    val zone = ZoneId.of("America/Mexico_City")
    val today = LocalDate.of(2026, 12, 20)
    fun debt(name: String, daysAgo: Long, total: Double, paid: Double) = Debt(
        OrderEntity(
            id = name, timestamp = today.minusDays(daysAgo).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
            totalAmount = total, status = "Paga Después", customerName = name, clientTicketText = "Ticket: 00$daysAgo"
        ), paid
    )
    val all = listOf(debt("Jaime", 0, 100.0, 30.0), debt("Ana", 3, 200.0, 0.0), debt("Beto", 20, 50.0, 10.0))
    fun names(filter: DebtFilter) = filterDebts(all, filter, today, zone).map { it.order.id }

    "what is owed is the total less what came in" { all.map { it.owed } shouldBe listOf(70.0, 200.0, 40.0) }

    "searches by name and by ticket number" {
        names(DebtFilter(search = "jai")) shouldBe listOf("Jaime")
        names(DebtFilter(search = "#003")) shouldBe listOf("Ana")
    }

    "filters by age and by payment" {
        names(DebtFilter(age = DebtAge.TODAY)) shouldBe listOf("Jaime")
        names(DebtFilter(age = DebtAge.WEEK)) shouldBe listOf("Jaime", "Ana")
        names(DebtFilter(age = DebtAge.OLDER)) shouldBe listOf("Beto")
        names(DebtFilter(paid = DebtPaid.SOME)) shouldBe listOf("Jaime", "Beto")
        names(DebtFilter(paid = DebtPaid.NONE)) shouldBe listOf("Ana")
    }

    "sorts" {
        names(DebtFilter(sort = DebtSort.MOST)) shouldBe listOf("Ana", "Jaime", "Beto")
        names(DebtFilter(sort = DebtSort.OLDEST)) shouldBe listOf("Beto", "Ana", "Jaime")
        names(DebtFilter(sort = DebtSort.NAME)) shouldBe listOf("Ana", "Beto", "Jaime")
    }
})
