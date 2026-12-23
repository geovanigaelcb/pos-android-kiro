package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.data.model.Payment
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.QuantityAs
import com.example.puntodeventa.data.model.Service
import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.model.cents
import com.example.puntodeventa.data.model.isSaidExactly
import java.math.BigDecimal
import com.example.puntodeventa.data.model.quantityLabel
import java.math.RoundingMode
import java.nio.charset.Charset
import java.text.Normalizer

/**
 * Data class representing a single line item on a ticket.
 */
data class TicketLineItem(
    val quantity: Double,
    val productName: String,
    val lineTotal: Double, // only used for client ticket
    val customizations: List<String> = emptyList(), // display names of selected customization options
    val extraNotes: String = "", // notas adicionales del cajero
    val isDivider: Boolean = false,
    /** What one of it is, "8 m³", when it is known. (spec 32, Req 2) */
    val gives: Gives? = null
) {
    internal fun givenText(short: Boolean = false): String? = if (isDivider) null else gives?.ticketText(quantity, short, pieces = !isSaidExactly(quantity))
}

/** Discounts, payments in parts and what is left to pay. (specs 25 and 26) */
data class TicketMoney(
    val discount: Double = 0.0,
    val discountNote: String = "",
    /** Only when it was not paid whole at once; the change is already taken out. */
    val payments: List<Payment> = emptyList(),
    val owed: Double = 0.0
)

/**
 * Holds the internal ticket text split into three segments so that
 * the printer can apply Double Height exclusively to the items section.
 */
data class InternalTicketSegments(
    val header: String,  // From title through column header + separator
    val items: String,   // Product rows (including customization sub-lines, notes, and divider dashes)
    val footer: String   // "Total: N Artículos" + footer lines
)

/**
 * Pure utility object for ticket formatting, currency display, and tax calculations.
 * No side effects — all functions are deterministic.
 */
object TicketFormatter {

    /**
     * Formats a monetary amount as "$X.XX" with HALF_UP rounding.
     * No thousands separator, leading $ sign, exactly 2 decimal places.
     */
    fun formatCurrency(amount: Double): String {
        val rounded = BigDecimal(amount)
            .setScale(2, RoundingMode.HALF_UP)
        return "$${rounded.toPlainString()}"
    }

    /**
     * Calculates subtotal from total by dividing by 1.16, rounded HALF_UP to 2 decimal places.
     */
    fun calculateSubtotal(total: Double): Double {
        return BigDecimal(total)
            .divide(BigDecimal("1.16"), 2, RoundingMode.HALF_UP)
            .toDouble()
    }

    /**
     * Calculates IVA such that SUBTOTAL + IVA = TOTAL exactly.
     * Computed as total - calculateSubtotal(total) to guarantee the invariant.
     */
    fun calculateIva(total: Double): Double {
        val subtotal = calculateSubtotal(total)
        return BigDecimal(total)
            .setScale(2, RoundingMode.HALF_UP)
            .subtract(BigDecimal(subtotal).setScale(2, RoundingMode.HALF_UP))
            .toDouble()
    }

    private val SAME_AS = mapOf(
        '\u201C' to "\"", '\u201D' to "\"", '\u201E' to "\"", '\u2018' to "'", '\u2019' to "'",
        '\u2013' to "-", '\u2014' to "-", '\u2026' to "...", '\u2022' to "*", '\u00A0' to " "
    )

    /**
     * Only what the printer can draw: typographic signs become plain ones, emoji go away, and line
     * breaks or control codes (which the printer would obey) become spaces.
     */
    internal fun printable(text: String): String {
        val encoder = Charset.forName("Cp850").newEncoder()
        return buildString {
            for (char in Normalizer.normalize(text, Normalizer.Form.NFC)) {
                val plain = SAME_AS[char]
                when {
                    plain != null -> append(plain)
                    char.isISOControl() -> append(' ')
                    encoder.canEncode(char) -> append(char)
                }
            }
        }
    }

