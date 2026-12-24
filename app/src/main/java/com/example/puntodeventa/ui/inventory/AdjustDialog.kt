package com.example.puntodeventa.ui.inventory

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.local.StockMoveEntity
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.compatibleWith
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.data.model.readableAmount
import com.example.puntodeventa.data.model.shortDate
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import kotlinx.coroutines.flow.Flow

/** The three ways of putting the inventory right, each with its usual reasons. (spec 34, Req 2) */
internal enum class Adjust(val label: String, val field: String, val confirm: String, val reasons: List<String>) {
    ADD("Agregar", "¿Cuánto agregas?", "Agregar", listOf("Compra", "Se cobró de más", "Estaba mal contado")),
    TAKE("Quitar", "¿Cuánto quitas?", "Quitar", listOf("Se dio de más", "Se regaló", "Se echó a perder", "Estaba mal contado")),
    SET("Poner lo que hay", "¿Cuánto hay en realidad?", "Guardar", listOf("Conteo", "Estaba mal"));

    /** What there will be. */
    fun result(stock: Double, amount: Double): Double = when (this) {
        ADD -> stock + amount
        TAKE -> stock - amount
        SET -> amount
    }
}

@Composable
internal fun AdjustDialog(
    name: String,
    stock: Double,
    unit: StockUnit,
    units: List<StockUnit>,
    start: Adjust,
    moves: Flow<List<StockMoveEntity>>,
    onDismiss: () -> Unit,
    onSave: (Adjust, Double, String?) -> Unit
) {
    var how by remember { mutableStateOf(start) }
    var text by remember { mutableStateOf("") }
    var typedIn by remember { mutableStateOf(unit) }
    var reason by remember { mutableStateOf<String?>(null) }
    val last by remember { moves }.collectAsStateWithLifecycle(emptyList())
    val amount = parseQuantity(text)?.takeIf { it > 0 || how == Adjust.SET }?.let { typedIn.convert(it, unit) }
    AppDialog(onDismiss = onDismiss, wide = 620, dismissOnOutside = false) {
        DialogHeader(Icons.Rounded.Inventory2, name, "Ahora hay ${quantityText(stock)} ${unit.short}", onDismiss)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Adjust.entries.forEach { option ->
                    FilterChip(how == option, { how = option; reason = null }, { Text(option.label, fontSize = 16.sp) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuantityField(how.field, text, Modifier.weight(1f)) { text = it }
                UnitMenu(typedIn, units.compatibleWith(unit)) { typedIn = it }
            }
            if (amount != null) {
                Text(
                    "Quedará en ${quantityText(how.result(stock, amount))} ${unit.short}",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text("¿Por qué? (opcional)")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                how.reasons.forEach { FilterChip(reason == it, { reason = if (reason == it) null else it }, { Text(it) }) }
            }
            if (last.isNotEmpty()) {
                Text("Últimos cambios", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                last.forEach { move ->
                    val (shown, shownIn) = readableAmount(kotlin.math.abs(move.change), unit)
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            shortDate(move.timestamp) + (move.reason?.let { " · $it" } ?: ""),
                            Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text("${if (move.change < 0) "−" else "+"}${quantityText(shown)} ${shownIn.short}", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        DialogActions(how.confirm, amount != null, onDismiss) { amount?.let { onSave(how, it, reason) } }
    }
}
