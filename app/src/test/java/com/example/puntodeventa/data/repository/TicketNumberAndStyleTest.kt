package com.example.puntodeventa.data.repository

import android.content.SharedPreferences
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot

class TicketNumberAndStyleTest : StringSpec({

    "numbering starts over at 1 without forgetting the orders" {
        var saved = 0
        val value = slot<Int>()
        val editor = mockk<SharedPreferences.Editor>(relaxed = true)
        every { editor.putInt(any(), capture(value)) } answers { saved = value.captured; editor }
        val prefs = mockk<SharedPreferences>()
        every { prefs.getInt(any(), any()) } answers { saved }
        every { prefs.edit() } returns editor
        val numbers = TicketNumberRepository(prefs)

        numbers.next(41) shouldBe 42
        numbers.restart(41)
        numbers.next(41) shouldBe 1
        numbers.next(43) shouldBe 3
    }

    "styling a ticket adds printer commands and keeps every line" {
        val bytes = EscPosPrinterLan.styled("      LOS TACOS\nTicket: 007\nTotal:     \$20.00")
        val text = String(bytes, Charsets.ISO_8859_1)

        text shouldContain "LOS TACOS"
        text shouldContain "Ticket: 007"
        text shouldContain "Total:     \$20.00"
        text.count { it == '\n' } shouldBe 2
    }
})
