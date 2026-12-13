package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.STATUS_NOT_PAID
import com.example.puntodeventa.data.model.STATUS_PAID
import com.example.puntodeventa.data.model.STATUS_PAY_LATER

data class CheckoutState(
    val customerName: String = "",
    val paymentStatus: PaymentStatus = PaymentStatus.PAGADO,
    // Tender type persisted with the order and aggregated by the statistics dashboard. (Req 14.3)
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val denominationCounts: Map<Int, Int> = emptyMap(), // denomination value → count
    val cashReceived: Double = 0.0,
    val customAmounts: List<Double> = emptyList(), // tracking custom amount entries
    val printAttempts: Int = 0,
    val isPrinting: Boolean = false
)

enum class PaymentStatus(val displayText: String) {
    PAGADO(STATUS_PAID),
    NO_PAGO(STATUS_NOT_PAID),
    PAGA_DESPUES(STATUS_PAY_LATER)
}
