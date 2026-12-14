package com.example.puntodeventa.data.repository

import android.content.SharedPreferences
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.data.model.TicketStyle

/** Remembers how the tickets look. Anything missing or unreadable falls back to the usual ticket. */
class TicketStyleRepository(private val prefs: SharedPreferences) {

    fun load(): TicketStyle {
        val usual = TicketStyle()
        fun text(key: String, default: String) =
            runCatching { prefs.getString(key, null) }.getOrNull()?.take(TicketStyle.MAX_TEXT) ?: default

        fun size(key: String, default: TicketSize) =
            TicketSize.entries.firstOrNull { it.name == text(key, default.name) } ?: default

        return TicketStyle(
            clientSize = size(CLIENT_SIZE, usual.clientSize),
            kitchenSize = size(KITCHEN_SIZE, usual.kitchenSize),
            businessName = text(NAME, usual.businessName).ifBlank { usual.businessName },
            thanks = text(THANKS, usual.thanks),
            closing = text(CLOSING, usual.closing),
            showPhrase = runCatching { prefs.getBoolean(PHRASE, usual.showPhrase) }.getOrDefault(usual.showPhrase)
        )
    }

    fun save(style: TicketStyle) {
        prefs.edit()
            .putString(CLIENT_SIZE, style.clientSize.name)
            .putString(KITCHEN_SIZE, style.kitchenSize.name)
            .putString(NAME, style.businessName.trim())
            .putString(THANKS, style.thanks.trim())
            .putString(CLOSING, style.closing.trim())
            .putBoolean(PHRASE, style.showPhrase)
            .apply()
    }

    private companion object {
        const val CLIENT_SIZE = "client_size"
        const val KITCHEN_SIZE = "kitchen_size"
        const val NAME = "business_name"
        const val THANKS = "thanks"
        const val CLOSING = "closing"
        const val PHRASE = "show_phrase"
    }
}
