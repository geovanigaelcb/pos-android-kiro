package com.example.puntodeventa.ui.navigation

import com.example.puntodeventa.data.repository.Area

/** [area] is the part the administrator can close; null is always open. (spec 23) */
sealed class NavDestination(val route: String, val label: String, val area: Area? = null) {
    object Home       : NavDestination("home",       "Inicio")
    object Pos        : NavDestination("pos",        "Vender")
    object Tickets    : NavDestination("tickets",    "Tickets", Area.TICKETS)
    object Debts      : NavDestination("debts",      "Por cobrar", Area.DEBTS)
    object Rentals    : NavDestination("rentals",    "Rentas")
    object Stats      : NavDestination("stats",      "Estadísticas", Area.STATS)
    object Inventory  : NavDestination("inventory",  "Inventario", Area.INVENTORY)
    object Products   : NavDestination("products",   "Productos", Area.PRODUCTS)
    object Settings   : NavDestination("settings",   "Configuración")

    // Opened from Settings, not from the rail. (spec 24, Req 1.2)
    object Printer    : NavDestination("printer",    "Impresora", Area.PRINTER)
    object Appearance : NavDestination("appearance", "Apariencia", Area.APPEARANCE)

    /** Where going back leads. */
    val parent: NavDestination get() = if (this == Printer || this == Appearance) Settings else Home

    companion object {
        fun fromRoute(route: String): NavDestination =
            listOf(Home, Pos, Tickets, Debts, Rentals, Stats, Inventory, Products, Settings, Printer, Appearance)
                .firstOrNull { it.route == route } ?: Home
    }
}
