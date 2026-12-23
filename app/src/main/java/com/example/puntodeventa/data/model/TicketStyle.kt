package com.example.puntodeventa.data.model

/** Letter size. [widthFactor] is how many columns each letter takes. */
enum class TicketSize(val label: String, val widthFactor: Int) {
    NORMAL("Chica", 1),
    TALL("Mediana", 1),
    BIG("Grande", 2)
}

/** How the quantity of a product is printed. (spec 32, Req 2.1) */
enum class QuantityAs(val label: String) {
    /** "1/8 x Arena" */
    SOLD("Cantidad vendida"),
    /** "1 metro cúbico de Arena" */
    GIVEN("Lo que se da"),
    BOTH("Las dos")
}

/** One line of a ticket that can be taken out without losing what it says. */
data class TicketText(val text: String, val show: Boolean = true) {
    /** What gets printed: nothing when it is taken out. */
    val printed: String get() = if (show) text else ""
}

/** How one ticket looks: its texts and the letter size of each part. */
data class TicketDesign(
    val businessName: TicketText = TicketText("LOS TACOS"),
    val thanks: TicketText = TicketText("Gracias por su compra"),
    val closing: TicketText = TicketText("Conserve su ticket"),
    val showPhrase: Boolean = true,
    val nameSize: TicketSize = TicketSize.BIG,
    /** Dishes, and the amounts of the client ticket. */
    val bodySize: TicketSize = TicketSize.BIG,
    /** Thanks, phrase and last line. */
    val endSize: TicketSize = TicketSize.NORMAL,
    /** Kitchen only: an empty line between the last dish and the total. */
    val spaceBeforeTotal: Boolean = false,
    /** What goes between the quantity and the dish ("2 x Taco"). */
    val quantitySymbol: String = "x",
    /** What goes before each option of a dish. */
    val optionSymbol: String = "-",
    /** What goes before the notes of a dish. */
    val noteSymbol: String = "*",
    val quantityAs: QuantityAs = QuantityAs.SOLD
)

/** The client ticket and the kitchen one are set up separately. */
data class TicketStyle(
    val client: TicketDesign = TicketDesign(),
    val kitchen: TicketDesign = TicketDesign(showPhrase = false, spaceBeforeTotal = true)
) {
    companion object {
        /** The narrowest paper has 32 columns. */
        const val MAX_TEXT = 32

        /** A symbol is short, and never a digit, which is how a dish line is told apart. */
        const val MAX_SYMBOL = 3

        fun symbol(text: String): String = text.filterNot(Char::isDigit).trim().take(MAX_SYMBOL)
    }
}
