package com.example.puntodeventa.data.model

/** Letter size. [widthFactor] is how many columns each letter takes. */
enum class TicketSize(val label: String, val widthFactor: Int) {
    NORMAL("Chica", 1),
    TALL("Mediana", 1),
    BIG("Grande", 2)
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
    val endSize: TicketSize = TicketSize.NORMAL
)

/** The client ticket and the kitchen one are set up separately. */
data class TicketStyle(
    val client: TicketDesign = TicketDesign(),
    val kitchen: TicketDesign = TicketDesign(showPhrase = false)
) {
    companion object {
        /** The narrowest paper has 32 columns. */
        const val MAX_TEXT = 32
    }
}
