package com.example.puntodeventa.data.model

/** What the customer takes home with one of a product: 1 ton, 3 pieces. (spec 31, Req 1) */
data class Gives(val amount: Double, val unit: StockUnit) {

    /** For [quantity] of the product: "1 tonelada", "1/2 tonelada (500 kg)". (Req 1.4) */
    fun text(quantity: Double = 1.0): String {
        val total = amount * quantity
        val number = quantityLabel(total)
        val one = number == "1" || (total < 1 && '/' in number)
        val name = if (one) unit.singular else unit.label.let { if (unit.isCustom) it else it.lowercase() }
        val (small, smallUnit) = readableAmount(total, unit)
        val detail = if (smallUnit.id == unit.id) "" else " (${quantityText(small)} ${smallUnit.short})"
        return "$number $name$detail"
    }
}
