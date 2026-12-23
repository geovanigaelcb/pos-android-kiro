package com.example.puntodeventa.data.model

/** What to do about the ticket at checkout. (spec 28, Req 1.1) */
enum class WhenCharging(val label: String, val detail: String) {
    PRINT("Imprimir siempre", "Cada venta saca su ticket"),
    ASK("Preguntar en cada venta", "Salen dos botones: con ticket y sin ticket"),
    NEVER("No imprimir", "La venta solo se guarda")
}

/** What to do when the printer does not answer. (spec 28, Req 2.1) */
enum class IfPrinterFails(val label: String, val detail: String) {
    WAIT("No cobrar hasta que imprima", "El pedido se queda en pantalla para reintentar"),
    ASK("Preguntarme qué hacer", "Eliges reintentar o cobrar sin ticket"),
    SKIP("Cobrar sin ticket", "Si detecta la impresora imprime; si no, guarda la venta y te avisa")
}

/** The defaults print both tickets and keep the order until they come out. */
data class PrintOptions(
    val whenCharging: WhenCharging = WhenCharging.PRINT,
    val client: Boolean = true,
    val kitchen: Boolean = true,
    val ifFails: IfPrinterFails = IfPrinterFails.WAIT
) {
    /** Whether any ticket can come out at all. */
    val prints: Boolean get() = whenCharging != WhenCharging.NEVER && (client || kitchen)
    val asks: Boolean get() = prints && whenCharging == WhenCharging.ASK
    val printsKitchen: Boolean get() = prints && kitchen
}

/** How the tickets of a finished sale ended up. */
enum class TicketResult { PRINTED, NONE, FAILED }
