package com.example.puntodeventa.data.printer

import com.example.puntodeventa.data.model.PrinterConfig
import com.example.puntodeventa.data.model.STATUS_CANCELLED
import com.example.puntodeventa.data.model.Service
import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.ui.pos.TicketFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.Charset

/** Sends ESC/POS jobs over a raw TCP connection to a configured LAN printer. */
object EscPosPrinterLan {
    private const val DEFAULT_PORT = 9100
    private const val DEFAULT_PAPER_SIZE = 80
    private const val CONNECT_TIMEOUT_MS = 4_000
    private const val CONNECT_ATTEMPTS = 3
    private const val QUICK_TIMEOUT_MS = 2_000
    private const val QUICK_ATTEMPTS = 2
    private const val RETRY_DELAY_MS = 700L
    private const val CLOSE_GRACE_MS = 300L
    private val printMutex = Mutex()
    internal var overallTimeoutMs = 25_000L
    private const val ESC_POS_PROTOCOL = "ESC/POS"
    private val CHARSET = Charset.forName("Cp850")

    private val ESC_INIT = byteArrayOf(0x1B, 0x40)
    private val ESC_CUT = byteArrayOf(0x1D, 0x56, 0x00)
    private val ESC_NORMAL_SIZE = byteArrayOf(0x1B, 0x21, 0x00)
    private val ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private const val MODE_BOLD: Byte = 0x08
    private const val MODE_TALL_BOLD: Byte = 0x18
    private const val MODE_BIG: Byte = 0x38
    // The blade sits above the print head: with less paper than this it cuts through the last line.
    private const val NEW_LINE: Byte = 0x0A
    private val PAPER_FEED = "\n".repeat(6).toByteArray(CHARSET)

    /** Legacy API: prints at port 9100 on 80 mm paper and cuts. */
    suspend fun printTicket(ipAddress: String, ticketText: String) =
        printTicket(ipAddress, ticketText, DEFAULT_PORT, DEFAULT_PAPER_SIZE, autoCut = true)

    /** Prints one ticket using explicit network and paper settings. */
    suspend fun printTicket(
        ipAddress: String,
        ticketText: String,
        port: Int,
        paperSize: Int,
        autoCut: Boolean,
        design: TicketDesign = TicketStyle().client
    ) = withPrinter(ipAddress, port) { output ->
        writeClientTicket(output, ticketText, paperSize, autoCut, design)
    }

    /** Legacy API: prints both tickets through one connection using historical defaults. */
    suspend fun printDoubleTicket(
        ipAddress: String,
        clientTicketText: String,
        internalTicketText: String
    ) = printDoubleTicket(
        ipAddress, clientTicketText, internalTicketText,
        DEFAULT_PORT, DEFAULT_PAPER_SIZE, autoCut = true
    )


    /** Prints two normal-size tickets with explicit settings over one TCP connection. */
    suspend fun printDoubleTicket(
        ipAddress: String,
        clientTicketText: String,
        internalTicketText: String,
        port: Int,
        paperSize: Int,
        autoCut: Boolean
    ) = withPrinter(ipAddress, port) { output ->
        writeClientTicket(output, clientTicketText, paperSize, autoCut, TicketStyle().client)
        writeNormalTicket(output, fitToPaper(internalTicketText, paperSize), autoCut)
    }

    /** Legacy API: prints the internal items in double height with historical defaults. */
    suspend fun printInternalTicketWithDoubleHeight(
        ipAddress: String,
        headerText: String,
        itemsText: String,
        footerText: String
    ) = printInternalTicketWithDoubleHeight(
        ipAddress, headerText, itemsText, footerText,
        DEFAULT_PORT, DEFAULT_PAPER_SIZE, autoCut = true
    )

    /** Prints a segmented internal ticket with double-height items. */
    suspend fun printInternalTicketWithDoubleHeight(
        ipAddress: String,
        headerText: String,
        itemsText: String,
        footerText: String,
        port: Int,
        paperSize: Int,
        autoCut: Boolean,
        design: TicketDesign = TicketStyle().kitchen
    ) = withPrinter(ipAddress, port) { output ->
        writeInternalTicket(
            output,
            kitchenTicket(headerText, itemsText, footerText, paperSize, design),
            autoCut
        )
    }

