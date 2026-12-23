package com.example.puntodeventa.data.model

import kotlin.math.round

/** What the customer takes home with one of a product: 1 ton, 3 pieces. (spec 31, Req 1) */
data class Gives(val amount: Double, val unit: StockUnit) {

    /** For [quantity] of the product: "1 tonelada", "1/2 tonelada (500 kg)". (Req 1.4) */
    fun text(quantity: Double = 1.0): String {
        val total = amount * quantity
        val number = quantityLabel(total)
        val name = Gives(total, unit).unitName(number)
        val (small, smallUnit) = readableAmount(total, unit)
        val detail = if (smallUnit.id == unit.id) "" else " (${quantityText(small)} ${smallUnit.short})"
        return "$number $name$detail"
    }

    /**
     * What a ticket says instead of the quantity: "1 metro cúbico", "500 kilos". Null for pieces, where it
     * would only repeat the quantity, unless [pieces]. [short] is for when there is little room: "1 m³".
     * (spec 32, Req 2.3, 2.4)
     */
    fun ticketText(quantity: Double, short: Boolean = false, pieces: Boolean = false): String? {
        if (unit.id == StockUnit.PIECE.id && !pieces) return null
        val total = amount * quantity
        val (shown, shownUnit) = if (unit.id in SAID_IN_SMALL || !isSaidExactly(total)) readableAmount(total, unit) else total to unit
        val number = quantityLabel(shown)
        return if (short) "$number ${shownUnit.short}" else "$number ${Gives(shown, shownUnit).unitName(number)}"
    }

    /** How many products are [measured] of [typedIn]; null when that cannot be sold. (spec 33, Req 1.3) */
    fun quantityFor(measured: Double, typedIn: StockUnit): Double? =
        typedIn.convert(measured, unit)?.div(amount)?.takeIf { it > 0 && it <= MAX_QUANTITY_SOLD }

    /** What [quantity] of the product is in [other], without the dust of the divisions. */
    fun amountIn(quantity: Double, other: StockUnit): Double =
        unit.convert(amount * quantity, other)!!.let { round(it * 1_000_000) / 1_000_000 }

    /** One piece is one piece: there is nothing else to write. (spec 33, Req 1.1) */
    val canBeMeasured: Boolean get() = amount > 0 && !(unit.id == StockUnit.PIECE.id && amount == 1.0)

    private fun unitName(number: String): String =
        if (number == "1" || (amount < 1 && '/' in number)) unit.singular
        else if (unit.isCustom) unit.label else unit.label.lowercase()

    private companion object {
        val SAID_IN_SMALL = setOf(StockUnit.TON.id, StockUnit.KILO.id, StockUnit.LITER.id, StockUnit.DOZEN.id)
    }
}
