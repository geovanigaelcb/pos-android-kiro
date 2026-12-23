package com.example.puntodeventa.data.repository

import android.content.SharedPreferences
import com.example.puntodeventa.data.model.Service

/** Which of "comer aquí / para llevar / a domicilio" are asked at checkout; none by default. (spec 26, Req 2) */
class SaleOptionsRepository(private val prefs: SharedPreferences) {

    var services: List<Service>
        get() = prefs.getStringSet(SERVICES, null).orEmpty().let { names -> Service.entries.filter { it.name in names } }
        set(value) = prefs.edit().putStringSet(SERVICES, value.map { it.name }.toSet()).apply()

    companion object {
        const val PREFS_NAME = "sale_options"
        private const val SERVICES = "services"
    }
}
