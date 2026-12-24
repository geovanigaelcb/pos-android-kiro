package com.example.puntodeventa.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A change made by hand to what there is; what is sold is not here. (spec 34, Req 2.2) */
@Entity(
    tableName = "stock_moves",
    foreignKeys = [
        ForeignKey(
            entity = SupplyEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("supplyId")]
)
data class StockMoveEntity(
    @PrimaryKey val id: String,
    val supplyId: String,
    /** In the unit of the supply; less than 0 when it was taken out. */
    val change: Double,
    val reason: String?,
    val timestamp: Long
)
