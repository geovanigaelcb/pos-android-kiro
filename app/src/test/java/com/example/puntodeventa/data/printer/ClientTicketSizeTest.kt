package com.example.puntodeventa.data.printer

import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.TicketLineItem
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private val CP850 = charset("Cp850")
private const val BIG = "\u001B!8"
private val COMMANDS = Regex("\u001B[!a].", RegexOption.DOT_MATCHES_ALL)

class ClientTicketSizeTest : StringSpec({

    val note = "sin picante por favor y con la salsa verde aparte en un vasito"
    val ticket = TicketFormatter.formatClientTicket(
        "008", "13/12/2026 14:30", "Ana", "Pagado",
        listOf(
            TicketLineItem(2.0, "Torta de Bistec", 120.0, listOf("Sin cebolla"), note),
            TicketLineItem(1.0, "--- DIVISOR ---", 0.0, isDivider = true),
            TicketLineItem(10.0, "Orden De Tacos Dorados Grandes", 12500.0)
        ),
        totalAmount = 12620.0, cashReceived = 13000.0, change = 380.0
    )

    for ((paper, columns) in listOf(80 to 48, 58 to 32)) {
        "on $paper mm dishes, notes and amounts are as big as in the kitchen and fit the paper" {
            val lines = EscPosPrinterLan.clientTicket(ticket, paper).toString(CP850).split('\n')
            val big = lines.filter { BIG in it }.map { it.replace(COMMANDS, "") }

            big.filter { it.length > columns / 2 }.shouldBeEmpty()
            lines.map { it.replace(COMMANDS, "") }.filter { it.length > columns }.shouldBeEmpty()

            val words = big.joinToString(" ").split(' ').filter { it.isNotEmpty() }.joinToString(" ")
            for (piece in listOf(
                "2 x Torta de", "$120.00", "- Sin cebolla", "* $note", "10 x Orden De", "$12500.00",
                "Total: $12620.00", "$13000.00", "Cambio: $380.00"
            )) words shouldContain piece
        }
    }

    "amounts stay at the right edge" {
        val lines = EscPosPrinterLan.clientTicket(ticket, 80).toString(CP850).split('\n').map { it.replace(COMMANDS, "") }
        lines shouldContain "2 x Torta de Bistec"
        lines shouldContain "$120.00".padStart(24)
        lines shouldContain "Total:" + "$12620.00".padStart(18)
    }

    // ── Symbols (spec 20, Req 2) ────────────────────────────────────────────

    fun plain(design: TicketDesign, paper: Int = 80) =
        EscPosPrinterLan.clientTicket(ticket, paper, design).toString(CP850).split('\n').map { it.replace(COMMANDS, "") }

    "the client ticket prints the chosen symbols, in big and in small letters" {
        val design = TicketDesign(quantitySymbol = "/", optionSymbol = ">", noteSymbol = "##")
        val big = plain(design)
        big shouldContain "2 / Torta de Bistec"
        big shouldContain "  > Sin cebolla"
        big.any { it.startsWith("  ## sin picante") } shouldBe true

        for ((paper, columns) in listOf(80 to 48, 58 to 32)) {
            val small = plain(design.copy(bodySize = TicketSize.NORMAL), paper)
            small shouldContain "      > Sin cebolla"
            small.any { it.startsWith("      ## Nota: sin picante") } shouldBe true
            small.filter { it.length > columns }.shouldBeEmpty()
        }
    }

    "without a quantity symbol only the number is left, and options never lose theirs" {
        val lines = plain(TicketDesign(quantitySymbol = "", optionSymbol = "", noteSymbol = ""))
        lines shouldContain "2 Torta de Bistec"
        lines shouldContain "  - Sin cebolla"
    }

    "small letters with the usual symbols print the stored text as it is" {
        plain(TicketDesign(bodySize = TicketSize.NORMAL)).drop(1).dropLastWhile { it.isEmpty() } shouldBe
            ticket.split('\n').drop(1)
    }

    "a text that is not a sale prints as before" {
        EscPosPrinterLan.clientTicket("Prueba de Conexion Exitosa", 80).toString(CP850) shouldBe "Prueba de Conexion Exitosa"
    }
})
