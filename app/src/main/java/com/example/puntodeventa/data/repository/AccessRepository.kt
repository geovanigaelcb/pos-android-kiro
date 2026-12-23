package com.example.puntodeventa.data.repository

import android.content.SharedPreferences
import java.security.MessageDigest
import java.security.SecureRandom

/** The parts of the app the administrator can close. Selling is never one of them. (spec 23, Req 1.2) */
enum class Area(val label: String, val detail: String) {
    STATS("Estadísticas", "Cuánto se vendió y los reportes"),
    INVENTORY("Inventario", "Sumar compras y corregir lo que hay"),
    PRODUCTS("Productos", "Precios, categorías, extras y notas"),
    TICKETS("Tickets", "Ver ventas anteriores y volver a imprimir"),
    DEBTS("Por cobrar", "Quién debe, anotar pagos y cambiar esos pedidos"),
    CANCEL("Cancelar ventas y hacer descuentos", "Quitar una venta ya hecha o bajar el precio al cobrar"),
    MENUS("Menús de Inicio", "Crear, cambiar o borrar menús"),
    TICKET_DESIGN("Diseño de los tickets", "Textos, tamaños y empezar desde 001"),
    SALES("Promociones y para llevar", "Crear promociones y elegir qué se pregunta al cobrar"),
    PRINTER("Impresora", "Conexión y papel"),
    APPEARANCE("Apariencia", "Colores y tamaño de la app"),
    BACKUP("Copia de seguridad", "Guardar o reemplazar los productos")
}

/** What asks for the password, and the password itself, kept only as a salted hash. (spec 23) */
class AccessRepository(private val prefs: SharedPreferences) {

    /** Until the administrator chooses, only cancelling asks. (spec 25, Req 3.3) */
    var locked: Set<Area>
        get() = (prefs.getStringSet(LOCKED, null) ?: setOf(Area.CANCEL.name)).mapNotNull { name ->
            Area.entries.firstOrNull { it.name == name }
        }.toSet()
        set(value) = prefs.edit().putStringSet(LOCKED, value.map { it.name }.toSet()).apply()

    val usesDefault: Boolean get() = check(DEFAULT_PASSWORD)

    fun check(password: String): Boolean {
        val hash = prefs.getString(HASH, null) ?: return password == DEFAULT_PASSWORD
        return hash(password, prefs.getString(SALT, null).orEmpty()) == hash
    }

    fun change(password: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }.hex()
        prefs.edit().putString(SALT, salt).putString(HASH, hash(password, salt)).apply()
    }

    companion object {
        const val PREFS_NAME = "access"
        const val DEFAULT_PASSWORD = "141592"
        const val MIN_LENGTH = 4
        const val MAX_LENGTH = 20
        private const val LOCKED = "locked"
        private const val HASH = "hash"
        private const val SALT = "salt"

        private fun hash(password: String, salt: String) =
            MessageDigest.getInstance("SHA-256").digest((salt + password).toByteArray()).hex()

        private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
    }
}