    private fun TicketLineItem.printable() = copy(
        productName = printable(productName).ifBlank { "(sin nombre)" },
        customizations = customizations.map(::printable),
        extraNotes = printable(extraNotes)
    )

    /** Ready for [mode]: with both, what is given goes as the first line under the product. (spec 32, Req 2.1) */
    private fun List<TicketLineItem>.readyFor(mode: QuantityAs) = map { item ->
        val given = if (mode == QuantityAs.BOTH) item.givenText() else null
        (if (given == null) item else item.copy(customizations = listOf(given) + item.customizations)).printable()
    }

    /**
     * "1 metro cúbico de Arena", or null when the line goes with its quantity. A quantity that would be
     * rounded, like 2.0355 trips, says what is given anyway. (spec 33, Req 2.1)
     */
    private fun givenLine(item: TicketLineItem, mode: QuantityAs, short: Boolean = false): String? =
        if (mode == QuantityAs.BOTH || (mode == QuantityAs.SOLD && isSaidExactly(item.quantity))) null
        else item.givenText(short)?.let { "${printable(it)} de ${item.productName}" }

    /** A line that says what is given is one article, not an eighth of one. */
    private fun articles(items: List<TicketLineItem>, mode: QuantityAs): String = quantityLabel(
        items.filter { !it.isDivider }.sumOf { if (givenLine(it, mode) != null) 1.0 else it.quantity }
    )

    private const val TICKET_WIDTH = 48
    private val SEPARATOR = "-".repeat(TICKET_WIDTH)

    /**
     * Formats the client-facing ticket with full itemized pricing, tax breakdown, and totals.
     * Pure function: same inputs always produce the same output.
     */
    fun formatClientTicket(
        ticketId: String,
        dateTime: String,
        customerName: String,
        paymentStatus: String,
        items: List<TicketLineItem>,
        totalAmount: Double,
        cashReceived: Double = 0.0,
        change: Double = 0.0,
        design: TicketDesign = TicketStyle().client,
        service: Service? = null,
        money: TicketMoney = TicketMoney()
    ): String {
        val sb = StringBuilder()

        // Header
        sb.appendCentered(design.businessName.printed)
        sb.appendLine("Ticket: $ticketId")
        sb.appendLine(dateTime)
        sb.appendLine("Nombre: ${printable(customerName)}")
        service?.let { sb.appendLine(it.printed) }
        sb.appendLine(paymentStatus)
        sb.appendLine(SEPARATOR)
        sb.append(clientBody(items, totalAmount, cashReceived, change, money, design.quantityAs))

        // Footer
        sb.appendEnd(design, ticketId, dateTime)

        return sb.toString().trimEnd('\n')
    }

    /** From the column titles to the separator below the total. */
    private fun clientBody(
        items: List<TicketLineItem>,
        totalAmount: Double,
        cashReceived: Double,
        change: Double,
        money: TicketMoney,
        quantityAs: QuantityAs
    ): String {
        val sb = StringBuilder()

        // Items table header: CANT(5) + DESCRIPCION(30) + IMPORTE(13) = 48
        sb.appendLine("CANT ".padEnd(5) + "DESCRIPCION".padEnd(30) + "IMPORTE".padStart(13))

        // Items
        for (item in items.readyFor(quantityAs)) {
            if (item.isDivider) {
                sb.appendLine("-".repeat(48))
                continue
            }
            val (qty, name) = quantityAndName(item, quantityAs)
            val amount = formatCurrency(item.lineTotal).padStart(13)
            sb.appendLine("$qty$name$amount")
            for (customization in item.customizations) {
                sb.appendLine("      - ${customization.take(40)}")
            }
            val notesBlock = formatExtraNotes(item.extraNotes)
            if (notesBlock.isNotEmpty()) {
                sb.append(notesBlock)
            }
        }

        sb.appendLine(SEPARATOR)
        sb.append(formatFinancialSection(totalAmount, cashReceived, change, money))
        sb.appendLine(SEPARATOR)
        return sb.toString()
    }

