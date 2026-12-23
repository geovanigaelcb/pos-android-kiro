package com.example.puntodeventa.ui.inventory

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.local.SupplyRow
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.pos.CategoryChip

private enum class Show(val label: String) { ALL("Todo"), SUPPLIES("Insumos"), PRODUCTS("Productos"), OUT("Agotado") }

private sealed interface Open {
    data object New : Open
    data class Arrived(val row: SupplyRow) : Open
    data class Count(val row: SupplyRow) : Open
    data class Rename(val row: SupplyRow) : Open
    data class Delete(val row: SupplyRow) : Open
}

/** Everything that is counted: supplies and products with their own stock. (Req 3) */
@Composable
fun InventoryScreen(viewModel: InventoryViewModel) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var show by remember { mutableStateOf(Show.ALL) }
    var open by remember { mutableStateOf<Open?>(null) }

    LaunchedEffect(error) {
        error?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Inventario",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text("Lo que compras se suma y lo que vendes se descuenta solo", color = MaterialTheme.colorScheme.onBackground)
            }
            Button(onClick = { open = Open.New }) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Text("Nuevo insumo", Modifier.padding(start = 8.dp))
            }
        }
        val list = rows ?: return@Column
        Row(Modifier.padding(16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Show.entries.forEach { option ->
                CategoryChip("${option.label} · ${list.count { it.isIn(option) }}", show == option) { show = option }
            }
        }
        val visible = list.filter { it.isIn(show) }
        if (visible.isEmpty()) {
            Text(
                when {
                    list.isNotEmpty() && show == Show.OUT -> "Nada agotado"
                    list.isNotEmpty() -> "No hay nada aquí todavía"
                    else -> "Todavía no cuentas nada.\n\n" +
                        "• Para ingredientes, como carne o tortillas: toca «Nuevo insumo».\n" +
                        "• Para contar un producto o ponerle receta: Configuración → editar el producto → paso 4, Inventario."
                },
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 17.sp,
                modifier = Modifier.padding(24.dp)
            )
        }
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyVerticalGrid(
            columns = GridCells.Adaptive(300.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(visible, key = { it.id }) { row -> SupplyCard(row) { open = it } }
        }
    }

    val close = { open = null }
    when (val current = open) {
        null -> Unit
        Open.New -> NewSupplyDialog(close) { name, unit, stock -> viewModel.create(name, unit, stock); close() }
        is Open.Arrived -> QuantityDialog(
            row = current.row, title = "¿Cuánto entró?", field = "Entró", confirm = "Sumar", onDismiss = close,
            valid = { it > 0 }, result = { current.row.stock + it }
        ) { viewModel.add(current.row.id, it); close() }
        is Open.Count -> QuantityDialog(
            row = current.row, title = "¿Cuánto hay en realidad?", field = "Hay", confirm = "Guardar", onDismiss = close,
            valid = { true }, result = { it }
        ) { viewModel.count(current.row.id, it); close() }
        is Open.Rename -> RenameDialog(current.row, close) { viewModel.rename(current.row.id, it); close() }
        is Open.Delete -> ConfirmDialog(
            icon = Icons.Rounded.DeleteOutline,
            title = "¿Borrar ${current.row.name}?",
            message = if (current.row.uses == 0) "Se borra para siempre."
            else "Lo usan ${current.row.uses} producto(s). Se seguirán vendiendo, pero ya no lo descontarán.",
            confirmText = "Sí, borrar",
            onConfirm = { viewModel.delete(current.row.id); close() },
            onDismiss = close,
            destructive = true
        )
    }
}

private fun SupplyRow.isIn(show: Show) = when (show) {
    Show.ALL -> true
    Show.SUPPLIES -> productId == null
    Show.PRODUCTS -> productId != null
    Show.OUT -> stock <= 0
}

private val SupplyRow.short get() = StockUnit.of(unit).short

@Composable
private fun SupplyCard(row: SupplyRow, onOpen: (Open) -> Unit) {
    val out = row.stock <= 0
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "${row.emoji} ${row.name}".trim(),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        when {
                            row.productId != null -> "Producto"
                            row.uses == 0 -> "Insumo · ningún producto lo usa"
                            else -> "Insumo · lo usan ${row.uses} producto(s)"
                        },
                        fontSize = 12.sp,
                        color = muted
                    )
                }
                // The stock of a product is named and removed in the product itself.
                if (row.productId == null) {
                    IconButton(onClick = { onOpen(Open.Rename(row)) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Cambiar nombre", tint = muted)
                    }
                    IconButton(onClick = { onOpen(Open.Delete(row)) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${quantityText(row.stock)} ${row.short}",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (out) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (out) Text("Agotado", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onOpen(Open.Arrived(row)) }, modifier = Modifier.weight(1f)) { Text("Sumar compra") }
                OutlinedButton(onClick = { onOpen(Open.Count(row)) }, modifier = Modifier.weight(1f)) { Text("Corregir") }
            }
        }
    }
}

@Composable
private fun QuantityDialog(
    row: SupplyRow,
    title: String,
    field: String,
    confirm: String,
    onDismiss: () -> Unit,
    valid: (Double) -> Boolean,
    result: (Double) -> Double,
    onConfirm: (Double) -> Unit
) {
    val counted = StockUnit.of(row.unit)
    var text by remember { mutableStateOf("") }
    val amount = parseQuantity(text)?.takeIf(valid)
    AppDialog(onDismiss = onDismiss, wide = 480) {
        DialogHeader(Icons.Rounded.Inventory2, title, "${row.name} · ahora: ${quantityText(row.stock)} ${counted.short}", onDismiss)
        QuantityField("$field (${counted.short})", text, Modifier.fillMaxWidth()) { text = it }
        if (amount != null) Text("Quedará en ${quantityText(result(amount))} ${counted.short}")
        Actions(confirm, amount != null, onDismiss) { amount?.let(onConfirm) }
    }
}

@Composable
private fun NewSupplyDialog(onDismiss: () -> Unit, onCreate: (String, StockUnit, Double) -> Unit) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(StockUnit.KILO) }
    var stock by remember { mutableStateOf("") }
    val amount = if (stock.isBlank()) 0.0 else parseQuantity(stock)
    AppDialog(onDismiss = onDismiss, wide = 620, dismissOnOutside = false) {
        DialogHeader(Icons.Rounded.Inventory2, "Nuevo insumo", "Algo que compras para preparar lo que vendes", onDismiss)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            label = { Text("Nombre (ej. Carne, Tortilla)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Text("¿Cómo lo cuentas? (después no se puede cambiar)")
        UnitChooser(unit) { unit = it }
        QuantityField("¿Cuánto hay ahora? (${unit.short})", stock, Modifier.fillMaxWidth()) { stock = it }
        Actions("Crear insumo", name.isNotBlank() && amount != null, onDismiss) { onCreate(name, unit, amount ?: 0.0) }
    }
}

@Composable
private fun RenameDialog(row: SupplyRow, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(row.name) }
    AppDialog(onDismiss = onDismiss, wide = 480) {
        DialogHeader(Icons.Rounded.Edit, "Cambiar nombre", "Las recetas que lo usan siguen igual", onDismiss)
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, singleLine = true)
        Actions("Guardar", name.isNotBlank(), onDismiss) { onRename(name) }
    }
}

@Composable
private fun Actions(confirm: String, enabled: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(56.dp)) { Text("Cancelar") }
        Button(onClick = onConfirm, enabled = enabled, modifier = Modifier.weight(2f).height(56.dp)) { Text(confirm) }
    }
}
