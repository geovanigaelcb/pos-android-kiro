package com.example.puntodeventa.data.model

/** Letter size of the dishes and amounts. [widthFactor] is how many columns each letter takes. */
enum class TicketSize(val label: String, val widthFactor: Int) {
    NORMAL("Chica", 1),
    TALL("Mediana", 1),
    BIG("Grande", 2)
}

/** How both tickets look. The business name and the closing lines are shared by the two. */
data class TicketStyle(
    val clientSize: TicketSize = TicketSize.BIG,
    val kitchenSize: TicketSize = TicketSize.BIG,
    val businessName: String = "LOS TACOS",
    val thanks: String = "Gracias por su compra",
    val closing: String = "Conserve su ticket",
    val showPhrase: Boolean = true
) {
    companion object {
        /** The narrowest paper has 32 columns. */
        const val MAX_TEXT = 32
    }
}