    /**
     * The ticket of an order that changed after it was printed: same header and closing texts, with the
     * products, the total and the payments of now. (spec 25, Req 2.4)
     */
    fun rewriteClientTicket(
        text: String,
        paymentStatus: String,
        items: List<TicketLineItem>,
        totalAmount: Double,
        money: TicketMoney,
        quantityAs: QuantityAs = QuantityAs.SOLD
    ): String {
        val lines = text.split('\n')
        val first = lines.indexOf(SEPARATOR)
        val last = lines.lastIndexOf(SEPARATOR)
        // The status is always the line above the first separator.
        if (first < 1 || last <= first) return text
        val head = lines.take(first - 1) + paymentStatus + SEPARATOR
        val body = clientBody(items, totalAmount, 0.0, 0.0, money, quantityAs).trimEnd('\n')
        return (head + body + lines.drop(last + 1)).joinToString("\n")
    }

    /**
     * Formats the internal ticket (kitchen copy) with item quantities and names,
     * but NO prices. Includes a total article count line.
     * Pure function: same inputs always produce the same output.
     */
    fun formatInternalTicket(
        ticketId: String,
        dateTime: String,
        customerName: String,
        paymentStatus: String,
        items: List<TicketLineItem>,
        design: TicketDesign = TicketStyle().kitchen,
        service: Service? = null
    ): String {
        val sb = StringBuilder()

        // Header
        sb.appendCentered(design.businessName.printed)
        sb.appendLine("Ticket: $ticketId")
        sb.appendLine(dateTime)
        sb.appendLine("Nombre: ${printable(customerName)}")
        service?.let { sb.appendLine(it.printed) }
        sb.appendLine(paymentStatus)
        sb.appendLine(SEPARATOR)

        // Items table header: CANT(5) + DESCRIPCION(30) + IMPORTE(13) = 48
        sb.appendLine("CANT ".padEnd(5) + "DESCRIPCION".padEnd(30) + "IMPORTE".padStart(13))
        sb.appendLine(SEPARATOR)

        // Item lines: quantity + product name + trailing spaces (no price)
        for (item in items.readyFor(design.quantityAs)) {
            if (item.isDivider) {
                sb.appendLine("-".repeat(48))
                continue
            }
            val (qty, name) = quantityAndName(item, design.quantityAs)
            val emptyPrice = "".padStart(13)
            sb.appendLine("$qty$name$emptyPrice")
            for (customization in item.customizations) {
                sb.appendLine("      - ${customization.take(40)}")
            }
            val notesBlock = formatExtraNotes(item.extraNotes)
            if (notesBlock.isNotEmpty()) {
                sb.append(notesBlock)
            }
        }

        // Total article count (directly after last item, no separator) — excludes dividers
        sb.appendLine("Total: ${articles(items, design.quantityAs)} Artículos")

        // Footer
        sb.appendEnd(design, ticketId, dateTime)

        return sb.toString().trimEnd('\n')
    }

