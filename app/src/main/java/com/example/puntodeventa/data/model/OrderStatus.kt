package com.example.puntodeventa.data.model

/** Values of `orders.status` for money not received yet. Anything else counts as paid. */
const val STATUS_PAID = "Pagado"
const val STATUS_NOT_PAID = "No pagó"
const val STATUS_PAY_LATER = "Paga después"

/** The same two values as an SQL list, for the queries that add up money. */
const val UNPAID_SQL = "('$STATUS_NOT_PAID', '$STATUS_PAY_LATER')"