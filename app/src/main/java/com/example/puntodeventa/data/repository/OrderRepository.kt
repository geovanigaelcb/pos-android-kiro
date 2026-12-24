package com.example.puntodeventa.data.repository

import androidx.room.withTransaction
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.local.Debt
import com.example.puntodeventa.data.local.OrderDao
import com.example.puntodeventa.data.local.OrderItemSupplyEntity
import com.example.puntodeventa.data.local.PaymentEntity
import com.example.puntodeventa.data.local.Rental
import com.example.puntodeventa.data.local.UseRow
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.local.OrderItemCustomizationEntity
import com.example.puntodeventa.data.local.OrderItemEntity
import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.data.model.OrderTotalPoint
import com.example.puntodeventa.data.model.Payment
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.ProfitSummary
import com.example.puntodeventa.data.model.PaymentMethodRevenue
import com.example.puntodeventa.data.model.PeriodSummary
import com.example.puntodeventa.data.model.ProductSaleSummary
import com.example.puntodeventa.data.model.QuantityAs
import com.example.puntodeventa.data.model.STATUS_CANCELLED
import com.example.puntodeventa.data.model.STATUS_PAID
import com.example.puntodeventa.data.model.cents
import com.example.puntodeventa.data.model.isOwed
import com.example.puntodeventa.data.model.share
import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.calculateItemTotal
import com.example.puntodeventa.ui.pos.TicketLineItem
import com.example.puntodeventa.ui.pos.TicketMoney
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class OrderRepository(
    private val orderDao: OrderDao,
    private val database: AppDatabase,
    /** How the client ticket says the quantity now. (spec 32, Req 2.5) */
    private val quantityAs: () -> QuantityAs = { QuantityAs.SOLD }
) {

    /** What one of each product is, for the tickets. */
    suspend fun gives(): Map<String, Gives> = with(database.supplyDao()) {
        InventoryRepository.givesOf(givesOnce(), allUses(), InventoryRepository.unitsOf(unitsOnce()))
    }


    suspend fun getOrderCount(): Int = orderDao.getOrderCount()

    fun getRecentOrdersFlow(start: Long, end: Long): Flow<List<OrderEntity>> =
        orderDao.getRecentOrdersFlow(start, end)

    fun getAllOrdersFlow(start: Long, end: Long): Flow<List<OrderEntity>> =
        orderDao.getAllOrdersFlow(start, end)

    fun getTotalRevenueFlow(start: Long, end: Long): Flow<Double> =
        orderDao.getTotalRevenueFlow(start, end)

    fun getOrderCountFlow(start: Long, end: Long): Flow<Int> =
        orderDao.getOrderCountFlow(start, end)

    fun getCustomerCountFlow(start: Long, end: Long): Flow<Int> =
        orderDao.getCustomerCountFlow(start, end)

    fun getTopProductsFlow(start: Long, end: Long): Flow<List<ProductSaleSummary>> =
        orderDao.getTopProductsFlow(start, end)

    suspend fun getOrdersByTimeRange(start: Long, end: Long): List<OrderEntity> =
        orderDao.getOrdersByTimeRange(start, end)

    fun getPendingOrdersFlow(): Flow<List<Debt>> = orderDao.getPendingOrdersFlow()

    fun getProfitFlow(start: Long, end: Long): Flow<ProfitSummary> = orderDao.getProfitFlow(start, end)

    /** Everything still owed came in. */
    suspend fun markPaid(orderId: String, method: PaymentMethod) = addPayment(orderId, method, null)

    // ── Enterprise dashboard (v2) ─────────────────────────────────────────────

    /** Summary of one window; used for the selected period and its comparison baseline. (Req 2.8) */
    fun getPeriodSummaryFlow(start: Long, end: Long): Flow<PeriodSummary> =
        orderDao.getPeriodSummaryFlow(start, end)

    /** Revenue per tender type in the window. (Req 2.9) */
    fun getPaymentMethodBreakdownFlow(start: Long, end: Long): Flow<List<PaymentMethodRevenue>> =
        orderDao.getPaymentMethodBreakdownFlow(start, end)

    /** Raw (timestamp, amount) points feeding the sales trend chart. (Req 2.10) */
    fun getOrderTotalsFlow(start: Long, end: Long): Flow<List<OrderTotalPoint>> =
        orderDao.getOrderTotalsFlow(start, end)

    suspend fun persistOrder(
        order: OrderEntity,
        items: List<OrderItemEntity>,
        customizations: List<OrderItemCustomizationEntity>,
        customerName: String? = null,
        clientTicketText: String? = null,
        internalTicketText: String? = null,
        /** Null when it was paid whole with the method of the order, or not at all. */
        payments: List<Payment>? = null
    ) {
        val enrichedOrder = order.copy(
            customerName = customerName ?: order.customerName,
            clientTicketText = clientTicketText ?: order.clientTicketText,
            internalTicketText = internalTicketText ?: order.internalTicketText
        )
        database.withTransaction {
            orderDao.insertOrder(enrichedOrder)
            orderDao.insertOrderItems(items)
            orderDao.insertOrderItemCustomizations(customizations)
            // With the sale or not at all. (spec 21, Req 2.1)
            items.forEach { item -> takeSupplies(item, customizations.filter { it.orderItemId == item.id }) }
            val received = payments
                ?: if (isOwed(order.status)) emptyList()
                else listOf(Payment(PaymentMethod.fromStorage(order.paymentMethod), order.totalAmount))
            orderDao.insertPayments(received.map { it.toEntity(order.id, order.timestamp) })
        }
    }

    // ── Orders already saved: payments, changes and cancelling (spec 25) ──────

    fun itemsFlow(orderId: String) = orderDao.itemsFlow(orderId)

    fun customizationsFlow(orderId: String) = orderDao.customizationsFlow(orderId)

    fun paymentsFlow(orderId: String) = orderDao.paymentsFlow(orderId)

    suspend fun paidFor(orderId: String): Double = cents(orderDao.paymentsOnce(orderId).sumOf { it.amount })

    /** Writes down a payment, or everything that is owed when [amount] is null. (Req 2.3) */
    suspend fun addPayment(orderId: String, method: PaymentMethod, amount: Double?): OrderChange =
        change(orderId) { order ->
            val owed = cents(order.totalAmount - paidFor(orderId))
            val value = cents(amount ?: owed)
            check(value > 0 && value <= owed) { "El abono no puede ser mayor a lo que debe" }
            orderDao.insertPayments(listOf(Payment(method, value).toEntity(orderId, System.currentTimeMillis())))
            order.copy(paymentMethod = method.storageValue)
        }

    /** Pays one product of the order, whole or a part. (spec 30, Req 2) */
    suspend fun payItem(orderId: String, itemId: String, method: PaymentMethod, amount: Double): OrderChange =
        change(orderId) { order ->
            val item = orderDao.itemsOnce(orderId).first { it.id == itemId }
            val value = cents(amount)
            val owed = item.owed(cents(order.totalAmount - paidFor(orderId)))
            check(value > 0 && value <= owed) { "El pago no puede ser mayor a lo que falta de ${item.productName}" }
            val payment = Payment(method, value).toEntity(orderId, System.currentTimeMillis())
            orderDao.insertPayments(listOf(payment.copy(concept = item.productName)))
            orderDao.updateItem(item.copy(paid = cents(item.paid + value)))
            order.copy(paymentMethod = method.storageValue)
        }

    /** More products for an order already made. (Req 2.4) */
    suspend fun addItems(orderId: String, items: List<OrderItemEntity>, customizations: List<OrderItemCustomizationEntity>): OrderChange =
        change(orderId) { order ->
            orderDao.insertOrderItems(items)
            orderDao.insertOrderItemCustomizations(customizations)
            items.forEach { item -> takeSupplies(item, customizations.filter { it.orderItemId == item.id }) }
            order
        }

    /** Zero takes the line out; what it had spent goes back to the inventory. (Req 2.4) */
    suspend fun setQuantity(orderId: String, itemId: String, quantity: Double): OrderChange = change(orderId) { order ->
        val items = orderDao.itemsOnce(orderId)
        val item = items.first { it.id == itemId }
        check(quantity > 0 || items.size > 1) { "Es lo único del pedido: mejor cancela la venta" }
        val taken = database.supplyDao().takenBy(itemId)
        val ratio = quantity / item.quantity
        taken.forEach { database.supplyDao().add(it.supplyId, it.amount * (1 - ratio)) }
        if (quantity <= 0) {
            orderDao.deleteItem(item)
        } else {
            // From the price and not from the old total: three times a rounded third is not a whole one.
            val extras = orderDao.customizationsOnce(orderId).filter { it.orderItemId == itemId }.map { it.extraPrice }
            val total = calculateItemTotal(item.basePrice, extras, quantity)
            orderDao.updateItem(
                item.copy(quantity = quantity, totalPrice = total, discount = cents(item.discount * ratio).coerceAtMost(total))
            )
            database.supplyDao().forgetTaken(itemId)
            database.supplyDao().insertTaken(taken.map { it.copy(amount = it.amount * ratio) })
        }
        order
    }

    /**
     * Takes [extra] more off the order, on top of the promotions each product already had; null takes every
     * discount away. (Req 2.5)
     */
    suspend fun addDiscount(orderId: String, extra: Double?): OrderChange = change(orderId) { order ->
        val items = orderDao.itemsOnce(orderId)
        val parts = share(extra ?: 0.0, items.associate { it.id to cents(it.totalPrice - it.discount) })
        items.forEach {
            orderDao.updateItem(it.copy(discount = if (extra == null) 0.0 else cents(it.discount + (parts[it.id] ?: 0.0))))
        }
        val note = order.discountNote
        order.copy(
            discountNote = when {
                extra == null -> null
                note == null || "Descuento" in note -> note ?: "Descuento"
                else -> "$note + Descuento"
            }
        )
    }

    /** The sale stays written down, but counts nowhere and gives back what it spent. (Req 3) */
    suspend fun cancel(orderId: String, reason: String) = database.withTransaction {
        val order = orderDao.getOrderById(orderId) ?: error("Ya no existe ese pedido")
        check(order.status != STATUS_CANCELLED) { "Ese pedido ya estaba cancelado" }
        for (item in orderDao.itemsOnce(orderId)) {
            database.supplyDao().takenBy(item.id).forEach { database.supplyDao().add(it.supplyId, it.amount) }
            database.supplyDao().forgetTaken(item.id)
        }
        val cancelled = order.copy(
            status = STATUS_CANCELLED,
            cancelReason = reason.trim().ifEmpty { null },
            cancelledAt = System.currentTimeMillis()
        )
        orderDao.updateOrder(cancelled.copy(clientTicketText = ticketOf(cancelled)))
    }

    fun rentedFlow(): Flow<List<Rental>> = orderDao.rentedFlow()

    fun returnedFlow(): Flow<List<Rental>> = orderDao.returnedFlow()

    /** Whether this business rents something. */
    fun rentsFlow(): Flow<Boolean> = orderDao.rentsFlow()

    /**
     * It came back: the product itself returns to the inventory, not what was spent with it. What came back is no
     * longer taken by the sale, so cancelling it later does not add it twice. (spec 34, Req 3.5)
     */
    suspend fun returnRental(itemId: String) = database.withTransaction {
        val supplies = database.supplyDao()
        val item = orderDao.itemById(itemId) ?: error("Ya no existe esa renta")
        check(item.rentUntil != null && item.rentReturnedAt == null) { "Ya estaba regresado" }
        val (own, spent) = supplies.takenBy(itemId).partition { supplies.find(it.supplyId)?.productId == item.productId }
        own.forEach { supplies.add(it.supplyId, it.amount) }
        supplies.forgetTaken(itemId)
        supplies.insertTaken(spent)
        orderDao.updateItem(item.copy(rentReturnedAt = System.currentTimeMillis()))
    }

    /** Applies [edit] to an order still owed and works its total, status and ticket out again. */
    private suspend fun change(orderId: String, edit: suspend (OrderEntity) -> OrderEntity): OrderChange =
        database.withTransaction {
            val order = orderDao.getOrderById(orderId) ?: error("Ya no existe ese pedido")
            check(isOwed(order.status)) { "Ese pedido ya no está pendiente" }
            val edited = edit(order)
            val items = orderDao.itemsOnce(orderId)
            items.forEach { item -> item.withPaidInRange().let { if (it != item) orderDao.updateItem(it) } }
            val discount = cents(items.sumOf { it.discount })
            val total = cents(items.sumOf { it.totalPrice } - discount)
            // Paid more than it costs now: the rest is given back in cash. (Req 2.6)
            val refund = cents(paidFor(orderId) - total).coerceAtLeast(0.0)
            val now = System.currentTimeMillis()
            if (refund > 0) orderDao.insertPayments(listOf(Payment(PaymentMethod.CASH, -refund).toEntity(orderId, now)))
            val owed = cents(total - paidFor(orderId)).coerceAtLeast(0.0)
            val changed = edited.copy(
                totalAmount = total,
                discount = discount,
                status = if (owed > 0) edited.status else STATUS_PAID
            )
            orderDao.updateOrder(changed.copy(clientTicketText = ticketOf(changed)))
            OrderChange(owed, refund)
        }

    private suspend fun ticketOf(order: OrderEntity): String? {
        val text = order.clientTicketText?.takeIf { it.isNotBlank() } ?: return null
        val extras = orderDao.customizationsOnce(order.id).groupBy { it.orderItemId }
        val payments = orderDao.paymentsOnce(order.id).map { Payment(PaymentMethod.fromStorage(it.method), it.amount) }
        val gives = gives()
        return TicketFormatter.rewriteClientTicket(
            quantityAs = quantityAs(),
            text = text,
            paymentStatus = order.status,
            items = orderDao.itemsOnce(order.id).map { item ->
                TicketLineItem(
                    item.quantity, item.productName, item.totalPrice,
                    extras[item.id].orEmpty().map { it.optionName }, item.extraNotes.orEmpty(),
                    gives = gives[item.productId]
                )
            },
            totalAmount = order.totalAmount,
            money = TicketMoney(
                order.discount, order.discountNote.orEmpty(), payments,
                owed = if (isOwed(order.status)) cents(order.totalAmount - payments.sumOf { it.amount }) else 0.0
            )
        )
    }

    /** Takes what the line spends out of the inventory and writes down how much, and what it cost. (spec 27, Req 2.1, 3.2) */
    private suspend fun takeSupplies(item: OrderItemEntity, customizations: List<OrderItemCustomizationEntity>) {
        val supplies = database.supplyDao()
        val uses = supplies.usesOf(item.productId)
        val perPiece = mutableMapOf<String, Double>()
        uses.forEach { perPiece[it.supplyId] = it.amount }
        var cost = supplies.productCost(item.productId) ?: recipeCost(uses)
        for (option in customizations.mapNotNull { it.optionId }.mapNotNull { supplies.option(it) }) {
            val supply = option.supplyId?.let { supplies.find(it) } ?: continue
            if (option.supplyAmount <= 0) continue
            perPiece[supply.id] = (perPiece[supply.id] ?: 0.0) + option.supplyAmount
            cost = supply.cost?.let { price -> cost?.plus(price * option.supplyAmount) }
        }
        perPiece.forEach { (id, amount) -> supplies.add(id, -amount * item.quantity) }
        supplies.insertTaken(perPiece.map { (id, amount) -> OrderItemSupplyEntity(item.id, id, amount * item.quantity) })
        // What is rented comes back, so it costs nothing. (spec 34)
        if (item.rentUntil != null) cost = 0.0
        if (cost != null) orderDao.updateItem(item.copy(cost = cost))
    }

    private fun Payment.toEntity(orderId: String, timestamp: Long) =
        PaymentEntity(UUID.randomUUID().toString(), orderId, amount, method.storageValue, timestamp)

    companion object {
        /** What the recipe costs, or null unless every ingredient has a cost. (spec 27, Req 3.1) */
        internal fun recipeCost(uses: List<UseRow>): Double? =
            if (uses.isEmpty() || uses.any { it.cost == null }) null else uses.sumOf { it.cost!! * it.amount }
    }
}

/** How an order was left after a change: what is still owed and what to give back. */
data class OrderChange(val owed: Double, val refund: Double)
