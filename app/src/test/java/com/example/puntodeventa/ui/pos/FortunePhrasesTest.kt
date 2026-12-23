package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.printer.EscPosPrinterLan
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import java.net.ServerSocket
import java.nio.charset.Charset

class FortunePhrasesTest : StringSpec({

    val today = "13/12/2026 14:35:20"
    val item = listOf(TicketLineItem(1.0, "Burrito", 55.0))

    fun ticket(number: String, date: String = today) =
        TicketFormatter.formatClientTicket(number, date, "Ana", "Pagó", item, 55.0).lines()

    "there are more than 100 different phrases" {
        FortunePhrases.all.size shouldBeGreaterThan 100
        FortunePhrases.all.groupBy { it.lowercase() }.filter { it.value.size > 1 }.keys.shouldBeEmpty()
    }

    "every phrase fits on one line of both papers" {
        FortunePhrases.all.filter { it.length !in 17..32 || it != it.trim() }.shouldBeEmpty()
    }

    "the printer can draw every phrase as written" {
        FortunePhrases.all.filter { TicketFormatter.printable(it) != it }.shouldBeEmpty()
    }

    "no phrase touches a forbidden subject" {
        val forbidden = Regex(
            "\\b(dios|santos?|santa|virgen|rez\\w*|fe|bendi\\w*|milagros?|pecado|cielos|alma|esp[ií]ritu\\w*|karma|" +
                "universo|destino|muert\\w*|mor\\w*|enferm\\w*|salud|dolor|miedo|suerte|triste\\w*|llorar|peligro\\w*|" +
                "pol[ií]tic\\w*|gobierno|president\\w*|votar?|votos?|partido|guerra|odi\\w*)\\b",
            RegexOption.IGNORE_CASE
        )
        FortunePhrases.all.filter { forbidden.containsMatchIn(it) }.shouldBeEmpty()
    }

    "the phrase goes right under the thanks, centered, and the ticket ends as before" {
        FortunePhrases.all.indices.forEach { n ->
            val lines = ticket("%03d".format(n + 1))
            val thanks = lines.indexOfFirst { it.trim() == "Gracias por su compra" }
            val phrase = lines[thanks + 1]
            FortunePhrases.all shouldContain phrase.trim()
            phrase.indexOfFirst { it != ' ' } shouldBe (48 - phrase.trim().length) / 2
            lines[thanks + 2].trim() shouldBe "Conserve su ticket"
            lines.size shouldBe thanks + 3
        }
    }

    "tickets in a row use every phrase before repeating one" {
        (1..FortunePhrases.all.size).map { FortunePhrases.forTicket("%03d".format(it), today) }
            .distinct().size shouldBe FortunePhrases.all.size
    }

    "the same ticket keeps its phrase and another day changes it" {
        ticket("001") shouldBe ticket("001")
        FortunePhrases.forTicket("001", today) shouldNotBe FortunePhrases.forTicket("001", "14/12/2026 09:00:00")
    }

    "an odd ticket number still gets a phrase" {
        for (id in listOf("", "A-7", "-5", "99999999999999", Int.MAX_VALUE.toString())) {
            FortunePhrases.all shouldContain FortunePhrases.forTicket(id, "")
        }
    }

    "on 58 mm paper each phrase prints on a line of its own" {
        val text = FortunePhrases.all.joinToString("\n") { " ".repeat((48 - it.length) / 2) + it }
        val job = ServerSocket(0).use { server ->
            val received = async(Dispatchers.IO) { server.accept().use { it.getInputStream().readBytes() } }
            EscPosPrinterLan.printTicket("127.0.0.1", text, server.localPort, 58, autoCut = false)
            received.await()
        }
        val lines = job.toString(Charset.forName("Cp850")).removePrefix("\u001B@").trimEnd('\n').lines()
        lines.map { it.trim() } shouldBe FortunePhrases.all
        lines.filter { it.length > 32 }.shouldBeEmpty()
    }

    "the kitchen ticket stays as it was" {
        val kitchen = TicketFormatter.formatInternalTicketSegmented("001", today, "Ana", "Pagó", item)
        kitchen.footer.lines().map { it.trim() } shouldBe
            listOf("Total: 1 Artículos", "Gracias por su compra", "Conserve su ticket")
    }
})
