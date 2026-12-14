package com.example.puntodeventa.data.printer

import com.example.puntodeventa.data.model.PrinterConfig
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.ui.tickets.SampleOrder
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.net.ServerSocket
import java.nio.charset.Charset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

class TicketCutTest : StringSpec({

    "both tickets leave enough paper after the last line so the blade does not cut through it" {
        val sample = SampleOrder(TicketStyle())
        val job = ServerSocket(0).use { server ->
            val received = async(Dispatchers.IO) { server.accept().use { it.getInputStream().readBytes() } }
            EscPosPrinterLan.printOrder(
                PrinterConfig(id = "p", name = "p", ipAddress = "127.0.0.1", port = server.localPort, paperSize = 80, autoCut = true),
                sample.client, sample.kitchen.header, sample.kitchen.items, sample.kitchen.footer
            )
            received.await().toString(Charset.forName("Cp850"))
        }
        val tickets = job.split("\u001DV\u0000")
        tickets.size shouldBe 3
        tickets.last() shouldBe ""
        tickets.dropLast(1).forEach { ticket ->
            ticket.trimEnd('\n').endsWith("Conserve su ticket") shouldBe true
            (ticket.length - ticket.trimEnd('\n').length >= 6) shouldBe true
        }
    }
})