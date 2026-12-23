package com.example.puntodeventa.ui.pos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import com.example.puntodeventa.ui.common.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.ui.common.ScreenHeader

/** An order already made that gets more products, chosen in the sales screen. (spec 30, Req 3) */
data class AddingTo(
    val customer: String,
    val owed: Double,
    val tellKitchen: Boolean,
    val onTellKitchen: (Boolean) -> Unit,
    val busy: Boolean,
    val onDone: (List<CartItem>) -> Unit,
    val onClose: () -> Unit
)

@Composable
internal fun AddingHeader(adding: AddingTo) {
    ScreenHeader(
        title = "Agregar al pedido de ${adding.customer}",
        subtitle = "Debe ${money(adding.owed)}. Lo que elijas se suma a su cuenta",
        modifier = Modifier.background(MaterialTheme.colorScheme.background),
        onBack = adding.onClose
    ) {
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 4.dp)) {
            Text("Avisar a cocina", color = MaterialTheme.colorScheme.onBackground)
            AppSwitch(adding.tellKitchen, adding.onTellKitchen)
        }
    }
}
