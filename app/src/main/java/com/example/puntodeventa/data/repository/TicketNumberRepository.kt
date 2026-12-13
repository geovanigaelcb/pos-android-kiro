package com.example.puntodeventa.data.repository

import android.content.SharedPreferences

/**
 * Number printed on the next ticket. Starting over only remembers how many orders existed at that
 * moment, so no sale is ever deleted.
 */
class TicketNumberRepository(private val prefs: SharedPreferences) {

    fun next(orderCount: Int): Int = (orderCount - prefs.getInt(KEY, 0)).coerceAtLeast(0) + 1

    fun restart(orderCount: Int) {
        prefs.edit().putInt(KEY, orderCount).apply()
    }

    private companion object {
        const val KEY = "orders_before_restart"
    }
}