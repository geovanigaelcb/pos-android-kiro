package com.example.puntodeventa.data.model

/** What was sold with a known cost, that cost, and what was sold without one. (spec 27, Req 3.3) */
data class ProfitSummary(val sold: Double = 0.0, val cost: Double = 0.0, val withoutCost: Double = 0.0) {
    val profit: Double get() = cents(sold - cost)
    val known: Boolean get() = sold > 0 || cost > 0
}
