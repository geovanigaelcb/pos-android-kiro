package com.example.puntodeventa.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Money received for an order; a negative [amount] is money given back. (spec 25) */
@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("orderId"), Index("timestamp")]
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val orderId: String,
    val amount: Double,
    /** Storage value of a PaymentMethod. */
    val method: String,
    val timestamp: Long,
    /** The product it was for; null when it was for the whole order. (spec 30, Req 2.2) */
    val concept: String? = null
)

/** What one sold line took from a supply, to give exactly that back. (spec 25, Req 3.2) */
@Entity(
    tableName = "order_item_supplies",
    primaryKeys = ["orderItemId", "supplyId"],
    foreignKeys = [
        ForeignKey(
            entity = OrderItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderItemId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class OrderItemSupplyEntity(val orderItemId: String, val supplyId: String, val amount: Double)

/** An order not fully paid yet, with what has come in so far. */
data class Debt(@Embedded val order: OrderEntity, val paid: Double) {
    val owed: Double get() = com.example.puntodeventa.data.model.cents(order.totalAmount - paid).coerceAtLeast(0.0)
}
