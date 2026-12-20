package com.example.puntodeventa.ui.tickets

import android.content.SharedPreferences
import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.model.TicketText
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.data.repository.TicketStyleRepository
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.mockk.every
import io.mockk.mockk

class TicketStyleTest : StringSpec({

    fun prefs(values: MutableMap<String, Any?>): SharedPreferences {
        val prefs = mockk<SharedPreferences>()
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { prefs.getString(any(), any()) } answers { values[firstArg()] as String? ?: secondArg() }
        every { prefs.getBoolean(any(), any()) } answers { values[firstArg()] as Boolean? ?: secondArg() }
        every { prefs.edit() } returns editor
        every { editor.putString(any(), any()) } answers { values[firstArg()] = secondArg<String?>(); editor }
        every { editor.putBoolean(any(), any()) } answers { values[firstArg()] = secondArg<Boolean>(); editor }
        return prefs
    }

    fun client(style: TicketStyle, paper: Int) =
        paperRows(EscPosPrinterLan.clientTicket(SampleOrder(style).client, paper, style.client))

    fun kitchen(style: TicketStyle, paper: Int) = SampleOrder(style).kitchen.let {
        paperRows(EscPosPrinterLan.kitchenTicket(it.header, it.items, it.footer, paper, style.kitchen))
    }

    fun List<PaperRow>.all() = joinToString("\n") { it.text }

    "each ticket is remembered on its own, and bad values give the usual ticket" {
        val values = mutableMapOf<String, Any?>()
        val repository = TicketStyleRepository(prefs(values))
        repository.load() shouldBe TicketStyle()

        val style = TicketStyle(
            client = TicketDesign(TicketText("Cafetería Luna"), closing = TicketText("Vuelva pronto", false), endSize = TicketSize.BIG),
            kitchen = TicketDesign(TicketText("Cocina", false), showPhrase = true, bodySize = TicketSize.TALL)
        )
        repository.save(style)
        TicketStyleRepository(prefs(values)).load() shouldBe style

        values["client_size"] = "GIGANTE"
        repository.load().client.bodySize shouldBe TicketSize.BIG
    }

    "the texts chosen when they were shared are kept in both tickets" {
        val values = mutableMapOf<String, Any?>(
            "client_size" to "TALL", "kitchen_size" to "NORMAL", "business_name" to "Cafetería Luna",
            "thanks" to "", "closing" to "Vuelva pronto", "show_phrase" to false
        )
        val style = TicketStyleRepository(prefs(values)).load()
        style.client.bodySize shouldBe TicketSize.TALL
        style.kitchen.bodySize shouldBe TicketSize.NORMAL
        for (design in listOf(style.client, style.kitchen)) {
            design.businessName shouldBe TicketText("Cafetería Luna")
            design.thanks.text shouldBe ""
            design.closing.text shouldBe "Vuelva pronto"
            design.showPhrase shouldBe false
        }
    }

    "each part has its own size, and no combination is wider than the paper" {
        for (paper in listOf(80, 58)) for (name in TicketSize.entries) for (body in TicketSize.entries) for (end in TicketSize.entries) {
            val design = TicketDesign(
                TicketText("N".repeat(12)), TicketText("G".repeat(TicketStyle.MAX_TEXT)), nameSize = name, bodySize = body, endSize = end
            )
            withClue("$paper $name $body $end") {
                for (rows in listOf(client(TicketStyle(client = design), paper), kitchen(TicketStyle(kitchen = design), paper))) {
                    rows.filter { it.text.length * (if (it.wide) 2 else 1) > EscPosPrinterLan.columnsOf(paper) }.shouldBeEmpty()
                    for ((text, size) in listOf("NNN" to name, "Producto" to body, "GGG" to end, "Conserve" to end)) {
                        val row = rows.first { text in it.text }
                        row.wide shouldBe (size == TicketSize.BIG)
                        row.tall shouldBe (size != TicketSize.NORMAL)
                    }
                }
            }
        }
    }

    "a text taken out of one ticket stays in the other" {
        val bare = TicketDesign(
            TicketText("LOS TACOS", false), TicketText("Gracias por su compra", false),
            TicketText("Conserve su ticket", false), showPhrase = false
        )
        val texts = listOf("LOS TACOS", "Gracias por su compra", "Conserve su ticket")
        for (size in TicketSize.entries) {
            val quiet = bare.copy(bodySize = size)
            val onlyKitchen = TicketStyle(kitchen = quiet)
            val onlyClient = TicketStyle(client = quiet)
            for (text in texts) {
                kitchen(onlyKitchen, 80).all() shouldNotContain text
                client(onlyKitchen, 80).all() shouldContain text
                client(onlyClient, 80).all() shouldNotContain text
                kitchen(onlyClient, 80).all() shouldContain text
            }
            for (rows in listOf(kitchen(onlyKitchen, 80), client(onlyClient, 80))) {
                rows.first().text shouldBe "Ticket: 001"
                rows.all() shouldContain "Refresco"
                rows.all() shouldContain "Total:"
            }
        }
    }

    "the kitchen ticket can leave a line before the total and use its own signs" {
        fun rowsOf(design: TicketDesign) = kitchen(TicketStyle(kitchen = design), 80).map { it.text.trim() }

        val usual = rowsOf(TicketStyle().kitchen)
        usual shouldContain "2 x Producto de ejemplo"
        usual shouldContain "- Sin cebolla"
        usual shouldContain "* con salsa aparte"
        val total = usual.indexOfFirst { it.startsWith("Total:") }
        usual[total - 1] shouldBe ""
        usual[total - 2] shouldBe "3 x Refresco"

        val together = rowsOf(TicketStyle().kitchen.copy(spaceBeforeTotal = false))
        together[together.indexOfFirst { it.startsWith("Total:") } - 1] shouldBe "3 x Refresco"

        val signs = rowsOf(TicketStyle().kitchen.copy(quantitySymbol = "", optionSymbol = ">", noteSymbol = "/"))
        signs shouldContain "3 Refresco"
        signs shouldContain "> Sin cebolla"
        signs shouldContain "/ con salsa aparte"

        // A sign left empty for an option or note still shows one, so it is not taken for a dish.
        rowsOf(TicketStyle().kitchen.copy(optionSymbol = " ")) shouldContain "- Sin cebolla"
        TicketStyle.symbol(" 1x2* ") shouldBe "x*"

        val values = mutableMapOf<String, Any?>()
        val style = TicketStyle(kitchen = TicketStyle().kitchen.copy(spaceBeforeTotal = false, quantitySymbol = "X", noteSymbol = "!!"))
        TicketStyleRepository(prefs(values)).save(style)
        TicketStyleRepository(prefs(values)).load() shouldBe style
    }
})
