package com.example.puntodeventa.data.repository

import android.content.SharedPreferences
import com.example.puntodeventa.ui.pos.CartItem
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** The order being taken, kept on disk so closing the app or a dead battery does not lose it. */
class CartDraftRepository(private val prefs: SharedPreferences) {

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(CartItem.serializer())

    fun save(items: List<CartItem>) {
        prefs.edit().putString(KEY, json.encodeToString(serializer, items)).apply()
    }

    /** An unreadable draft counts as an empty order: it must never keep the till from opening. */
    fun load(): List<CartItem> = runCatching {
        prefs.getString(KEY, null)?.let { json.decodeFromString(serializer, it) }
    }.getOrNull().orEmpty()

    private companion object {
        const val KEY = "cart"
    }
}
