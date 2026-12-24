package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.RentPer
import com.example.puntodeventa.data.model.shortDate
import kotlinx.serialization.Serializable

/**
 * Represents a selected customization option for a cart item.
 *
 * @property optionId Unique identifier of the customization option
 * @property optionName Display name of the customization option
 * @property extraPrice Additional price for this customization (≥ 0.00)
 */
@Serializable
data class SelectedCustomization(
    val optionId: String,
    val optionName: String,
    val extraPrice: Double
)

/**
 * In-memory representation of a product added to the current order cart.
 * Each addition creates a new line item with a unique [id], even if the same
 * product configuration already exists in the cart.
 *
 * @property id UUID unique per line item
 * @property productId Identifier of the product from the catalog
 * @property productName Display name of the product
 * @property emoji Product emoji (max 8 characters)
 * @property basePrice Base price of the product (≥ 0.00)
 * @property quantity How many: more than 0, up to 999; 0.5 is half of one
 * @property selectedCustomizations List of customization options selected for this item
 * @property extraNotes Additional notes from the cashier (0..280 characters)
 * @property totalPrice Calculated as (basePrice + Σ extraPrices) × quantity, rounded to 2 decimal places
 */
@Serializable
data class CartItem(
    val id: String,
    val productId: String,
    val productName: String,
    val emoji: String,
    val basePrice: Double,
    val quantity: Double,
    val selectedCustomizations: List<SelectedCustomization>,
    val extraNotes: String,
    val totalPrice: Double,
    val isDivider: Boolean = false,
    /** For the promotions of a category. */
    val categoryId: String? = null,
    /** Name of a RentPer; [basePrice] is then for the whole time, [rentTimes] of it. (spec 34, Req 3.2) */
    val rentPer: String? = null,
    val rentTimes: Int = 1,
    /** The price written for this sale only, before the time it is rented. (spec 34, Req 4.2) */
    val ownPrice: Double? = null
) {
    fun rentUntil(now: Long): Long? = RentPer.of(rentPer)?.until(now, rentTimes)

    /** The notes, with how long it is rented and when it comes back. */
    fun notesAt(now: Long): String {
        val per = RentPer.of(rentPer) ?: return extraNotes
        val rent = "Renta ${per.text(rentTimes)}, regresa ${shortDate(per.until(now, rentTimes))}"
        return listOf(rent, extraNotes).filter { it.isNotBlank() }.joinToString(". ")
    }
}
