package com.example.puntodeventa.ui.inventory

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.data.model.InventoryDraft
import com.example.puntodeventa.data.model.StockMode
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.Pantry
import com.example.puntodeventa.data.model.SupplyUse
import com.example.puntodeventa.data.model.cleanQuantity
import com.example.puntodeventa.data.model.compatibleWith
import com.example.puntodeventa.data.repository.NewUnit

/** Chooses how a product is counted. The same one in the product form and in the AI review. (Req 1, 4.3) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InventoryEditor(
    draft: InventoryDraft,
    pantry: Pantry,
    onChange: (InventoryDraft) -> Unit,
    onNewUnit: (NewUnit) -> Unit,
    modifier: Modifier = Modifier,
    showError: Boolean = false
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StockMode.entries.forEach { mode ->
                FilterChip(draft.mode == mode, { onChange(draft.copy(mode = mode)) }, { Text(mode.label) })
            }
        }
        Hint(
            when (draft.mode) {
                StockMode.NONE -> "Se vende sin contar cuántos quedan"
                StockMode.PRODUCT -> "Para lo que vendes tal cual lo compras, como un refresco"
                StockMode.RECIPE -> "Para lo que preparas: cada venta gasta sus ingredientes"
            }
        )
        when (draft.mode) {
            StockMode.NONE -> Unit
            StockMode.PRODUCT -> {
                Text("¿Cómo lo vendes?", fontWeight = FontWeight.SemiBold)
                UnitChooser(draft.unit, pantry.units, { onChange(draft.copy(unit = it)) }, onNewUnit)
                Hint("Si lo compras por caja y lo vendes por pieza, elige Piezas: al sumar la compra podrás usar tu caja")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuantityField("¿Cuántos hay ahora? (${draft.unit.short})", draft.stockText, Modifier.weight(1f)) {
                        onChange(draft.copy(stockText = it))
                    }
                    QuantityField("Cada venta gasta (${draft.unit.short})", draft.perSaleText, Modifier.weight(1f)) {
                        onChange(draft.copy(perSaleText = it))
                    }
                }
            }
            StockMode.RECIPE -> Recipe(draft, pantry, onChange, onNewUnit)
        }
        if (showError) draft.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Recipe(
    draft: InventoryDraft,
    pantry: Pantry,
    onChange: (InventoryDraft) -> Unit,
    onNewUnit: (NewUnit) -> Unit
) {
    val supplies = pantry.supplies
    fun has(name: String) = draft.uses.any { it.name.trim().equals(name.trim(), ignoreCase = true) }

    if (draft.uses.isNotEmpty()) Text("Cada venta gasta:", fontWeight = FontWeight.SemiBold)
    draft.uses.forEachIndexed { index, use ->
        fun replace(updated: SupplyUse) =
            onChange(draft.copy(uses = draft.uses.mapIndexed { i, old -> if (i == index) updated else old }))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(use.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            QuantityField("Cantidad", use.amountText, Modifier.weight(1f)) {
                replace(use.copy(amountText = it))
            }
            UnitMenu(use.amountUnit, pantry.units.compatibleWith(use.unit)) { replace(use.copy(amountUnit = it)) }
            TextButton(onClick = { onChange(draft.copy(uses = draft.uses.filterIndexed { i, _ -> i != index })) }) {
                Text("Quitar")
            }
        }
    }

    val free = supplies.filterNot { has(it.name) }
    if (free.isNotEmpty()) {
        Hint("Toca un ingrediente para agregarlo")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            free.forEach { supply ->
                FilterChip(
                    selected = false,
                    onClick = {
                        // Grams and milliliters are what a single serving usually takes.
                        val use = SupplyUse(supply.name, supply.unit, "", supply.unit.small, supply.id)
                        onChange(draft.copy(uses = draft.uses + use))
                    },
                    label = { Text("+ ${supply.name}") }
                )
            }
        }
    }

    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(StockUnit.PIECE) }
    if (!creating) {
        OutlinedButton(onClick = { creating = true }) { Text("+ Ingrediente nuevo") }
        return
    }
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(60) },
        label = { Text("Nombre del ingrediente (ej. Carne)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Text("¿Cómo lo compras?", fontWeight = FontWeight.SemiBold)
    UnitChooser(unit, pantry.units, { unit = it }, onNewUnit)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { creating = false; name = "" }) { Text("Cancelar") }
        OutlinedButton(
            enabled = name.isNotBlank() && !has(name),
            onClick = {
                // Typing the name of one that exists uses that one, with its own unit.
                val existing = supplies.firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) }
                val counted = existing?.unit ?: unit
                val use = SupplyUse(existing?.name ?: name.trim(), counted, "", counted.small, existing?.id)
                onChange(draft.copy(uses = draft.uses + use))
                creating = false
                name = ""
            }
        ) { Text("Agregar a la receta") }
    }
}

@Composable
internal fun QuantityField(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(cleanQuantity(it)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
