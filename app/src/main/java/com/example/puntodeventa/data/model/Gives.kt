package com.example.puntodeventa.data.model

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
     * would only repeat the quantity. [short] is for when there is little room: "1 m³". (spec 32, Req 2.3, 2.4)
     */
    fun ticketText(quantity: Double, short: Boolean = false): String? {
        if (unit.id == StockUnit.PIECE.id) return null
        val total = amount * quantity
        val (shown, shownUnit) = if (unit.id in SAID_IN_SMALL) readableAmount(total, unit) else total to unit
        val number = quantityLabel(shown)
        return if (short) "$number ${shownUnit.short}" else "$number ${Gives(shown, shownUnit).unitName(number)}"
    }

    private fun unitName(number: String): String =
        if (number == "1" || (amount < 1 && '/' in number)) unit.singular
        else if (unit.isCustom) unit.label else unit.label.lowercase()

    private companion object {
        val SAID_IN_SMALL = setOf(StockUnit.TON.id, StockUnit.KILO.id, StockUnit.LITER.id, StockUnit.DOZEN.id)
    }
}
