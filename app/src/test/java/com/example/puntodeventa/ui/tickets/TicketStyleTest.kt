package com.example.puntodeventa.ui.tickets

import android.content.SharedPreferences
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.data.repository.TicketStyleRepository
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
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
        paperRows(EscPosPrinterLan.clientTicket(SampleOrder(style).client, paper, style.clientSize))

    fun kitchen(style: TicketStyle, paper: Int) = SampleOrder(style).kitchen.let {
        paperRows(EscPosPrinterLan.kitchenTicket(it.header, it.items, it.footer, paper, style.kitchenSize))
    }

    "the style is remembered, and bad or missing values give the usual ticket" {
        val values = mutableMapOf<String, Any?>()
        val repository = TicketStyleRepository(prefs(values))
        repository.load() shouldBe TicketStyle()

        val style = TicketStyle(TicketSize.TALL, TicketSize.NORMAL, "Cafetería Luna", "", "Vuelva pronto", false)
        repository.save(style)
        TicketStyleRepository(prefs(values)).load() shouldBe style

        values["client_size"] = "GIGANTE"
        values["business_name"] = "  "
        repository.load().clientSize shouldBe TicketSize.BIG
        repository.load().businessName shouldBe "LOS TACOS"
    }

    "each ticket has its own size, and no size is wider than the paper" {
        for (paper in listOf(80, 58)) for (clientSize in TicketSize.entries) for (kitchenSize in TicketSize.entries) {
            val style = TicketStyle(clientSize, kitchenSize, businessName = "N".repeat(TicketStyle.MAX_TEXT))
            withClue("$paper $clientSize $kitchenSize") {
                for ((rows, size) in listOf(client(style, paper) to clientSize, kitchen(style, paper) to kitchenSize)) {
                    rows.filter { it.text.length * (if (it.wide) 2 else 1) > EscPosPrinterLan.columnsOf(paper) }.shouldBeEmpty()
                    val dish = rows.first { "Producto" in it.text }
                    dish.wide shouldBe (size == TicketSize.BIG)
                    dish.tall shouldBe (size != TicketSize.NORMAL)
                }
            }
        }
    }

    "the texts are changed in both tickets and empty ones leave no gap" {
        val style = TicketStyle(businessName = "Cafetería ☕", thanks = "¡Vuelva pronto!", closing = " ", showPhrase = false)
        for (rows in listOf(client(style, 80), kitchen(style, 80))) {
            rows.first().text.trim() shouldBe "Cafetería"
            rows.first().centered shouldBe true
            rows.first().wide shouldBe true
            rows.last { it.text.isNotBlank() }.text.trim() shouldBe "¡Vuelva pronto!"
            rows.joinToString("\n") { it.text } shouldNotContain "LOS TACOS"
        }
        client(TicketStyle(), 80).joinToString("\n") { it.text } shouldContain "LOS TACOS"
        client(style, 80).size shouldBe client(TicketStyle(), 80).size - 2
    }
})
