package com.example.puntodeventa.data.model

data class Product(
    val id: String,
    val emoji: String,
    val name: String,
    val description: String,
    val basePrice: Double,
    val isActive: Boolean,
    val categoryId: String,
    /** What one costs the business; null when it was not told. (spec 27, Req 3.1) */
    val cost: Double? = null,
    /** Half of one, or any other part, can be sold. (spec 30, Req 1.1) */
    val sellsParts: Boolean = false,
    /** What one of it is, "1 TON"; null when it was not told. (spec 31, Req 1.1) */
    val givesAmount: Double? = null,
    val givesUnit: String? = null,
    /** It is rented and [basePrice] is for this long; null when it is sold. (spec 34, Req 3.1) */
    val rentPer: RentPer? = null
)
