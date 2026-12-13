package com.example.puntodeventa.data.printer

import com.example.puntodeventa.data.model.PrinterConfig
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
    private const val BUSINESS_NAME = "LOS TACOS"
    private const val MODE_BOLD: Byte = 0x08
    private const val MODE_TALL_BOLD: Byte = 0x18
    private const val MODE_BIG: Byte = 0x38
    private val PAPER_FEED = "\n\n\n".toByteArray(CHARSET)

    /** Legacy API: prints at port 9100 on 80 mm paper and cuts. */
    suspend fun printTicket(ipAddress: String, ticketText: String) =
        printTicket(ipAddress, ticketText, DEFAULT_PORT, DEFAULT_PAPER_SIZE, autoCut = true)

    /** Prints one ticket using explicit network and paper settings. */
    suspend fun printTicket(
        ipAddress: String,
        ticketText: String,
        port: Int,
        paperSize: Int,
        autoCut: Boolean
    ) = withPrinter(ipAddress, port) { output ->
        writeNormalTicket(output, fitToPaper(ticketText, paperSize), autoCut)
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
        writeNormalTicket(output, fitToPaper(clientTicketText, paperSize), autoCut)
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
        autoCut: Boolean
    ) = withPrinter(ipAddress, port) { output ->
        writeInternalTicket(
            output,
            fitToPaper(headerText, paperSize),
            itemsText,
            fitToPaper(footerText, paperSize),
            paperSize,
            autoCut
        )
    }

    /**
     * Prints the client and internal tickets through exactly one connection to [printer].
     * The internal item section uses double-height text.
     */
    suspend fun printOrder(
        printer: PrinterConfig,
        clientTicketText: String,
        internalHeader: String,
        internalItems: String,
        internalFooter: String
    ) {
        requireEscPos(printer)
        withPrinter(printer.ipAddress, printer.port) { output ->
            writeNormalTicket(
                output,
                fitToPaper(clientTicketText, printer.paperSize),
                printer.autoCut
            )
            writeInternalTicket(
                output,
                fitToPaper(internalHeader, printer.paperSize),
                internalItems,
                fitToPaper(internalFooter, printer.paperSize),
                printer.paperSize,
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
        block: (OutputStream) -> Unit
    ) {
        require(ipAddress.isNotBlank()) { "La dirección IP de la impresora está vacía" }
        require(port in 1..65535) { "El puerto debe estar entre 1 y 65535" }
        // Most of these printers accept one connection at a time, so jobs take turns.
        printMutex.withLock {
            val start = System.nanoTime()
            try {
                withTimeout(overallTimeoutMs) { send(ipAddress, port, block) }
            } catch (e: Exception) {
                val expired = System.nanoTime() - start >= overallTimeoutMs * 1_000_000
                if (expired) throw IOException("la impresora dejó de responder", e)
                throw e
            }
        }
    }

    private suspend fun send(ipAddress: String, port: Int, block: (OutputStream) -> Unit) =
        withContext(Dispatchers.IO) {
            val socket = connectWithRetry(ipAddress, port)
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
    private suspend fun connectWithRetry(ipAddress: String, port: Int): Socket {
        var attempt = 1
        while (true) {
            val socket = Socket()
            try {
                socket.connect(InetSocketAddress(ipAddress, port), CONNECT_TIMEOUT_MS)
                return socket
            } catch (e: IOException) {
                runCatching { socket.close() }
                if (attempt++ >= CONNECT_ATTEMPTS) throw e
                delay(RETRY_DELAY_MS)
            }
        }
    }

    private fun writeNormalTicket(output: OutputStream, text: String, autoCut: Boolean) {
        output.write(ESC_INIT)
        output.write(styled(text))
        finishTicket(output, autoCut)
    }

    private fun writeInternalTicket(
        output: OutputStream,
        header: String,
        items: String,
        footer: String,
        paperSize: Int,
        autoCut: Boolean
    ) {
        output.write(ESC_INIT)
        output.write(styled(header))
        output.write('\n'.code)
        output.write(kitchenItems(items, paperSize))
        output.write(styled(footer))
        finishTicket(output, autoCut)
    }

    /**
     * What the cook reads: quantity, dish, options and notes at double width and height. That halves
     * the columns (24 on 80 mm, 16 on 58 mm), so lines are wrapped between words, indented.
     */
    internal fun kitchenItems(items: String, paperSize: Int): ByteArray {
        val columns = if (paperSize == 58) NARROW else WIDE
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

            val width = columns / 2
            val margin = if (isDish) "" else "  "
            val head = wrap(line, width - margin.length).first()
            val rest = line.drop(head.length).trim()
            val rows = listOf(margin + head) +
                if (rest.isEmpty()) emptyList() else wrap(rest, width - 2).map { "  $it" }
            for (row in rows) {
                out.write(byteArrayOf(0x1B, 0x21, MODE_BIG))
                out.write("$row\n".toByteArray(CHARSET))
            }
            out.write(ESC_NORMAL_SIZE)
        }
        return out.toByteArray()
    }

    /**
     * The business name goes big and centered, the ticket number big, and the customer, the total
     * and an unpaid status stand out. The text itself is not changed.
     */
    internal fun styled(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        text.split('\n').forEachIndexed { index, line ->
            if (index > 0) out.write('\n'.code)
            val title = line.trim() == BUSINESS_NAME
            val mode = when {
                title || line.startsWith("Ticket: ") -> MODE_BIG
                line.startsWith("Nombre: ") -> MODE_TALL_BOLD
                line.startsWith("Total:") && line.contains('$') -> MODE_TALL_BOLD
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

    private const val NARROW = 32
    private const val WIDE = 48
    private val AMOUNT_COLUMN = Regex("^(.*?) {2,}(\\$\\S+|IMPORTE)$")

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
