package com.example.puntodeventa.data.repository

import android.content.SharedPreferences
import com.example.puntodeventa.data.model.IfPrinterFails
import com.example.puntodeventa.data.model.PrintOptions
import com.example.puntodeventa.data.model.Service
import com.example.puntodeventa.data.model.WhenCharging

/** How this business charges and shows itself. */
class SaleOptionsRepository(private val prefs: SharedPreferences) {

    /** Which of "comer aquí / para llevar / a domicilio" are asked at checkout; none by default. (spec 26, Req 2) */
    var services: List<Service>
        get() = prefs.getStringSet(SERVICES, null).orEmpty().let { names -> Service.entries.filter { it.name in names } }
        set(value) = prefs.edit().putStringSet(SERVICES, value.map { it.name }.toSet()).apply()

    /** With or without ticket, and what to do if it does not come out. (spec 28) */
    var printing: PrintOptions
        get() = PrintOptions(
            whenCharging = WhenCharging.entries.firstOrNull { it.name == prefs.getString(WHEN, null) } ?: WhenCharging.PRINT,
            client = prefs.getBoolean(CLIENT, true),
            kitchen = prefs.getBoolean(KITCHEN, true),
            ifFails = IfPrinterFails.entries.firstOrNull { it.name == prefs.getString(IF_FAILS, null) } ?: IfPrinterFails.WAIT
        )
        set(value) = prefs.edit()
            .putString(WHEN, value.whenCharging.name)
            .putBoolean(CLIENT, value.client)
            .putBoolean(KITCHEN, value.kitchen)
            .putString(IF_FAILS, value.ifFails.name)
            .apply()

    /** Name of the picture of the Productos button. (spec 30, Req 4.1) */
    var productsIcon: String?
        get() = prefs.getString(PRODUCTS_ICON, null)
        set(value) = prefs.edit().putString(PRODUCTS_ICON, value).apply()

    /** Whether the price can be changed for one sale. (spec 34, Req 4.1) */
    var changesPrice: Boolean
        get() = prefs.getBoolean(CHANGES_PRICE, false)
        set(value) = prefs.edit().putBoolean(CHANGES_PRICE, value).apply()

    companion object {
        private const val CHANGES_PRICE = "changes_price"
        private const val PRODUCTS_ICON = "products_icon"
        private const val WHEN = "print_when"
        private const val CLIENT = "print_client"
        private const val KITCHEN = "print_kitchen"
        private const val IF_FAILS = "print_if_fails"
        const val PREFS_NAME = "sale_options"
        private const val SERVICES = "services"
    }
}
