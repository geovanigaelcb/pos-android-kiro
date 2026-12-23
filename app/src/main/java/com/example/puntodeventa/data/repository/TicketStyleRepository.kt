package com.example.puntodeventa.data.repository

import android.content.SharedPreferences
import com.example.puntodeventa.data.model.QuantityAs
import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.model.TicketSize
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.model.TicketText

/** Remembers how the tickets look. Anything missing or unreadable falls back to the usual ticket. */
class TicketStyleRepository(private val prefs: SharedPreferences) {

    fun load(): TicketStyle {
        val usual = TicketStyle()
        return TicketStyle(
            client = load(CLIENT, usual.client, phrase = flag(SHARED_PHRASE, usual.client.showPhrase)),
            kitchen = load(KITCHEN, usual.kitchen, phrase = usual.kitchen.showPhrase)
        )
    }

    fun save(style: TicketStyle) {
        val editor = prefs.edit()
        for ((ticket, design) in listOf(CLIENT to style.client, KITCHEN to style.kitchen)) {
            editor.putString("${ticket}_size", design.bodySize.name)
                .putString("${ticket}_name_size", design.nameSize.name)
                .putString("${ticket}_end_size", design.endSize.name)
                .putBoolean("${ticket}_phrase", design.showPhrase)
                .putBoolean("${ticket}_space_total", design.spaceBeforeTotal)
                .putString("${ticket}_quantity_symbol", design.quantitySymbol)
                .putString("${ticket}_option_symbol", design.optionSymbol)
                .putString("${ticket}_note_symbol", design.noteSymbol)
                .putString("${ticket}_quantity_as", design.quantityAs.name)
            for ((key, line) in listOf(NAME to design.businessName, THANKS to design.thanks, CLOSING to design.closing)) {
                editor.putString("${ticket}_$key", line.text.trim()).putBoolean("${ticket}_${key}_show", line.show)
            }
        }
        editor.apply()
    }

    /** Before each ticket had its own texts, one set was shared: it is the starting point of both. */
    private fun load(ticket: String, usual: TicketDesign, phrase: Boolean): TicketDesign {
        fun line(key: String, default: TicketText) = TicketText(
            text = text("${ticket}_$key") ?: text(key) ?: default.text,
            show = flag("${ticket}_${key}_show", default.show)
        )
        return TicketDesign(
            businessName = line(NAME, usual.businessName),
            thanks = line(THANKS, usual.thanks),
            closing = line(CLOSING, usual.closing),
            showPhrase = flag("${ticket}_phrase", phrase),
            nameSize = size("${ticket}_name_size", usual.nameSize),
            bodySize = size("${ticket}_size", usual.bodySize),
            endSize = size("${ticket}_end_size", usual.endSize),
            spaceBeforeTotal = flag("${ticket}_space_total", usual.spaceBeforeTotal),
            quantitySymbol = symbol("${ticket}_quantity_symbol", usual.quantitySymbol),
            optionSymbol = symbol("${ticket}_option_symbol", usual.optionSymbol),
            noteSymbol = symbol("${ticket}_note_symbol", usual.noteSymbol),
            quantityAs = QuantityAs.entries.firstOrNull { it.name == text("${ticket}_quantity_as") } ?: usual.quantityAs
        )
    }

    private fun text(key: String): String? =
        runCatching { prefs.getString(key, null) }.getOrNull()?.take(TicketStyle.MAX_TEXT)

    private fun flag(key: String, default: Boolean): Boolean =
        runCatching { prefs.getBoolean(key, default) }.getOrDefault(default)

    private fun symbol(key: String, default: String): String =
        text(key)?.let(TicketStyle::symbol) ?: default

    private fun size(key: String, default: TicketSize): TicketSize =
        TicketSize.entries.firstOrNull { it.name == text(key) } ?: default

    private companion object {
        const val CLIENT = "client"
        const val KITCHEN = "kitchen"
        const val NAME = "business_name"
        const val THANKS = "thanks"
        const val CLOSING = "closing"
        const val SHARED_PHRASE = "show_phrase"
    }
}
