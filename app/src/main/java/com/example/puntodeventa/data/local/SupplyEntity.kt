package com.example.puntodeventa.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Something that is counted. With a [productId] it is the stock of that very product. (spec 21) */
@Entity(
    tableName = "supplies",
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("productId", unique = true)]
)
data class SupplyEntity(
    @PrimaryKey val id: String,
    /** Empty for the stock of a product, which goes by the name of the product. */
    val name: String,
    /** Name of a StockUnit. */
    val unit: String,
    /** May be negative: selling is never blocked. (Req 2.3) */
    val stock: Double,
    val productId: String? = null
)

/** How much of a supply one sale of a product spends, in the unit of the supply. */
@Entity(
    tableName = "product_supplies",
    primaryKeys = ["productId", "supplyId"],
    foreignKeys = [
        ForeignKey(
            entity = ProductEntity::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SupplyEntity::class,
            parentColumns = ["id"],
            childColumns = ["supplyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("supplyId")]
)
data class ProductSupplyEntity(val productId: String, val supplyId: String, val amount: Double)