    /**
     * Prints the client and internal tickets through exactly one connection to [printer].
     * [style] says how each one looks. [quick] gives up soon if the printer is not there. (spec 28, Req 2.3)
     */
    suspend fun printOrder(
        printer: PrinterConfig,
        clientTicketText: String,
        internalHeader: String,
        internalItems: String,
        internalFooter: String,
        style: TicketStyle = TicketStyle(),
        client: Boolean = true,
        kitchen: Boolean = true,
        quick: Boolean = false
    ) {
        requireEscPos(printer)
        withPrinter(printer.ipAddress, printer.port, quick) { output ->
            if (client) writeClientTicket(output, clientTicketText, printer.paperSize, printer.autoCut, style.client)
            if (kitchen) writeInternalTicket(
                output,
                kitchenTicket(internalHeader, internalItems, internalFooter, printer.paperSize, style.kitchen),
                printer.autoCut
            )
        }
    }

    /** Legacy API: tests port 9100 on 80 mm paper and cuts. */
    suspend fun testConnection(ipAddress: String) =
        testConnection(ipAddress, DEFAULT_PORT, DEFAULT_PAPER_SIZE, autoCut = true)

    /** Tests a printer endpoint using explicit settings. */
    suspend fun testConnection(
        ipAddress: String,
        port: Int,
        paperSize: Int,
        autoCut: Boolean
    ) = printTicket(
        ipAddress,
        "Prueba de Conexion Exitosa",
        port,
        paperSize,
        autoCut
    )

    /** Tests the configured printer and rejects unsupported protocols before connecting. */
    suspend fun testConfiguredPrinter(printer: PrinterConfig) {
        requireEscPos(printer)
        testConnection(printer.ipAddress, printer.port, printer.paperSize, printer.autoCut)
    }


    private suspend fun withPrinter(
        ipAddress: String,
        port: Int,
        quick: Boolean = false,
        block: (OutputStream) -> Unit
    ) {
        require(ipAddress.isNotBlank()) { "La dirección IP de la impresora está vacía" }
        require(port in 1..65535) { "El puerto debe estar entre 1 y 65535" }
        // Most of these printers accept one connection at a time, so jobs take turns.
        printMutex.withLock {
            val start = System.nanoTime()
            try {
                withTimeout(overallTimeoutMs) { send(ipAddress, port, quick, block) }
            } catch (e: Exception) {
                val expired = System.nanoTime() - start >= overallTimeoutMs * 1_000_000
                if (expired) throw IOException("la impresora dejó de responder", e)
                throw e
            }
        }
    }

    private suspend fun send(ipAddress: String, port: Int, quick: Boolean, block: (OutputStream) -> Unit) =
        withContext(Dispatchers.IO) {
            val socket = connectWithRetry(ipAddress, port, quick)
            // A blocked write ignores cancellation; closing the socket is what frees it.
            val guard = launch {
                try { awaitCancellation() } finally { runCatching { socket.close() } }
            }
            try {
                socket.soTimeout = CONNECT_TIMEOUT_MS
                val output = socket.getOutputStream()
                block(output)
                output.flush()
                // Send FIN and give the printer a moment so the end of the ticket is not cut off.
                socket.shutdownOutput()
                delay(CLOSE_GRACE_MS)
            } finally {
                guard.cancel()
                runCatching { socket.close() }
            }
        }

