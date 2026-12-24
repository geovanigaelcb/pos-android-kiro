package com.example.puntodeventa.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Delete
import com.example.puntodeventa.data.model.OrderTotalPoint
import com.example.puntodeventa.data.model.PaymentMethodRevenue
import com.example.puntodeventa.data.model.PeriodSummary
import com.example.puntodeventa.data.model.ProductSaleSummary
import com.example.puntodeventa.data.model.NOT_SOLD_SQL
import com.example.puntodeventa.data.model.ProfitSummary
import com.example.puntodeventa.data.model.STATUS_CANCELLED
import com.example.puntodeventa.data.model.UNPAID_SQL

/** One rented line with who has it. (spec 34, Req 3.4) */
data class Rental(
    val itemId: String,
    val productName: String,
    val quantity: Double,
    val until: Long,
    val returnedAt: Long?,
    val customerName: String?,
    val since: Long,
    val ticketText: String?
)

@Dao
interface OrderDao {

    @Insert
    suspend fun insertOrder(order: OrderEntity)

    @Insert
    suspend fun insertOrderItems(items: List<OrderItemEntity>)

    @Insert
    suspend fun insertOrderItemCustomizations(customizations: List<OrderItemCustomizationEntity>)

    @Query("SELECT * FROM orders WHERE id = :orderId")
    suspend fun getOrderById(orderId: String): OrderEntity?

    @Query("SELECT COUNT(*) FROM orders")
    suspend fun getOrderCount(): Int

    @Query("SELECT * FROM orders WHERE timestamp >= :start AND timestamp <= :end ORDER BY timestamp DESC LIMIT 20")
    fun getRecentOrdersFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<List<OrderEntity>>

    /** Every order of the window, newest first; only for the full list, the dashboard uses the short one. */
    @Query("SELECT * FROM orders WHERE timestamp >= :start AND timestamp <= :end ORDER BY timestamp DESC")
    fun getAllOrdersFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<List<OrderEntity>>

    @Query("SELECT COALESCE(SUM(totalAmount), 0.0) FROM orders WHERE timestamp >= :start AND timestamp <= :end")
    fun getTotalRevenueFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<Double>

    @Query("SELECT COUNT(*) FROM orders WHERE timestamp >= :start AND timestamp <= :end")
    fun getOrderCountFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<Int>

    @Query("SELECT COUNT(DISTINCT customerName) FROM orders WHERE timestamp >= :start AND timestamp <= :end AND customerName IS NOT NULL")
    fun getCustomerCountFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<Int>

    @Query("""
        SELECT oi.productName AS productName,
               COALESCE(SUM(oi.quantity), 0) AS totalQuantity,
               COALESCE(SUM(oi.totalPrice - oi.discount), 0.0) AS totalRevenue
        FROM order_items oi
        INNER JOIN orders o ON oi.orderId = o.id
        WHERE o.timestamp >= :start AND o.timestamp <= :end AND o.status != '$STATUS_CANCELLED'
        GROUP BY oi.productName
        ORDER BY totalQuantity DESC
    """)
    fun getTopProductsFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<List<ProductSaleSummary>>

    @Query("""
        SELECT * FROM orders 
        WHERE timestamp >= :start 
          AND timestamp <= :end 
        ORDER BY timestamp DESC
    """)
    suspend fun getOrdersByTimeRange(start: Long, end: Long): List<OrderEntity>

    /** Every order still owed, whatever its date, oldest debt last. */
    @Query("""
        SELECT o.*, COALESCE((SELECT SUM(p.amount) FROM payments p WHERE p.orderId = o.id), 0.0) AS paid
        FROM orders o WHERE o.status IN $UNPAID_SQL ORDER BY o.timestamp DESC, o.id ASC
    """)
    fun getPendingOrdersFlow(): kotlinx.coroutines.flow.Flow<List<Debt>>

    // ── Payments and changes to an order already saved (spec 25) ──────────────

    @Insert
    suspend fun insertPayments(payments: List<PaymentEntity>)

    @Query("SELECT * FROM payments WHERE orderId = :orderId ORDER BY timestamp ASC, id ASC")
    fun paymentsFlow(orderId: String): kotlinx.coroutines.flow.Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE orderId = :orderId ORDER BY timestamp ASC, id ASC")
    suspend fun paymentsOnce(orderId: String): List<PaymentEntity>

    @Query("SELECT * FROM order_items WHERE orderId = :orderId ORDER BY rowid ASC")
    fun itemsFlow(orderId: String): kotlinx.coroutines.flow.Flow<List<OrderItemEntity>>

    @Query("SELECT * FROM order_items WHERE orderId = :orderId ORDER BY rowid ASC")
    suspend fun itemsOnce(orderId: String): List<OrderItemEntity>

    @Query("""
        SELECT c.* FROM order_item_customizations c INNER JOIN order_items i ON i.id = c.orderItemId
        WHERE i.orderId = :orderId ORDER BY c.rowid ASC
    """)
    fun customizationsFlow(orderId: String): kotlinx.coroutines.flow.Flow<List<OrderItemCustomizationEntity>>

    @Query("""
        SELECT c.* FROM order_item_customizations c INNER JOIN order_items i ON i.id = c.orderItemId
        WHERE i.orderId = :orderId ORDER BY c.rowid ASC
    """)
    suspend fun customizationsOnce(orderId: String): List<OrderItemCustomizationEntity>

