package com.example.puntodeventa.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.puntodeventa.data.model.cents

@Entity(
    tableName = "order_items",
    foreignKeys = [
        ForeignKey(
            entity = OrderEntity::class,
            parentColumns = ["id"],
            childColumns = ["orderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("orderId")]
)
data class OrderItemEntity(
    @PrimaryKey val id: String,               // UUID
    val orderId: String,                      // FK → orders.id
    val productId: String,
    val productName: String,                  // max 120 chars
    val quantity: Double,                     // more than 0; 0.5 is half of one (spec 30)
    val basePrice: Double,                    // 0.00..999,999.99
    val totalPrice: Double,                   // 0.00..999,999,999.99
    val extraNotes: String?,                  // nullable, max 500 chars
    /** Taken off [totalPrice], this line's part of every discount of the order. (spec 26) */
    @ColumnInfo(defaultValue = "0")
    val discount: Double = 0.0,
    /** What one piece costs the business, extras included; null when it is not known. (spec 27, Req 3.2) */
    val cost: Double? = null,
    /** What was paid for this line on its own; the payments of the whole order are not here. (spec 30, Req 2.2) */
    @ColumnInfo(defaultValue = "0")
    val paid: Double = 0.0,
    /** When what was rented has to be back; null for what is sold. (spec 34, Req 3.4) */
    val rentUntil: Long? = null,
    val rentReturnedAt: Long? = null
) {
    private val net: Double get() = cents(totalPrice - discount)

    /** What is left of this line, never more than what is left of the order. (Req 2.3) */
    fun owed(orderOwed: Double): Double = minOf(cents(net - paid), orderOwed).coerceAtLeast(0.0)

    /** After it got cheaper, what was paid too much counts for the rest of the order. (Req 2.4) */
    fun withPaidInRange(): OrderItemEntity = if (paid > net) copy(paid = net) else this
}
