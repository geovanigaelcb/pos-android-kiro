package com.example.puntodeventa.ui.pos

import kotlin.math.roundToLong

internal val BILLS = listOf(20, 50, 100, 200, 500, 1000)
internal val COINS = listOf(1, 2, 5, 10)

/** Every bill and coin received, one entry each, largest first: two $50 stay as two, never as $100. */
internal fun receivedPieces(counts: Map<Int, Int>): List<Int> =
    counts.entries.sortedByDescending { it.key }.flatMap { (value, count) -> List(count) { value } }

/** The amount typed by hand, or null while it is not a usable one. A comma works as the decimal point. */
internal fun typedAmount(text: String): Double? =
    text.trim().replace(',', '.').takeIf { it.matches(Regex("\\d{1,6}(\\.\\d{0,2})?")) }
        ?.toDouble()?.takeIf { it > 0 }

/** How to hand back [change] with as few bills and coins as possible; cents are left out. */
internal fun changePieces(change: Double): List<Pair<Int, Int>> {
    var left = (change * 100).roundToLong() / 100
    return (BILLS + COINS).sortedDescending().mapNotNull { value ->
        val count = (left / value).toInt()
        left %= value
        if (count > 0) value to count else null
    }
}
