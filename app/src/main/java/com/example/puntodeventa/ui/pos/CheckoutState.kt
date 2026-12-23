package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.ManualDiscount
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.STATUS_NOT_PAID
import com.example.puntodeventa.data.model.STATUS_PAID
import com.example.puntodeventa.data.model.STATUS_PAY_LATER
import com.example.puntodeventa.data.model.Service

data class CheckoutState(
    val customerName: String = "",
    val paymentStatus: PaymentStatus = PaymentStatus.PAGADO,
    // Tender type persisted with the order and aggregated by the statistics dashboard. (Req 14.3)
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val denominationCounts: Map<Int, Int> = emptyMap(), // denomination value → count
    val cashReceived: Double = 0.0,
    val customAmounts: List<Double> = emptyList(), // tracking custom amount entries
    val printAttempts: Int = 0,
    val isPrinting: Boolean = false,
    /** What came in with each method when it is paid in parts; empty for a normal payment. (spec 25, Req 1) */
    val split: Map<PaymentMethod, Double> = emptyMap(),
    /** Null until the cashier changes it: the first one the business uses. (spec 26, Req 2) */
    val service: Service? = null,
    val discount: ManualDiscount? = null,
    /** Promotions taken out of this order. (spec 26, Req 1.4) */
    val skippedPromos: Set<String> = emptySet()
)

enum class PaymentStatus(val displayText: String) {
    PAGADO(STATUS_PAID),
    NO_PAGO(STATUS_NOT_PAID),
    PAGA_DESPUES(STATUS_PAY_LATER)
}
