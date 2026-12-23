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
import com.example.puntodeventa.data.model.SupplyOption
import com.example.puntodeventa.data.model.SupplyUse
import com.example.puntodeventa.data.model.cleanQuantity

/** Chooses how a product is counted. The same one in the product form and in the AI review. (Req 1, 4.3) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InventoryEditor(
    draft: InventoryDraft,
    supplies: List<SupplyOption>,
    onChange: (InventoryDraft) -> Unit,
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
                UnitChooser(draft.unit) { onChange(draft.copy(unit = it)) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuantityField("¿Cuántos hay ahora? (${draft.unit.short})", draft.stockText, Modifier.weight(1f)) {
                        onChange(draft.copy(stockText = it))
                    }
                    QuantityField("Cada venta gasta (${draft.unit.short})", draft.perSaleText, Modifier.weight(1f)) {
                        onChange(draft.copy(perSaleText = it))
                    }
                }
            }
            StockMode.RECIPE -> Recipe(draft, supplies, onChange)
        }
        if (showError) draft.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Recipe(draft: InventoryDraft, supplies: List<SupplyOption>, onChange: (InventoryDraft) -> Unit) {
    fun has(name: String) = draft.uses.any { it.name.trim().equals(name.trim(), ignoreCase = true) }

    if (draft.uses.isNotEmpty()) Text("Cada venta gasta:", fontWeight = FontWeight.SemiBold)
    draft.uses.forEachIndexed { index, use ->
        fun replace(updated: SupplyUse) =
            onChange(draft.copy(uses = draft.uses.mapIndexed { i, old -> if (i == index) updated else old }))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(use.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            QuantityField("Cantidad (${use.amountUnit.short})", use.amountText, Modifier.weight(1f)) {
                replace(use.copy(amountText = it))
            }
            use.unit.compatible.takeIf { it.size > 1 }?.forEach { unit ->
                FilterChip(use.amountUnit == unit, { replace(use.copy(amountUnit = unit)) }, { Text(unit.short) })
            }
            TextButton(onClick = { onChange(draft.copy(uses = draft.uses.filterIndexed { i, _ -> i != index })) }) {
                Text("Quitar")
            }
        }
    }

    val free = supplies.filterNot { has(it.name) }
    if (free.isNotEmpty()) {
        Hint("Toca un insumo para agregarlo")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            free.forEach { supply ->
                FilterChip(
                    selected = false,
                    onClick = {
                        // Grams and milliliters are what a single serving usually takes.
                        val use = SupplyUse(supply.name, supply.unit, "", supply.unit.compatible.last(), supply.id)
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
        OutlinedButton(onClick = { creating = true }) { Text("+ Crear insumo nuevo") }
        return
    }
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(60) },
        label = { Text("Nombre del insumo (ej. Carne)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Text("¿Cómo lo compras?")
    UnitChooser(unit) { unit = it }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { creating = false; name = "" }) { Text("Cancelar") }
        OutlinedButton(
            enabled = name.isNotBlank() && !has(name),
            onClick = {
                // Typing the name of one that exists uses that one, with its own unit.
                val existing = supplies.firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) }
                val counted = existing?.unit ?: unit
                val use = SupplyUse(existing?.name ?: name.trim(), counted, "", counted.compatible.last(), existing?.id)
                onChange(draft.copy(uses = draft.uses + use))
                creating = false
                name = ""
            }
        ) { Text("Agregar a la receta") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UnitChooser(selected: StockUnit, onSelected: (StockUnit) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StockUnit.entries.forEach { unit -> FilterChip(unit == selected, { onSelected(unit) }, { Text(unit.label) }) }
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
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
