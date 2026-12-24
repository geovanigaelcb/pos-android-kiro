package com.example.puntodeventa.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "products",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("categoryId")]
)
data class ProductEntity(
    @PrimaryKey val id: String,           // UUID, max 36 chars
    val emoji: String,                    // max 8 chars
    val name: String,                     // max 120 chars
    val description: String,              // max 500 chars
    val basePrice: Double,                // ≥ 0.0
    val isActive: Boolean,
    val categoryId: String,               // FK → categories.id
    val cost: Double? = null,             // what it costs the business; null = not told
    @ColumnInfo(defaultValue = "0")
    val sellsParts: Boolean = false,      // half of one can be sold (spec 30)
    val givesAmount: Double? = null,      // what one of it is, "1 TON"; null = not told (spec 31)
    val givesUnit: String? = null,
    val rentPer: String? = null           // name of a RentPer; null = it is sold (spec 34)
)