    // ── Rentals (spec 34, Req 3.4) ───────────────────────────────────────────

    /** What is out, the first one due on top. */
    @Query("""
        SELECT i.id AS itemId, i.productName AS productName, i.quantity AS quantity, i.rentUntil AS until,
               i.rentReturnedAt AS returnedAt, o.customerName AS customerName, o.timestamp AS since, o.clientTicketText AS ticketText
        FROM order_items i INNER JOIN orders o ON o.id = i.orderId
        WHERE i.rentUntil IS NOT NULL AND i.rentReturnedAt IS NULL AND o.status != '$STATUS_CANCELLED'
        ORDER BY i.rentUntil ASC, i.rowid ASC
    """)
    fun rentedFlow(): kotlinx.coroutines.flow.Flow<List<Rental>>

    @Query("""
        SELECT i.id AS itemId, i.productName AS productName, i.quantity AS quantity, i.rentUntil AS until,
               i.rentReturnedAt AS returnedAt, o.customerName AS customerName, o.timestamp AS since, o.clientTicketText AS ticketText
        FROM order_items i INNER JOIN orders o ON o.id = i.orderId
        WHERE i.rentUntil IS NOT NULL AND i.rentReturnedAt IS NOT NULL AND o.status != '$STATUS_CANCELLED'
        ORDER BY i.rentReturnedAt DESC, i.rowid DESC LIMIT 100
    """)
    fun returnedFlow(): kotlinx.coroutines.flow.Flow<List<Rental>>

    @Query("SELECT EXISTS(SELECT 1 FROM products WHERE rentPer IS NOT NULL) OR EXISTS(SELECT 1 FROM order_items WHERE rentUntil IS NOT NULL)")
    fun rentsFlow(): kotlinx.coroutines.flow.Flow<Boolean>

    @Query("SELECT * FROM order_items WHERE id = :id")
    suspend fun itemById(id: String): OrderItemEntity?

    @Update
    suspend fun updateOrder(order: OrderEntity)

    @Update
    suspend fun updateItem(item: OrderItemEntity)

    @Delete
    suspend fun deleteItem(item: OrderItemEntity)

    /** What was earned with the sales already paid; a line without a cost is told apart. (spec 27, Req 3.3) */
    @Query("""
        SELECT COALESCE(SUM(CASE WHEN i.cost IS NOT NULL THEN i.totalPrice - i.discount END), 0.0) AS sold,
               COALESCE(SUM(i.cost * i.quantity), 0.0) AS cost,
               COALESCE(SUM(CASE WHEN i.cost IS NULL THEN i.totalPrice - i.discount END), 0.0) AS withoutCost
        FROM order_items i INNER JOIN orders o ON o.id = i.orderId
        WHERE o.timestamp >= :start AND o.timestamp <= :end AND o.status NOT IN $NOT_SOLD_SQL
    """)
    fun getProfitFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<ProfitSummary>

    // ── Enterprise dashboard (v2) ─────────────────────────────────────────────

    /**
     * Revenue, order count and distinct customer count of one window in a single row. (Req 2.8)
     * Collected twice per dashboard emission: selected period + previous comparison period.
     */
    @Query("""
        SELECT COALESCE(SUM(p.amount), 0.0)     AS totalRevenue,
               COUNT(DISTINCT p.orderId)       AS orderCount,
               COUNT(DISTINCT o.customerName)  AS customerCount
        FROM payments p INNER JOIN orders o ON o.id = p.orderId
        WHERE p.timestamp >= :start AND p.timestamp <= :end AND o.status != '$STATUS_CANCELLED'
    """)
    fun getPeriodSummaryFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<PeriodSummary>

    /**
     * Revenue split by tender type. (Req 2.9)
     * `paymentMethod ASC` is the stable tie-breaker so equal revenues never reorder between emissions.
     */
    @Query("""
        SELECT p.method                        AS paymentMethod,
               COALESCE(SUM(p.amount), 0.0)    AS totalRevenue,
               COUNT(DISTINCT p.orderId)       AS orderCount
        FROM payments p INNER JOIN orders o ON o.id = p.orderId
        WHERE p.timestamp >= :start AND p.timestamp <= :end AND o.status != '$STATUS_CANCELLED'
        GROUP BY p.method
        ORDER BY totalRevenue DESC, p.method ASC
    """)
    fun getPaymentMethodBreakdownFlow(
        start: Long,
        end: Long
    ): kotlinx.coroutines.flow.Flow<List<PaymentMethodRevenue>>

    /**
     * Every order in range reduced to (timestamp, amount) for the sales trend chart. (Req 2.10)
     * Bucketing into hours/days/months is done by `SalesTrendCalculator`, not by SQL.
     */
    @Query("""
        SELECT p.timestamp AS timestamp, p.amount AS amount
        FROM payments p INNER JOIN orders o ON o.id = p.orderId
        WHERE p.timestamp >= :start AND p.timestamp <= :end AND o.status != '$STATUS_CANCELLED'
        ORDER BY p.timestamp ASC
    """)
    fun getOrderTotalsFlow(start: Long, end: Long): kotlinx.coroutines.flow.Flow<List<OrderTotalPoint>>
}
