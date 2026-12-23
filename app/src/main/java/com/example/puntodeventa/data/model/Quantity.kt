package com.example.puntodeventa.data.model

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.round

/** The most of one product that fits in a line. (spec 30, Req 1.7) */
const val MAX_QUANTITY_SOLD = 999.0

private const val SAME = 1e-6

/** The parts people name; any other is written with decimals. */
private val PARTS = listOf(1 to 8, 1 to 4, 1 to 3, 3 to 8, 1 to 2, 5 to 8, 2 to 3, 3 to 4, 7 to 8)

/** How much was sold, the way people say it: 2, "1/2", "1 1/2", 2.75 as "2 3/4", 0.35. (spec 30, Req 1.5) */
fun quantityLabel(quantity: Double): String {
    val whole = floor(quantity + SAME)
    val rest = quantity - whole
    if (abs(rest) < SAME) return whole.toLong().toString()
    val part = PARTS.firstOrNull { (up, down) -> abs(rest - up.toDouble() / down) < SAME } ?: return quantityText(quantity)
    val text = "${part.first}/${part.second}"
    return if (whole > 0) "${whole.toLong()} $text" else text
}

private val FRACTION = Regex("(?:(\\d{1,3}) +)?(\\d{1,3})/(\\d{1,3})")

/** Whether [quantityLabel] says it without rounding: 1/6 of a trip is not, 1/8 is. (spec 33, Req 2.1) */
fun isSaidExactly(quantity: Double): Boolean {
    val rest = quantity - floor(quantity + SAME)
    return abs(quantity * 1000 - round(quantity * 1000)) < SAME * 1000 || PARTS.any { (up, down) -> abs(rest - up.toDouble() / down) < SAME }
}

/** Reads "0.5", "1/2" or "1 1/2"; null when it is not a quantity that can be sold. (spec 30, Req 1.2) */
fun parseParts(text: String): Double? = parseMeasure(text)?.takeIf { it <= MAX_QUANTITY_SOLD }

/** The same for meters, kilos or grams, which can be many more. (spec 33, Req 1.1) */
fun parseMeasure(text: String): Double? {
    val clean = text.trim().replace(',', '.')
    val fraction = FRACTION.matchEntire(clean)
    val value = if (fraction != null) {
        val (whole, up, down) = fraction.destructured
        if (down.toInt() == 0) return null
        (whole.toIntOrNull() ?: 0) + up.toDouble() / down.toInt()
    } else {
        // Three decimals, like the inventory.
        clean.takeIf { it.matches(Regex("\\d{0,7}(\\.\\d*)?")) }?.toDoubleOrNull()?.let { round(it * 1000) / 1000 }
    }
    return value?.takeIf { it > 0 }
}
