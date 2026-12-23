package com.example.puntodeventa.data.model

import java.math.BigDecimal
import java.math.RoundingMode

fun cents(value: Double): Double = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()

/** Money that came in with one tender type. */
data class Payment(val method: PaymentMethod, val amount: Double)

/** How a payment made in parts ends up. (spec 25, Req 1) */
data class Settlement(
    /** What stays in the till for this order, change already taken out. */
    val payments: List<Payment>,
    val change: Double,
    val owed: Double,
    /** False when more than the total came in without cash to give it back from. */
    val valid: Boolean
)

fun settle(total: Double, parts: Map<PaymentMethod, Double>): Settlement {
    val received = cents(parts.values.sum())
    val over = cents(received - total).coerceAtLeast(0.0)
    // Only cash gives change. (Req 1.3)
    val cash = parts[PaymentMethod.CASH] ?: 0.0
    val payments = PaymentMethod.entries.mapNotNull { method ->
        val amount = cents((parts[method] ?: 0.0) - if (method == PaymentMethod.CASH) over else 0.0)
        if (amount > 0) Payment(method, amount) else null
    }
    return Settlement(payments, over, cents(total - received).coerceAtLeast(0.0), received > 0 && over <= cash)
}

/** Splits [amount] over [weights] in proportion, to the cent, never more than each weight. */
fun <K> share(amount: Double, weights: Map<K, Double>): Map<K, Double> {
    val total = weights.values.sum()
    if (total <= 0 || amount <= 0) return emptyMap()
    var left = cents(minOf(amount, total))
    var weightLeft = total
    return weights.mapValues { (_, weight) ->
        val part = if (weightLeft <= 0) 0.0 else cents(left * weight / weightLeft).coerceAtMost(cents(weight))
        left = cents(left - part)
        weightLeft -= weight
        part
    }
}