    /**
     * A printer that is asleep or still busy often refuses the first connection. Only the
     * connection is retried: nothing has been sent yet, so a ticket can never print twice.
     */
    private suspend fun connectWithRetry(ipAddress: String, port: Int, quick: Boolean): Socket {
        val timeout = if (quick) QUICK_TIMEOUT_MS else CONNECT_TIMEOUT_MS
        val attempts = if (quick) QUICK_ATTEMPTS else CONNECT_ATTEMPTS
        var attempt = 1
        while (true) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(ipAddress, port), timeout)
                return socket
            } catch (e: IOException) {
                runCatching { socket.close() }
                if (attempt++ >= attempts) {
                    throw IOException("no se encontró la impresora. Revisa que esté encendida y en la misma red", e)
                }
                delay(RETRY_DELAY_MS)
            }
        }
    }

    private fun writeNormalTicket(output: OutputStream, text: String, autoCut: Boolean) {
        output.write(ESC_INIT)
        output.write(styled(text))
        finishTicket(output, autoCut)
    }

    private fun writeClientTicket(
        output: OutputStream,
        text: String,
        paperSize: Int,
        autoCut: Boolean,
        design: TicketDesign
    ) {
        output.write(ESC_INIT)
        output.write(clientTicket(text, paperSize, design))
        finishTicket(output, autoCut)
    }

    private fun writeInternalTicket(output: OutputStream, ticket: ByteArray, autoCut: Boolean) {
        output.write(ESC_INIT)
        output.write(ticket)
        finishTicket(output, autoCut)
    }

    /** The whole kitchen ticket, without the paper feed and the cut. */
    internal fun kitchenTicket(
        header: String,
        items: String,
        footer: String,
        paperSize: Int,
        design: TicketDesign
    ): ByteArray = styled(fitToPaper(header, paperSize), design.nameSize, columnsOf(paperSize)) + NEW_LINE +
        kitchenItems(items, paperSize, design.bodySize) +
        (if (design.spaceBeforeTotal) byteArrayOf(NEW_LINE) else byteArrayOf()) +
        styled(fitToPaper(footer.substringBefore('\n'), paperSize)) + NEW_LINE +
        ending(footer.substringAfter('\n', ""), paperSize, design.endSize)

    /** Thanks, phrase and last line, centered in the chosen size. */
    private fun ending(text: String, paperSize: Int, size: TicketSize): ByteArray {
        if (text.isBlank()) return byteArrayOf()
        if (size == TicketSize.NORMAL) return styled(fitToPaper(text, paperSize)) + NEW_LINE
        val width = columnsOf(paperSize) / size.widthFactor
        val rows = text.split('\n').filter { it.isNotBlank() }.flatMap { wrap(it.trim(), width) }
        return sized(rows.map { " ".repeat((width - it.length) / 2) + it }, size)
    }

    internal fun columnsOf(paperSize: Int): Int = if (paperSize == 58) NARROW else WIDE

    private fun modeOf(size: TicketSize): Byte = when (size) {
        TicketSize.NORMAL -> 0
        TicketSize.TALL -> MODE_TALL_BOLD
        TicketSize.BIG -> MODE_BIG
    }

    /**
     * What the cook reads: quantity, dish, options and notes. Big letters halve the columns (24 on
     * 80 mm, 16 on 58 mm), so lines are wrapped between words, indented.
     */
    internal fun kitchenItems(items: String, paperSize: Int, size: TicketSize = TicketSize.BIG): ByteArray {
        val columns = columnsOf(paperSize)
        val out = ByteArrayOutputStream()
        var first = true
        for (line in items.split('\n').filter { it.isNotBlank() }) {
            if (line.all { it == '-' }) {
                out.write("${"-".repeat(columns)}\n".toByteArray(CHARSET))
                first = true
                continue
            }
            val isDish = line.first().isDigit()
            // A blank line between dishes keeps each one with its own notes.
            if (isDish && !first) out.write('\n'.code)
            first = false

            out.write(sized(itemRows(line, columns / size.widthFactor), size))
        }
        return out.toByteArray()
    }

    /** A dish, or one of its options or notes, wrapped between words and indented. */
    private fun itemRows(line: String, width: Int): List<String> {
        val margin = if (line.first().isDigit()) "" else "  "
        val head = wrap(line, width - margin.length).first()
        val rest = line.drop(head.length).trim()
        return listOf(margin + head) + if (rest.isEmpty()) emptyList() else wrap(rest, width - 2).map { "  $it" }
    }

    private fun sized(rows: List<String>, size: TicketSize): ByteArray {
        val out = ByteArrayOutputStream()
        for (row in rows) {
            out.write(byteArrayOf(0x1B, 0x21, modeOf(size)))
            out.write("$row\n".toByteArray(CHARSET))
        }
        out.write(ESC_NORMAL_SIZE)
        return out.toByteArray()
    }

    /** Puts [amount] at the right end of the last row, or on a row of its own when it does not fit. */
    private fun withAmount(rows: List<String>, amount: String, width: Int): List<String> {
        val last = rows.last()
        return if (last.length + 1 + amount.length <= width) {
            rows.dropLast(1) + (last.padEnd(width - amount.length) + amount)
        } else {
            rows + amount.padStart(width)
        }
    }

    /**
     * The client ticket with each part in the size chosen in [design]. It starts from the stored
     * 48-column text, so old orders can be reprinted in any size too. A text that is not a sale is
     * printed as it is.
     */
    internal fun clientTicket(
        text: String,
        paperSize: Int,
        design: TicketDesign = TicketStyle().client
    ): ByteArray {
        val size = design.bodySize
        val lines = text.split('\n').map { it.removeSuffix("\r") }
        val titles = lines.indexOfFirst { it.startsWith("CANT ") && it.endsWith("IMPORTE") }
        // The separator above the money, which starts with the discount when there is one.
        val subtotal = lines.indexOfFirst { it.startsWith("Subtotal") }
        val end = lines.take(subtotal.coerceAtLeast(0)).indexOfLast { line -> line.isNotEmpty() && line.all { it == '-' } }
        if (titles < 0 || end <= titles) return styled(fitToPaper(text, paperSize))

        // The stored text always has "-" and "*"; the chosen signs go in now, so any order can be
        // reprinted with them. (spec 20, Req 2.3)
        val quantitySymbol = TicketStyle.symbol(TicketFormatter.printable(design.quantitySymbol)).let { if (it.isEmpty()) "" else "$it " }
        val optionSymbol = TicketStyle.symbol(TicketFormatter.printable(design.optionSymbol)).ifEmpty { "-" }
        val noteSymbol = TicketStyle.symbol(TicketFormatter.printable(design.noteSymbol)).ifEmpty { "*" }

        val columns = columnsOf(paperSize)
        val width = columns / size.widthFactor
        // The closing texts come after the last separator.
        val bottom = lines.indexOfLast { line -> line.isNotEmpty() && line.all { it == '-' } } + 1
        val ending = ending(lines.drop(bottom).joinToString("\n"), paperSize, design.endSize)
        val out = ByteArrayOutputStream()
        fun normal(line: String) {
            out.write(styled(fitToPaper(line, paperSize), design.nameSize, columns))
            out.write('\n'.code)
        }
        if (size == TicketSize.NORMAL) {
            val body = lines.subList(titles, end).flatMap { withSymbols(it, optionSymbol, noteSymbol) }
            normal((lines.take(titles) + body + lines.subList(end, bottom)).joinToString("\n"))
            return out.toByteArray() + ending
        }
        normal(lines.take(titles).joinToString("\n"))

        var first = true
        var index = titles + 1
        while (index < end) {
            val line = lines[index++]
            val dish = DISH_LINE.find(line)
            when {
                dish != null -> {
                    if (!first) out.write('\n'.code)
                    first = false
                    val (quantity, name, amount) = dish.destructured
                    out.write(sized(withAmount(itemRows("$quantity $quantitySymbol$name", width), amount, width), size))
                }
                GIVEN_LINE.matches(line) -> {
                    if (!first) out.write('\n'.code)
                    first = false
                    val (given, amount) = GIVEN_LINE.find(line)!!.destructured
                    out.write(sized(withAmount(itemRows(given, width), amount, width), size))
                }
                line.startsWith(NOTE_PREFIX) -> {
                    // The stored note is cut every 35 characters, even inside a word: join it again.
                    var note = line.removePrefix(NOTE_PREFIX)
                    while (index < end && lines[index].startsWith(NOTE_MARGIN)) {
                        note += lines[index++].removePrefix(NOTE_MARGIN)
                    }
                    out.write(sized(itemRows("$noteSymbol ${note.trim()}", width), size))
                }
                line.trimStart().startsWith("- ") -> 
                    out.write(sized(itemRows(optionSymbol + line.trim().drop(1), width), size))
                else -> {
                    normal(line)
                    first = true
                }
            }
        }

        for (line in lines.subList(end, bottom)) {
            val money = BIG_AMOUNT.find(line)
            if (money == null) {
                normal(line)
            } else {
                val (label, amount) = money.destructured
                out.write(sized(withAmount(wrap(label, width), amount, width), size))
            }
        }
        return out.toByteArray() + ending
    }

    /** An option or note of the 48-column text with its sign changed; any other line stays the same. */
    private fun withSymbols(line: String, option: String, note: String): List<String> {
        val body = line.trimStart()
        val changed = when {
            line.startsWith(NOTE_PREFIX) -> note + body.drop(1)
            line.startsWith(OPTION_PREFIX) -> option + body.drop(1)
            else -> return listOf(line)
        }
        return wrap(changed, WIDE - OPTION_MARGIN.length).map { OPTION_MARGIN + it }
    }

    /**
     * The business name goes centered in [nameSize], the ticket number big, and the customer, the total
     * and an unpaid status stand out. The text itself is not changed.
     */
    internal fun styled(text: String, nameSize: TicketSize = TicketSize.BIG, columns: Int = NARROW): ByteArray {
        val out = ByteArrayOutputStream()
        val lines = text.split('\n')
        val hasTitle = lines.getOrNull(1)?.startsWith("Ticket: ") == true
        lines.forEachIndexed { index, line ->
            if (index > 0) out.write('\n'.code)
            val title = hasTitle && index == 0
            val mode = when {
                // A long name at double width would not fit in one line.
                title && nameSize == TicketSize.BIG && line.trim().length > columns / 2 -> MODE_TALL_BOLD
                title -> modeOf(nameSize)
                line.startsWith("Ticket: ") -> MODE_BIG
                line.startsWith("Nombre: ") -> MODE_TALL_BOLD
                line.startsWith("Total:") && line.contains('$') -> MODE_TALL_BOLD
                line in STANDS_OUT -> MODE_TALL_BOLD
                line == "No pagó" || line == "Paga después" -> MODE_BOLD
                else -> null
            }
            if (title) out.write(ALIGN_CENTER)
            if (mode != null) out.write(byteArrayOf(0x1B, 0x21, mode))
            out.write((if (title) line.trim() else line).toByteArray(CHARSET))
            if (mode != null) out.write(ESC_NORMAL_SIZE)
            if (title) out.write(ALIGN_LEFT)
        }
        return out.toByteArray()
    }

    private fun finishTicket(output: OutputStream, autoCut: Boolean) {
        output.write(PAPER_FEED)
        if (autoCut) output.write(ESC_CUT)
    }

    private fun fitToPaper(text: String, paperSize: Int): String {
        if (paperSize == 80) return text // Preserve the established 48-column output byte-for-byte.
        require(paperSize == 58) { "Tamaño de papel no compatible: $paperSize mm. Use 58 u 80 mm." }

        return text.split('\n').flatMap { narrow(it.removeSuffix("\r")) }.joinToString("\n")
    }

    /** What the order needs people to notice: where it is eaten, or that it was changed. */
    const val ADDED = "AGREGAR AL PEDIDO"
    private val STANDS_OUT = Service.entries.map { it.printed } + ADDED + STATUS_CANCELLED

    private const val OPTION_MARGIN = "      "
    private const val OPTION_PREFIX = "$OPTION_MARGIN- "
    private const val NOTE_PREFIX = "$OPTION_MARGIN* Nota: "
    private val NOTE_MARGIN = " ".repeat(13)
    private val DISH_LINE = Regex("^((?:\\d+ )?\\d+/\\d+|\\d+(?:\\.\\d+)?) +(\\S.*?) +(\\$\\S+)$")
    /** What is given instead of the quantity, "1 metro cúbico de Arena". (spec 32, Req 2.1) */
    private val GIVEN_LINE = Regex("^ (\\d.*?) +(\\$\\S+)$")
    private val BIG_AMOUNT = Regex("^(Total:|Pago .*:|Cambio:|Resta por pagar:) +(\\$\\S+)$")
    private const val NARROW = 32
    private const val WIDE = 48
    private val AMOUNT_COLUMN = Regex("^(.*?) {2,}(-?\\$\\S+|IMPORTE)$")

    /** One 80 mm line laid out again for 32 columns. */
    private fun narrow(line: String): List<String> {
        if (line.length <= NARROW) return listOf(line)
        val text = line.trimEnd()
        if (text.all { it == '-' }) return listOf("-".repeat(NARROW))

        AMOUNT_COLUMN.find(text)?.let { match ->
            val (label, amount) = match.destructured
            val rows = wrap(label, NARROW - amount.length - 1)
            return listOf(rows.first().padEnd(NARROW - amount.length) + amount) + rows.drop(1)
        }

        val body = text.trimStart()
        val indent = text.length - body.length
        val centred = indent > 6 && indent != 13 && !body.startsWith("-") && !body.startsWith("*")
        if (centred && body.length <= NARROW) return listOf(" ".repeat((NARROW - body.length) / 2) + body)

        val margin = " ".repeat(indent.coerceAtMost(6))
        return wrap(body, NARROW - margin.length).map { margin + it }
    }

    /** Breaks between words; only a word longer than the line itself is cut. */
    private fun wrap(text: String, width: Int): List<String> {
        val rows = mutableListOf<String>()
        var left = text.trimEnd()
        while (left.length > width) {
            val space = left.lastIndexOf(' ', width)
            val cut = if (space > left.indexOfFirst { it != ' ' } && space > width / 2) space else width
            rows += left.take(cut).trimEnd()
            left = left.drop(cut).trimStart()
        }
        rows += left
        return rows
    }

    private fun requireEscPos(printer: PrinterConfig) {
        require(printer.protocol.trim().equals(ESC_POS_PROTOCOL, ignoreCase = true)) {
            "Protocolo no compatible: ${printer.protocol}. Solo se admite ESC/POS."
        }
    }
}
