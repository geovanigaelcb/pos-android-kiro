package com.example.puntodeventa.data.printer

import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.TicketLineItem
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

private val BIG = "\u001B!8"
private val COMMANDS = Regex("\u001B!.", RegexOption.DOT_MATCHES_ALL)

class KitchenTicketTest : StringSpec({

    val name = "Hamburguesa doble con queso y tocino ahumado"
    val items = TicketFormatter.formatInternalTicketSegmented(
        "008", "13/12/2026", "Ana", "Pagado",
        listOf(
            TicketLineItem(2.0, name, 190.0, listOf("Sin cebolla"), "sin picante,\npara llevar"),
            TicketLineItem(1.0, "--- DIVISOR ---", 0.0, isDivider = true),
            TicketLineItem(10.0, "Agua", 250.0)
        )
    ).items

    for ((paper, columns) in listOf(80 to 48, 58 to 32)) {
        "on $paper mm every word is printed big and nothing is wider than the paper" {
            val sent = EscPosPrinterLan.kitchenItems(items, paper).toString(Charsets.ISO_8859_1)
            val lines = sent.split('\n')
            val text = lines.map { it.replace(COMMANDS, "") }

            lines.filter { BIG in it }.map { it.replace(COMMANDS, "") }
                .filter { it.length > columns / 2 }.shouldBeEmpty()
            text.filter { it.length > columns }.shouldBeEmpty()
            val words = text.joinToString(" ").split(' ').filter { it.isNotEmpty() }.joinToString(" ")
            for (piece in listOf("2 x", name, "- Sin cebolla", "* sin picante, para llevar", "10 x Agua")) {
                words shouldContain piece
            }
            text.count { it == "-".repeat(columns) } shouldBe 1
        }
    }
})
