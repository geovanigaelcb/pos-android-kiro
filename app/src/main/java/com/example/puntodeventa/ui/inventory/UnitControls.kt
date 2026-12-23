package com.example.puntodeventa.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.data.repository.NewUnit
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader

/** Every unit there is, and a way to add the one that is missing. (spec 22, Req 1.1) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnitChooser(
    selected: StockUnit,
    units: List<StockUnit>,
    onSelected: (StockUnit) -> Unit,
    onNewUnit: (NewUnit) -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    // One just created may still be on its way back from the database.
    val shown = if (units.any { it.id == selected.id }) units else units + selected
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        shown.forEach { unit -> FilterChip(unit.id == selected.id, { onSelected(unit) }, { Text(unit.label) }) }
        AssistChip(onClick = { creating = true }, label = { Text("+ Otra medida") })
    }
    selected.equals?.let { Hint("${selected.label}: 1 = $it") }
    if (creating) {
        NewUnitDialog(shown, { creating = false }) {
            onNewUnit(it)
            onSelected(it.unit)
            creating = false
        }
    }
}

/** The unit a quantity is typed in; just its name when there is nothing to choose. (Req 1.4) */
@Composable
internal fun UnitMenu(selected: StockUnit, units: List<StockUnit>, onSelected: (StockUnit) -> Unit) {
    if (units.size < 2) {
        Text(selected.label, fontWeight = FontWeight.SemiBold)
        return
    }
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.height(56.dp)) {
            Text(selected.label)
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Cambiar medida")
        }
        DropdownMenu(open, { open = false }) {
            units.forEach { unit ->
                DropdownMenuItem(
                    text = { Text(unit.label + unit.equals?.let { " (1 = $it)" }.orEmpty()) },
                    onClick = {
                        onSelected(unit)
                        open = false
                    }
                )
            }
        }
    }
}

/** "1 Cubeta = 19 Litros", or something that is only counted. (Req 1.2) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewUnitDialog(units: List<StockUnit>, onDismiss: () -> Unit, onCreate: (NewUnit) -> Unit) {
    var name by remember { mutableStateOf("") }
    var converts by remember { mutableStateOf(true) }
    var amountText by remember { mutableStateOf("") }
    var base by remember { mutableStateOf(StockUnit.PIECE) }
    val amount = if (converts) parseQuantity(amountText)?.takeIf { it > 0 } else 1.0
    val taken = StockUnit.parse(name, units) != null
    val shownName = name.trim().ifEmpty { "Cubeta" }

    AppDialog(onDismiss = onDismiss, wide = 640, dismissOnOutside = false) {
        DialogHeader(Icons.Rounded.Straighten, "Medida nueva", "Para contar las cosas como tú las compras", onDismiss)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(30) },
            label = { Text("¿Cómo se llama? (ej. Cubeta, Costal, Caja de 24)") },
            singleLine = true,
            isError = taken,
            supportingText = if (taken) ({ Text("Esa medida ya existe") }) else null,
            modifier = Modifier.fillMaxWidth()
        )
        Text("¿Sabes a cuánto equivale?", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(converts, { converts = true }, { Text("Sí, la app hace la cuenta") })
            FilterChip(!converts, { converts = false }, { Text("No, solo se cuenta") })
        }
        if (converts) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1 $shownName =", fontWeight = FontWeight.Bold)
                QuantityField("¿Cuánto?", amountText, Modifier.weight(1f)) { amountText = it }
                UnitMenu(base, StockUnit.entries) { base = it }
            }
            if (amount != null) {
                Text(
                    "Si compras 2, se suman ${quantityText(amount * 2)} ${base.short}",
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Hint("Se cuenta por sí sola: 1, 2, 3… No se convierte en otra medida.")
        }
        DialogActions("Crear medida", name.isNotBlank() && !taken && amount != null, onDismiss) {
            onCreate(NewUnit(name.trim(), if (converts) base else null, amount ?: 1.0))
        }
    }
}
