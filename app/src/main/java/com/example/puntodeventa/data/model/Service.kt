package com.example.puntodeventa.data.model

/** Where the order is eaten. Only asked when the business turns it on. (spec 26, Req 2) */
enum class Service(val label: String) {
    HERE("Comer aquí"),
    TAKEAWAY("Para llevar"),
    DELIVERY("A domicilio");

    /** How it is printed on both tickets. */
    val printed: String get() = label.uppercase()
}
