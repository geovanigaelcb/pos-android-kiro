package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.Payment
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.Service
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain

/** (spec 25, Req 1.4; spec 26, Req 1.6, 2.2) */
class TicketMoneyTest : StringSpec({
    val items = listOf(TicketLineItem(2.0, "Taco", 40.0, emptyList(), ""))
    fun ticket(money: TicketMoney, service: Service? = null) = TicketFormatter.formatClientTicket(
        "007", "20/12/2026 10:00:00", "Jaime", "Paga Después", items, 40.0 - money.discount, service = service, money = money
    )

    "an ordinary ticket has nothing new" {
        val text = ticket(TicketMoney())
        listOf("Descuento", "Resta por pagar", "PARA LLEVAR").forEach { text shouldNotContain it }
    }

    "it says the discount, what came in and what is left" {
        val text = ticket(TicketMoney(10.0, "2x1", listOf(Payment(PaymentMethod.CARD, 12.0)), 18.0), Service.TAKEAWAY)
        text shouldContain "2x1"
        text shouldContain "-$10.00"
        text shouldContain "$12.00"
        text shouldContain "Resta por pagar"
        text shouldContain "$18.00"
        text shouldContain Service.TAKEAWAY.printed
    }

    "a changed order keeps its number and name and shows the new products" {
        val text = TicketFormatter.rewriteClientTicket(
            ticket(TicketMoney()), "Pagado", items + TicketLineItem(1.0, "Refresco", 15.0, emptyList(), ""), 55.0,
            TicketMoney(payments = listOf(Payment(PaymentMethod.CASH, 55.0)))
        )
        text shouldContain "Ticket: 007"
        text shouldContain "Jaime"
        text shouldContain "Refresco"
        text shouldContain "$55.00"
        text shouldNotContain "Paga Después"
        Regex("Taco").findAll(text).count() shouldBe 1
    }
})
