package com.example.puntodeventa.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme

private data class RailItem(
    val destination: NavDestination,
    val icon: ImageVector,
)

private val railItems = listOf(
    RailItem(NavDestination.Home,      Icons.Default.Home),
    RailItem(NavDestination.Pos,       Icons.Default.ShoppingCart),
    RailItem(NavDestination.Tickets,   Icons.Default.ConfirmationNumber),
    RailItem(NavDestination.Debts,     Icons.Default.RequestQuote),
    RailItem(NavDestination.Rentals,   Icons.Default.EventRepeat),
    RailItem(NavDestination.Stats,     Icons.Default.ShowChart),
    RailItem(NavDestination.Inventory, Icons.Default.Inventory2),
    RailItem(NavDestination.Products,  ProductsIcon.GENERAL.icon),
    RailItem(NavDestination.Settings,  Icons.Default.Settings),
)

/**
 * @param isLocked Whether opening it asks for the password; it gets a small padlock.
 * @param onLock Closes again what the password opened; null when there is nothing to close.
 */
@Composable
fun AppNavRail(
    currentDestination: NavDestination,
    onDestinationSelected: (NavDestination) -> Unit,
    modifier: Modifier = Modifier,
    isLocked: (NavDestination) -> Boolean = { false },
    onLock: (() -> Unit)? = null,
    /** How many things of a screen need attention. */
    counts: Map<NavDestination, Int> = emptyMap(),
    productsIcon: ProductsIcon = ProductsIcon.GENERAL,
    /** Only a business that rents something sees Rentas. (spec 34, Req 3.4) */
    showsRentals: Boolean = false
) {
    val surfaceColor = MaterialTheme.colorScheme.surface
    // The screens inside Settings keep it marked.
    val shown = if (currentDestination.parent == NavDestination.Settings) NavDestination.Settings else currentDestination

    NavigationRail(
        modifier = modifier
            .fillMaxHeight()
            .background(surfaceColor),
        containerColor = surfaceColor,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            railItems.filter { it.destination != NavDestination.Rentals || showsRentals }.forEach { item ->
                RailButton(
                    icon = if (item.destination == NavDestination.Products) productsIcon.icon else item.icon,
                    label = item.destination.label,
                    selected = shown == item.destination,
                    locked = isLocked(item.destination),
                    count = counts[item.destination] ?: 0
                ) { onDestinationSelected(item.destination) }
            }
            if (onLock != null) RailButton(Icons.Default.LockOpen, "Bloquear", selected = false, locked = false, count = 0, onClick = onLock)
        }
    }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, selected: Boolean, locked: Boolean, count: Int, onClick: () -> Unit) {
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    NavigationRailItem(
        selected = selected,
        onClick = onClick,
        icon = {
            Box {
                Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(30.dp))
                if (count > 0) {
                    Badge(Modifier.align(Alignment.TopStart).offset(x = (-14).dp, y = (-4).dp)) { Text("$count") }
                }
                if (locked) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "Pide contraseña",
                        tint = color,
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 14.dp, y = (-4).dp).size(15.dp)
                    )
                }
            }
        },
        label = {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                textAlign = TextAlign.Center,
                color = color,
                maxLines = 1,
            )
        },
        colors = NavigationRailItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.width(96.dp).padding(vertical = 6.dp)
    )
}