    /**
     * Formats the internal ticket (kitchen copy) segmented into three parts:
     * header, items, and footer. This allows the printer to apply ESC/POS
     * commands (e.g., Double Height) exclusively to the items section.
     * Pure function: same inputs always produce the same output.
     */
    fun formatInternalTicketSegmented(
        ticketId: String,
        dateTime: String,
        customerName: String,
        paymentStatus: String,
        items: List<TicketLineItem>,
        design: TicketDesign = TicketStyle().kitchen,
        service: Service? = null
    ): InternalTicketSegments {
        val headerSb = StringBuilder()

        // Header: title through column header + separator
        headerSb.appendCentered(design.businessName.printed)
        headerSb.appendLine("Ticket: $ticketId")
        headerSb.appendLine(dateTime)
        headerSb.appendLine("Nombre: ${printable(customerName)}")
        service?.let { headerSb.appendLine(it.printed) }
        headerSb.appendLine(paymentStatus)
        headerSb.appendLine(SEPARATOR)

        val itemsSb = StringBuilder()
        val quantitySymbol = symbolOf(design.quantitySymbol)
        // Options and notes always start with a sign, so they are never read as a dish.
        val optionSymbol = symbolOf(design.optionSymbol).ifEmpty { "-" }
        val noteSymbol = symbolOf(design.noteSymbol).ifEmpty { "*" }

        // One entry per line, whole and unpadded: the printer wraps them for its paper width.
        for (item in items.readyFor(design.quantityAs)) {
            if (item.isDivider) {
                itemsSb.appendLine(SEPARATOR)
                continue
            }
            itemsSb.appendLine(
                givenLine(item, design.quantityAs)
                    ?: listOf(quantityLabel(item.quantity), quantitySymbol, item.productName).joinWords()
            )
            item.customizations.forEach { itemsSb.appendLine("$optionSymbol $it") }
            val notes = item.extraNotes.trim()
            if (notes.isNotEmpty()) itemsSb.appendLine("$noteSymbol $notes")
        }

        val footerSb = StringBuilder()

        // Footer: article count (excludes dividers) + footer lines
        footerSb.appendLine("Total: ${articles(items, design.quantityAs)} Artículos")
        footerSb.appendEnd(design, ticketId, dateTime)

        return InternalTicketSegments(
            header = headerSb.toString().trimEnd('\n'),
            items = itemsSb.toString().trimEnd('\n'),
            footer = footerSb.toString().trimEnd('\n')
        )
    }

    /**
     * Formats extra notes with word-wrapping for ticket printing.
     * First line prefix: "      * Nota: " (14 chars), leaving 34 chars for content.
     * Continuation lines: 13 spaces indent, leaving 35 chars for content.
     * Maximum 8 continuation lines (9 total lines including first).
     * Returns empty string if notes is empty or only whitespace.
     */
    private fun formatExtraNotes(notes: String): String {
        val trimmed = notes.trim()
        if (trimmed.isEmpty()) return ""

        val firstLinePrefix = "      * Nota: " // 14 chars
        val continuationPrefix = " ".repeat(13) // 13 chars
        val firstLineMaxChars = 34
        val continuationMaxChars = 35
        val maxContinuationLines = 8

        val sb = StringBuilder()
        var remaining = trimmed

        // First line
        val firstContent = remaining.take(firstLineMaxChars)
        remaining = remaining.drop(firstLineMaxChars)
        sb.append(firstLinePrefix)
        sb.append(firstContent)
        sb.append("\n")

        // Continuation lines (max 8)
        var continuationCount = 0
        while (remaining.isNotEmpty() && continuationCount < maxContinuationLines) {
            val lineContent = remaining.take(continuationMaxChars)
            remaining = remaining.drop(continuationMaxChars)
            sb.append(continuationPrefix)
            sb.append(lineContent)
            sb.append("\n")
            continuationCount++
        }

        return sb.toString()
    }

