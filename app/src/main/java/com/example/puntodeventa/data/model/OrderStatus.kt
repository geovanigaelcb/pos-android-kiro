package com.example.puntodeventa.data.model

/** Values of `orders.status` for money not received yet. Anything else but cancelled counts as paid. */
const val STATUS_PAID = "Pagado"
const val STATUS_NOT_PAID = "No pagó"
const val STATUS_PAY_LATER = "Paga después"
const val STATUS_CANCELLED = "Cancelado"

/** The same values as SQL lists, for the queries that add up money. */
const val UNPAID_SQL = "('$STATUS_NOT_PAID', '$STATUS_PAY_LATER')"
const val NOT_SOLD_SQL = "('$STATUS_NOT_PAID', '$STATUS_PAY_LATER', '$STATUS_CANCELLED')"

fun isOwed(status: String) = status == STATUS_NOT_PAID || status == STATUS_PAY_LATER
