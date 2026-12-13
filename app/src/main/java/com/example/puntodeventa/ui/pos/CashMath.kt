package com.example.puntodeventa.ui.pos

import kotlin.math.roundToLong

internal val BILLS = listOf(20, 50, 100, 200, 500, 1000)
internal val COINS = listOf(1, 2, 5, 10)

/** How to hand back [change] with as few bills and coins as possible; cents are left out. */
internal fun changePieces(change: Double): List<Pair<Int, Int>> {
    var left = (change * 100).roundToLong() / 100
    return (BILLS + COINS).sortedDescending().mapNotNull { value ->
        val count = (left / value).toInt()
        left %= value
        if (count > 0) value to count else null
    }
}