    /**
     * Renders the financial section of the client ticket:
     * Subtotal (antes de IVA), IVA (16%), Total, and optionally Pago/Cambio.
     * Each line is exactly 48 characters: label left-aligned + "$X.XX" right-aligned.
     * Does NOT include separator lines — those are added by the caller.
     */
    private fun formatFinancialSection(
        totalAmount: Double,
        cashReceived: Double,
        change: Double,
        money: TicketMoney
    ): String {
        val sb = StringBuilder()

        // Calculate subtotal and IVA using BigDecimal for precision
        val subtotal = BigDecimal(totalAmount)
            .divide(BigDecimal("1.16"), 2, RoundingMode.HALF_UP)
        val iva = BigDecimal(totalAmount)
            .setScale(2, RoundingMode.HALF_UP)
            .subtract(subtotal)

        // Helper to format a single 48-char line: label left + amount right
        fun formatLine(label: String, amount: BigDecimal): String {
            val formattedAmount = "$${amount.toPlainString()}"
            val padding = TICKET_WIDTH - label.length - formattedAmount.length
            return label + " ".repeat(padding.coerceAtLeast(0)) + formattedAmount + "\n"
        }

        // What was taken off goes first, so the prices above add up to the total. (spec 26, Req 1.6)
        if (money.discount > 0) {
            val amount = "-" + formatCurrency(money.discount)
            val note = printable(money.discountNote).trim()
            val label = if (note.isEmpty() || note == "Descuento") "Descuento:" else "Descuento (${note.take(30)}):"
            sb.append(label.take(TICKET_WIDTH - amount.length - 1).padEnd(TICKET_WIDTH - amount.length) + amount + "\n")
        }
        sb.append(formatLine("Subtotal (antes de IVA):", subtotal))
        sb.append(formatLine("IVA (16%):", iva))
        sb.append(formatLine("Total:", BigDecimal(totalAmount).setScale(2, RoundingMode.HALF_UP)))

        if (cashReceived > 0) {
            val cashBD = BigDecimal(cashReceived).setScale(2, RoundingMode.HALF_UP)
            val changeBD = BigDecimal(change).setScale(2, RoundingMode.HALF_UP)
            sb.append(formatLine("Pago (Efectivo MXN):", cashBD))
            sb.append(formatLine("Cambio:", changeBD))
        } else if (money.payments.isNotEmpty()) {
            // Paid in parts. (spec 25, Req 1.4)
            for (method in PaymentMethod.entries) {
                val back = if (method == PaymentMethod.CASH) change else 0.0
                val amount = money.payments.filter { it.method == method }.sumOf { it.amount } + back
                val label = if (method == PaymentMethod.CASH) "Pago (Efectivo MXN):" else "Pago (${method.displayName}):"
                if (cents(amount) > 0) sb.append(formatLine(label, BigDecimal(amount).setScale(2, RoundingMode.HALF_UP)))
            }
            if (change > 0) sb.append(formatLine("Cambio:", BigDecimal(change).setScale(2, RoundingMode.HALF_UP)))
            if (money.owed > 0) sb.append(formatLine("Resta por pagar:", BigDecimal(money.owed).setScale(2, RoundingMode.HALF_UP)))
        }

        return sb.toString()
    }

    /** Both columns take 35 characters; a quantity like "10 1/2" borrows the room of the name. (spec 30, Req 1.5) */
    private fun quantityAndName(item: TicketLineItem, mode: QuantityAs): Pair<String, String> {
        val room = 34
        val given = givenLine(item, mode)?.takeIf { it.length <= room } ?: givenLine(item, mode, short = true)
        // The space it starts with tells the printer that the quantity is already said. (spec 32, Req 2.1)
        if (given != null) return " " to given.take(room).padEnd(room)
        val quantity = quantityLabel(item.quantity)
        val column = maxOf(5, quantity.length + 1)
        return quantity.padEnd(column) to item.productName.take(35 - column).padEnd(35 - column)
    }

    private fun symbolOf(text: String) = TicketStyle.symbol(printable(text))

    private fun List<String>.joinWords() = filter { it.isNotBlank() }.joinToString(" ")

    /** Thanks, phrase and last line, each one only if this ticket has it. */
    private fun StringBuilder.appendEnd(design: TicketDesign, ticketId: String, dateTime: String) {
        appendCentered(design.thanks.printed)
        if (design.showPhrase) appendCentered(FortunePhrases.forTicket(ticketId, dateTime))
        appendCentered(design.closing.printed)
    }

    /** A text left empty or taken out is not printed at all. */
    private fun StringBuilder.appendCentered(text: String) {
        val line = printable(text).trim()
        if (line.isNotEmpty()) appendLine(line.centerIn(TICKET_WIDTH))
    }

    /**
     * Centers a string within the given width by padding with spaces.
     */
    private fun String.centerIn(width: Int): String {
        if (this.length >= width) return this.take(width)
        val totalPadding = width - this.length
        val leftPad = totalPadding / 2
        return " ".repeat(leftPad) + this
    }
}
