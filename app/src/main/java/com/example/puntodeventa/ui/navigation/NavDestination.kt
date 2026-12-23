package com.example.puntodeventa.ui.navigation

sealed class NavDestination(val route: String, val label: String) {
    object Home       : NavDestination("home",       "Inicio")
    object Pos        : NavDestination("pos",        "POS")
    object Stats      : NavDestination("stats",      "Estadísticas")
    object Inventory  : NavDestination("inventory",  "Inventario")
    object Settings   : NavDestination("settings",   "Configuración")
    object Tickets    : NavDestination("tickets",    "Tickets")
    object Printer    : NavDestination("printer",    "Impresora")
    object Appearance : NavDestination("appearance", "Apariencia")

    companion object {
        fun fromRoute(route: String): NavDestination =
            listOf(Home, Pos, Stats, Inventory, Settings, Tickets, Printer, Appearance).firstOrNull { it.route == route } ?: Home
    }
}
